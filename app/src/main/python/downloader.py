import os
import re
import shutil
import socket
import subprocess
import tempfile
import threading
import time
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse

from yt_dlp import YoutubeDL
from yt_dlp.utils import sanitize_filename

MODES = ("auto", "audio", "mute")
AUDIO_BITRATES = (128, 192, 320)

# Pengaturan lingkungan. Di PC diisi dari bagian __main__, di Android diisi dari Kotlin.
_CONFIG = {
    "ffmpeg_location": None,
    "ffmpeg_dir": None,  # folder berisi symlink 'ffmpeg' & 'ffprobe' (khusus Android)
    "node_path": None,
    "cookies_file": None,
}

_ENCODER_CACHE = {}


def _setup_ld_path(ffmpeg_path):
  """Menambahkan folder library Android ke LD_LIBRARY_PATH agar ffmpeg menemukan libav*.so."""
  if not ffmpeg_path or not os.path.isfile(ffmpeg_path):
    return
  lib_dir = os.path.dirname(ffmpeg_path)  # nativeLibraryDir (tempat libav*.so berada)
  current = os.environ.get("LD_LIBRARY_PATH", "")
  if lib_dir not in current.split(":"):
    os.environ["LD_LIBRARY_PATH"] = f"{lib_dir}:{current}" if current else lib_dir


def _install_ffmpeg_links(ffmpeg_path):
  """Android: yt-dlp mencari program bernama 'ffmpeg' di PATH.

  File kita bernama libffmpeg.so, jadi dibuatkan symlink 'ffmpeg' (dan 'ffprobe')
  di folder sementara, lalu folder itu ditambahkan ke PATH.
  Mengembalikan path folder tersebut, atau None bila tidak berlaku (mis. di PC).
  """
  if not ffmpeg_path or not os.path.isfile(ffmpeg_path):
    return None
  lib_dir = os.path.dirname(ffmpeg_path)
  bin_dir = os.path.join(tempfile.gettempdir(), "vidsnap-bin")
  try:
    os.makedirs(bin_dir, exist_ok=True)
  except OSError:
    return None

  made_ffmpeg = False
  for name, src in (
      ("ffmpeg", ffmpeg_path),
      ("ffprobe", os.path.join(lib_dir, "libffprobe.so")),
  ):
    if not os.path.isfile(src):
      continue
    dst = os.path.join(bin_dir, name)
    try:
      if os.path.lexists(dst):
        os.remove(dst)
      os.symlink(src, dst)
      if name == "ffmpeg":
        made_ffmpeg = True
    except OSError:
      pass
  if not made_ffmpeg:
    return None

  path_env = os.environ.get("PATH", "")
  if bin_dir not in path_env.split(":"):
    os.environ["PATH"] = f"{bin_dir}:{path_env}" if path_env else bin_dir
  return bin_dir


def configure(ffmpeg_location=None, node_path=None, cookies_file=None):
  """Mengatur lokasi FFmpeg, Node.js (untuk YouTube), dan file cookies (opsional)."""
  for key, val in (
      ("ffmpeg_location", ffmpeg_location),
      ("node_path", node_path),
      ("cookies_file", cookies_file),
  ):
    if val is not None:
      _CONFIG[key] = val
  if ffmpeg_location:
    ff = _ffmpeg_bin()
    _setup_ld_path(ff)
    _CONFIG["ffmpeg_dir"] = _install_ffmpeg_links(ff)
    _ENCODER_CACHE.clear()


class Cancelled(Exception):
  """Dilempar saat user membatalkan download."""


# --------------------------------------------------------------------------
# Utilitas
# --------------------------------------------------------------------------
_PLATFORMS = {
    "youtube": ("youtube.com", "youtu.be", "youtube-nocookie.com"),
    "facebook": ("facebook.com", "fb.watch", "fb.com"),
    "instagram": ("instagram.com",),
    "tiktok": ("tiktok.com",),
}


def _clean(url):
  url = (url or "").strip()
  if url and "://" not in url:
    url = "https://" + url
  return url


def detect_platform(url):
  """Mengenali platform dari link. Mengembalikan None bila tidak didukung."""
  try:
    host = (urlparse(_clean(url)).hostname or "").lower()
  except ValueError:
    return None
  for name, domains in _PLATFORMS.items():
    if any(host == d or host.endswith("." + d) for d in domains):
      return name
  return None


def hms_to_seconds(h=0, m=0, s=0):
  """Jam, menit, detik (dari kotak input UI) -> detik."""
  return int(h) * 3600 + int(m) * 60 + float(s)


def seconds_to_hms(sec):
  sec = int(sec or 0)
  return f"{sec // 3600:02d}:{sec % 3600 // 60:02d}:{sec % 60:02d}"


def _fmt_size(n):
  if not n:
    return "Tidak diketahui"
  mb = n / (1024 * 1024)
  return f"{mb / 1024:.2f} GB" if mb >= 1024 else f"{mb:.1f} MB"


def default_output_dir():
  return os.path.join(os.path.expanduser("~"), "Downloads", "VidSnap")


def _friendly(e):
  raw = re.sub(r"\x1b\[[0-9;]*m", "", str(e)).replace("ERROR: ", "")
  low = raw.lower()
  if "unsupported url" in low:
    return "Link tidak didukung."
  if any(k in low for k in ("private", "login", "sign in", "cookies")):
    return "Konten ini privat atau membutuhkan login."
  if "ffmpeg" in low:
    return "FFmpeg tidak ditemukan atau gagal dijalankan."
  if any(k in low for k in ("urlopen", "timed out", "unable to download")):
    return "Gagal terhubung ke server. Periksa koneksi internet."
  return raw


def _ffmpeg_bin():
  loc = _CONFIG["ffmpeg_location"]
  if loc:
    if os.path.isdir(loc):
      for name in ("ffmpeg.exe", "ffmpeg"):
        p = os.path.join(loc, name)
        if os.path.isfile(p):
          return p
    elif os.path.isfile(loc):
      return loc
  return shutil.which("ffmpeg")


def has_ffmpeg():
  return _ffmpeg_bin() is not None


def _has_encoder(name):
  """Cek apakah build FFmpeg punya encoder tertentu (hasilnya disimpan agar cepat)."""
  if name in _ENCODER_CACHE:
    return _ENCODER_CACHE[name]
  ff = _ffmpeg_bin()
  ok = False
  if ff:
    try:
      r = subprocess.run(
          [ff, "-hide_banner", "-encoders"],
          capture_output=True, text=True, errors="replace", timeout=20,
      )
      ok = re.search(rf"\s{re.escape(name)}\s", r.stdout) is not None
    except Exception:  # noqa: BLE001
      ok = False
  _ENCODER_CACHE[name] = ok
  return ok


def _base_opts():
  opts = {
      "quiet": True,
      "no_warnings": True,
      "noplaylist": True,  # link yang berisi &list=... tetap hanya 1 video
      "retries": 3,
      "windowsfilenames": True,
      "cachedir": False,  # Android: folder cache bawaan tidak bisa ditulis
  }
  if _CONFIG["ffmpeg_dir"]:
    # Android: folder berisi symlink bernama 'ffmpeg' & 'ffprobe'
    opts["ffmpeg_location"] = _CONFIG["ffmpeg_dir"]
  else:
    ff = _ffmpeg_bin()
    if ff:
      opts["ffmpeg_location"] = ff
  node = _CONFIG["node_path"] or shutil.which("node")
  if node:  # YouTube membutuhkan runtime JavaScript
    opts["js_runtimes"] = {"node": {"path": node}}
  if _CONFIG["cookies_file"]:
    opts["cookiefile"] = _CONFIG["cookies_file"]
  return opts


# --------------------------------------------------------------------------
# Info video & daftar resolusi (halaman YouTube)
# --------------------------------------------------------------------------
def _has(codec):
  return codec not in (None, "none")


def _size_of(f, duration):
  s = f.get("filesize") or f.get("filesize_approx")
  if s:
    return int(s)
  tbr = f.get("tbr")  # kbps -> byte = tbr * 1000 / 8 * detik
  if tbr and duration:
    return int(tbr * 125 * duration)
  return None


def _build_resolutions(formats, duration):
  """Meringkas puluhan format mentah menjadi 1 baris per resolusi (output .mp4)."""
  audio_only = [
      f for f in formats if not _has(f.get("vcodec")) and _has(f.get("acodec"))
  ]
  best_audio = max(
      audio_only,
      key=lambda f: (f.get("ext") == "m4a", f.get("abr") or f.get("tbr") or 0),
      default=None,
  )
  audio_size = _size_of(best_audio, duration) if best_audio else None

  best = {}  # tinggi -> (skor, format); utamakan mp4 lalu bitrate tertinggi
  for f in formats:
    h = f.get("height")
    if not h or not _has(f.get("vcodec")) or f.get("ext") == "mhtml":
      continue
    score = (f.get("ext") == "mp4", f.get("tbr") or 0)
    if h not in best or score > best[h][0]:
      best[h] = (score, f)

  result = []
  for h in sorted(best, reverse=True):
    f = best[h][1]
    vsize = _size_of(f, duration)
    muxed = _has(f.get("acodec"))
    auto = None if vsize is None else vsize + (0 if muxed else (audio_size or 0))
    result.append({
        "height": h,
        "label": f"{h}p",
        "ext": "mp4",
        "size_auto": auto,
        "size_mute": vsize,
        "size_auto_text": _fmt_size(auto),
        "size_mute_text": _fmt_size(vsize),
    })
  return result


def get_video_info(url):
  """Info untuk halaman YouTube: judul, thumbnail, durasi, resolusi, opsi audio."""
  url = _clean(url)
  try:
    with YoutubeDL({**_base_opts(), "skip_download": True}) as ydl:
      info = ydl.extract_info(url, download=False)
  except Exception as e:  # noqa: BLE001
    return {"ok": False, "error": _friendly(e), "detail": str(e)}

  duration = info.get("duration") or 0
  return {
      "ok": True,
      "platform": detect_platform(url),
      "title": info.get("title") or "Video",
      "thumbnail": info.get("thumbnail"),
      "channel": info.get("uploader") or info.get("channel"),
      "duration": duration,
      "duration_text": seconds_to_hms(duration),
      "view_count": info.get("view_count"),
      "has_ffmpeg": has_ffmpeg(),
      "resolutions": _build_resolutions(info.get("formats") or [], duration),
      "audio_options": [
          {
              "bitrate": b,
              "label": f"Audio · {b} kbps",
              "size": int(duration * b * 125) if duration else None,
              "size_text": _fmt_size(int(duration * b * 125) if duration else None),
          }
          for b in AUDIO_BITRATES
      ],
  }


# --------------------------------------------------------------------------
# Download
# --------------------------------------------------------------------------
def _format_selector(mode, height, ffmpeg=True):
  h = f"[height<={int(height)}]" if height else ""
  if not ffmpeg:  # tanpa FFmpeg: hanya file tunggal yang tidak perlu digabung
    if mode == "audio":
      return "ba[ext=m4a]/ba/b"
    if mode == "mute":
      return f"bv{h}[ext=mp4]/bv{h}"
    return f"b{h}[ext=mp4]/b{h}/b"
  if mode == "audio":
    return "ba[ext=m4a]/ba/b"
  if mode == "mute":
    return f"bv{h}[ext=mp4]/bv{h}/b{h}/b"
  return f"bv*{h}[ext=mp4]+ba[ext=m4a]/bv*{h}+ba/b{h}/b"


def _make_hooks(on_progress, cancel_event):
  seen = {}  # id format -> [terunduh, total]; supaya video+audio dihitung gabungan
  state = {"last": 0.0}

  def progress_hook(d):
    if cancel_event is not None and cancel_event.is_set():
      raise Cancelled()
    if on_progress is None:
      return
    if d.get("status") == "downloading":
      fid = (d.get("info_dict") or {}).get("format_id", "x")
      done = d.get("downloaded_bytes") or 0
      total = d.get("total_bytes") or d.get("total_bytes_estimate") or 0
      seen[fid] = [done, total]
      all_done = sum(v[0] for v in seen.values())
      all_total = sum(v[1] for v in seen.values())
      pct = round(all_done * 100 / all_total, 1) if all_total else 0.0
      state["last"] = max(state["last"], min(pct, 99.9))  # tidak pernah turun
      on_progress({
          "status": "downloading",
          "percent": state["last"],
          "downloaded": all_done,
          "total": all_total or None,
          "speed": d.get("speed"),
          "eta": d.get("eta"),
          "title": (d.get("info_dict") or {}).get("title"),
      })

  def postprocessor_hook(d):
    if cancel_event is not None and cancel_event.is_set():
      raise Cancelled()
    if on_progress is not None and d.get("status") == "started":
      on_progress({"status": "processing", "percent": 100.0})

  return progress_hook, postprocessor_hook


def _strip_audio(path):
  """Membuang suara dari file (untuk mode Mute pada sumber yang sudah menyatu)."""
  ff = _ffmpeg_bin()
  if not ff:
    return False
  tmp = path + ".mute.mp4"
  r = subprocess.run(
      [ff, "-y", "-i", path, "-an", "-c:v", "copy", tmp],
      capture_output=True,
  )
  if r.returncode != 0 or not os.path.isfile(tmp):
    return False
  os.replace(tmp, path)
  return True


def _trim_file(path, start, end):
  """CADANGAN: memotong file LOKAL tanpa re-encode (-c copy), setelah unduhan penuh."""
  ff = _ffmpeg_bin()
  if not ff:
    return False
  base, ext = os.path.splitext(path)
  tmp = f"{base}.trim{ext}"
  cmd = [
      ff, "-y", "-ss", f"{start:.3f}", "-i", path,
      "-t", f"{end - start:.3f}", "-c", "copy",
      "-avoid_negative_ts", "make_zero", tmp,
  ]
  r = subprocess.run(cmd, capture_output=True)
  if r.returncode != 0 or not os.path.isfile(tmp) or os.path.getsize(tmp) == 0:
    if os.path.isfile(tmp):
      os.remove(tmp)
    return False
  os.replace(tmp, path)
  return True


def _resolve_path(path):
  if path and os.path.isfile(path):
    return path
  if path:
    base = os.path.splitext(path)[0]
    for ext in (".mp4", ".mp3", ".m4a", ".webm", ".mkv"):
      if os.path.isfile(base + ext):
        return base + ext
  return None


# --------------------------------------------------------------------------
# Trimming: unduh HANYA bagian yang dipotong
# --------------------------------------------------------------------------
_CHUNK = 4 * 1024 * 1024  # ambil dari server asli per 4 MB


class _RangeProxy:
  """Server HTTP lokal (127.0.0.1) yang meneruskan permintaan Range ke URL asli (https).

  Build FFmpeg Android tidak punya https, tapi punya http. FFmpeg membaca
  http://127.0.0.1:PORT/N, dan proxy ini yang mengambil bagian yang diminta saja
  dari server asli. Hanya potongan yang dibutuhkan yang terunduh.
  """

  def __init__(self, streams):
    self.streams = streams
    self.sent = 0  # total byte yang sudah dikirim ke FFmpeg
    self._total = {}
    self._lock = threading.Lock()
    proxy = self

    class Handler(BaseHTTPRequestHandler):
      protocol_version = "HTTP/1.1"

      def log_message(self, *args):
        pass

      def setup(self):
        super().setup()
        try:  # buffer kirim kecil: proxy tidak membaca jauh melebihi yang dibaca FFmpeg
          self.request.setsockopt(socket.SOL_SOCKET, socket.SO_SNDBUF, 65536)
        except OSError:
          pass

      def _serve(self, head_only):
        try:
          idx = int(self.path.split("?")[0].strip("/"))
          total = proxy.total(idx)
        except Exception:  # noqa: BLE001
          self.send_error(502)
          return
        start, end, partial = 0, total - 1, False
        m = re.match(r"bytes=(\d*)-(\d*)", self.headers.get("Range", "") or "")
        if m and (m.group(1) or m.group(2)):
          partial = True
          if m.group(1):
            start = int(m.group(1))
            if m.group(2):
              end = min(int(m.group(2)), total - 1)
          else:  # "bytes=-N" = N byte terakhir
            start = max(0, total - int(m.group(2)))
        if start >= total or start > end:
          self.send_response(416)
          self.send_header("Content-Range", f"bytes */{total}")
          self.send_header("Content-Length", "0")
          self.end_headers()
          return
        self.send_response(206 if partial else 200)
        self.send_header("Content-Type", "application/octet-stream")
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(end - start + 1))
        if partial:
          self.send_header("Content-Range", f"bytes {start}-{end}/{total}")
        self.end_headers()
        if head_only:
          return
        try:
          proxy.pipe(idx, start, end, self.wfile)
        except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError):
          pass  # FFmpeg sudah cukup membaca dan menutup koneksi
        except Exception:  # noqa: BLE001
          self.close_connection = True

      def do_GET(self):
        self._serve(False)

      def do_HEAD(self):
        self._serve(True)

    self.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    self.server.daemon_threads = True
    self.port = self.server.server_address[1]
    threading.Thread(target=self.server.serve_forever, daemon=True).start()

  def _headers(self, idx, extra):
    h = dict(self.streams[idx]["headers"])
    h["Accept-Encoding"] = "identity"
    h.update(extra)
    return h

  def total(self, idx):
    with self._lock:
      if idx in self._total:
        return self._total[idx]
    req = urllib.request.Request(
        self.streams[idx]["url"], headers=self._headers(idx, {"Range": "bytes=0-0"})
    )
    with urllib.request.urlopen(req, timeout=30) as r:
      m = re.search(r"/(\d+)\s*$", r.headers.get("Content-Range", ""))
      total = int(m.group(1)) if m else int(r.headers.get("Content-Length", 0))
    if total <= 0:
      raise ValueError("ukuran file tidak diketahui")
    with self._lock:
      self._total[idx] = total
    return total

  def pipe(self, idx, start, end, out):
    pos = start
    while pos <= end:
      stop = min(pos + _CHUNK - 1, end)
      req = urllib.request.Request(
          self.streams[idx]["url"],
          headers=self._headers(idx, {"Range": f"bytes={pos}-{stop}"}),
      )
      with urllib.request.urlopen(req, timeout=30) as r:
        if r.status != 206:
          raise IOError("server asli tidak mendukung Range")
        remaining = stop - pos + 1
        while remaining > 0:
          block = r.read(min(65536, remaining))
          if not block:
            raise IOError("koneksi ke server asli terputus")
          out.write(block)
          remaining -= len(block)
          self.sent += len(block)
      pos = stop + 1

  def stop(self):
    try:
      self.server.shutdown()
      self.server.server_close()
    except Exception:  # noqa: BLE001
      pass


def _clip_from_streams(ff, streams, mode, start, end, out_path, audio_bitrate,
                       on_progress, cancel_event, title, use_mp3=False):
  """Mengambil hanya rentang [start, end] detik dari stream, lewat proxy lokal."""
  duration = end - start
  base, ext = os.path.splitext(out_path)
  tmp_path = f"{base}.part{ext}"  # ditulis dulu ke file sementara; diganti nama bila sukses
  video_i = next((i for i, s in enumerate(streams) if _has(s["vcodec"])), None)
  audio_i = next((i for i, s in enumerate(streams) if _has(s["acodec"])), None)
  proxy = _RangeProxy(streams)
  done = threading.Event()
  try:
    cmd = [ff, "-y", "-nostdin", "-hide_banner", "-loglevel", "error",
           "-progress", "pipe:1", "-nostats"]
    for i in range(len(streams)):
      cmd += ["-ss", f"{start:.3f}", "-i", f"http://127.0.0.1:{proxy.port}/{i}"]
    cmd += ["-t", f"{duration:.3f}"]
    if mode != "audio":
      if video_i is None:
        raise ValueError("stream video tidak ditemukan")
      cmd += ["-map", f"{video_i}:v:0"]
    if mode != "mute":
      if audio_i is None:
        raise ValueError("stream audio tidak ditemukan")
      cmd += ["-map", f"{audio_i}:a:0"]
    if mode == "audio" and use_mp3:
      cmd += ["-c:a", "libmp3lame", "-b:a", f"{audio_bitrate}k"]
    else:
      cmd += ["-c", "copy"]
    cmd += ["-avoid_negative_ts", "make_zero", tmp_path]

    proc = subprocess.Popen(
        cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
        text=True, errors="replace",
    )

    def watch():
      while not done.is_set():
        if cancel_event is not None and cancel_event.is_set():
          proc.terminate()
          return
        time.sleep(0.3)

    threading.Thread(target=watch, daemon=True).start()

    tail, last_pct = [], 0.0
    t0 = last_t = time.time()
    last_sent = 0
    for line in proc.stdout:
      line = line.strip()
      m = re.match(r"out_time_us=(\d+)", line)
      if m:
        sec = int(m.group(1)) / 1e6
        last_pct = max(last_pct, min(99.9, sec * 100 / duration))
        now = time.time()
        if on_progress is not None and now - last_t >= 0.4:
          speed = (proxy.sent - last_sent) / (now - last_t)
          eta = int((duration - sec) / (sec / (now - t0))) if sec > 0 else None
          on_progress({
              "status": "downloading",
              "percent": round(last_pct, 1),
              "downloaded": proxy.sent,
              "total": None,
              "speed": speed,
              "eta": eta,
              "title": title,
          })
          last_t, last_sent = now, proxy.sent
      elif line and "=" not in line:
        tail.append(line)
    code = proc.wait()
  finally:
    done.set()
    proxy.stop()

  if cancel_event is not None and cancel_event.is_set():
    if os.path.isfile(tmp_path):
      os.remove(tmp_path)
    raise Cancelled()
  if code != 0 or not os.path.isfile(tmp_path) or os.path.getsize(tmp_path) == 0:
    if os.path.isfile(tmp_path):
      os.remove(tmp_path)
    raise RuntimeError(f"ffmpeg gagal (kode {code}): " + " ".join(tail[-3:]))
  os.replace(tmp_path, out_path)
  return proxy.sent


def _download_partial(url, mode, height, audio_bitrate, start, end, out_dir,
                      on_progress, cancel_event):
  """Mengunduh hanya rentang [start, end] detik dan menyimpannya sebagai klip."""
  ff = _ffmpeg_bin()
  opts = {
      **_base_opts(),
      "format": _format_selector(mode, height, True),
      "skip_download": True,
  }
  with YoutubeDL(opts) as ydl:
    info = ydl.extract_info(url, download=False)

  streams = []
  for f in info.get("requested_formats") or [info]:
    if not f.get("url") or f.get("protocol") not in (None, "https", "http"):
      raise ValueError("format ini tidak mendukung unduh sebagian")
    streams.append({
        "url": f["url"],
        "headers": dict(f.get("http_headers") or info.get("http_headers") or {}),
        "vcodec": f.get("vcodec"),
        "acodec": f.get("acodec"),
        "ext": f.get("ext"),
    })

  use_mp3 = False
  if mode == "audio":
    src = next((s for s in streams if _has(s["acodec"])), streams[0])
    if _has_encoder("libmp3lame"):
      use_mp3, ext = True, "mp3"
    else:
      ext = src["ext"] if src["ext"] in ("m4a", "webm", "opus", "ogg") else "m4a"
  else:
    ext = "mp4"

  title = info.get("title") or "video"
  safe = (sanitize_filename(title)[:100].strip()) or "video"
  suffix = f" [clip {int(start)}-{int(end)}s]" + (" (mute)" if mode == "mute" else "")
  out_path = os.path.join(out_dir, f"{safe} [{info.get('id', 'x')}]{suffix}.{ext}")

  _clip_from_streams(
      ff, streams, mode, start, end, out_path, audio_bitrate,
      on_progress, cancel_event, title, use_mp3=use_mp3,
  )
  if on_progress:
    on_progress({"status": "finished", "percent": 100.0})
  size = os.path.getsize(out_path)
  return {
      "ok": True,
      "file": out_path,
      "title": title,
      "mode": mode,
      "size": size,
      "size_text": _fmt_size(size),
      "warning": None,
  }


def download(
    url,
    mode="auto",
    height=None,
    audio_bitrate=192,
    trim=None,
    output_dir=None,
    on_progress=None,
    cancel_event=None,
):
  """Mengunduh satu link.

  Args:
    url: link video/foto.
    mode: "auto" (video+audio), "audio" (audio saja), "mute" (video tanpa suara).
    height: batas resolusi (mis. 1080). None = terbaik (dipakai FB/IG/TikTok).
    audio_bitrate: 128 / 192 / 320 (hanya mode audio).
    trim: (detik_mulai, detik_akhir) atau None untuk video penuh.
    output_dir: folder tujuan. Di Android diisi dari Kotlin.
    on_progress: callback(dict) -> status, percent, downloaded, total, speed, eta.
    cancel_event: threading.Event; set() untuk membatalkan.
  """
  url = _clean(url)
  if mode not in MODES:
    return {"ok": False, "error": f"Mode tidak dikenal: {mode}"}

  out_dir = output_dir or default_output_dir()
  os.makedirs(out_dir, exist_ok=True)

  opts = _base_opts()
  ffmpeg_ok = has_ffmpeg()
  warning = None
  if not ffmpeg_ok:
    if trim:
      return {"ok": False, "error": "Trimming membutuhkan FFmpeg yang belum terpasang."}
    warning = "FFmpeg tidak tersedia: kualitas/format dibatasi."

  cancelled = {"ok": False, "cancelled": True, "error": "Download dibatalkan."}

  start = end = None
  suffix = ""
  if trim:
    start, end = float(trim[0]), float(trim[1])
    if start < 0 or end <= start:
      return {"ok": False, "error": "Waktu akhir harus lebih besar dari waktu mulai."}
    # Cara utama: unduh hanya bagian yang dipotong
    try:
      return _download_partial(
          url, mode, height, audio_bitrate, start, end, out_dir,
          on_progress, cancel_event,
      )
    except Cancelled:
      return cancelled
    except Exception:  # noqa: BLE001
      if cancel_event is not None and cancel_event.is_set():
        return cancelled
      # Cara cadangan: unduh penuh, lalu potong
      warning = "Unduh sebagian gagal; video diunduh penuh lalu dipotong."
    suffix += f" [clip {int(start)}-{int(end)}s]"

  opts["format"] = _format_selector(mode, height, ffmpeg_ok)
  if mode == "mute":
    suffix += " (mute)"
  opts["outtmpl"] = os.path.join(out_dir, f"%(title).100B [%(id)s]{suffix}.%(ext)s")

  if not ffmpeg_ok:
    pass  # tanpa FFmpeg: tidak ada penggabungan/konversi
  elif mode == "audio":
    # MP3 butuh encoder libmp3lame; bila tidak ada, pakai m4a (AAC)
    codec = "mp3" if _has_encoder("libmp3lame") else "m4a"
    opts["postprocessors"] = [{
        "key": "FFmpegExtractAudio",
        "preferredcodec": codec,
        "preferredquality": str(audio_bitrate),
    }]
  else:
    opts["merge_output_format"] = "mp4"
    opts["postprocessors"] = [
        {"key": "FFmpegVideoRemuxer", "preferedformat": "mp4"}  # ejaan asli yt-dlp
    ]

  progress_hook, postprocessor_hook = _make_hooks(on_progress, cancel_event)
  opts["progress_hooks"] = [progress_hook]
  opts["postprocessor_hooks"] = [postprocessor_hook]

  try:
    with YoutubeDL(opts) as ydl:
      info = ydl.extract_info(url, download=True)
      rd = (info.get("requested_downloads") or [{}])[0]
      path = _resolve_path(rd.get("filepath") or ydl.prepare_filename(info))
  except Cancelled:
    return cancelled
  except Exception as e:  # noqa: BLE001
    if cancel_event is not None and cancel_event.is_set():
      return cancelled
    return {"ok": False, "error": _friendly(e), "detail": str(e)}

  if not path:
    return {"ok": False, "error": "File hasil tidak ditemukan."}

  if mode == "mute" and _has(rd.get("acodec")):
    if not _strip_audio(path):
      return {"ok": False, "error": "Gagal menghapus audio (FFmpeg)."}

  if trim:
    if on_progress:
      on_progress({"status": "processing", "percent": 100.0})
    if not _trim_file(path, start, end):
      return {"ok": False, "error": "Gagal memotong video (FFmpeg)."}

  if on_progress:
    on_progress({"status": "finished", "percent": 100.0})
  return {
      "ok": True,
      "file": path,
      "title": info.get("title"),
      "mode": mode,
      "size": os.path.getsize(path),
      "size_text": _fmt_size(os.path.getsize(path)),
      "warning": warning,
  }


# --------------------------------------------------------------------------
# Uji di PC (python downloader.py)
# --------------------------------------------------------------------------
def _parse_time(text):
  """'1:30', '00:01:30' atau '90' -> detik."""
  parts = [float(p) for p in text.strip().split(":")]
  sec = 0.0
  for p in parts:
    sec = sec * 60 + p
  return sec


def _show_progress(p):
  if p["status"] == "downloading":
    speed = f"{p['speed'] / 1048576:.1f} MB/s" if p.get("speed") else "-"
    print(f"\r  {p['percent']:5.1f}%  {speed:>10}  sisa {p.get('eta') or '-'}s   ", end="")
  elif p["status"] == "processing":
    print("\r  Memproses (menggabungkan / mengonversi / memotong)...   ", end="")


if __name__ == "__main__":
  # Pengaturan khusus PC kamu (hanya untuk pengujian, tidak dipakai di Android)
  configure(
      ffmpeg_location=(
          r"C:\Users\Akkukri\Downloads\ffmpeg-9.0.2-essentials_build"
          r"\ffmpeg-9.0.2-essentials_build\bin"
      ),
      node_path=r"C:\Program Files\nodejs\node.exe",
  )
  OUT_DIR = r"C:\Users\Akkukri\Downloads\Download_Youtube\Hasil"

  print("=== VIDSNAP - UJI DOWNLOADER ===")
  link = input("Masukkan link: ").strip()
  platform = detect_platform(link)
  if not platform:
    raise SystemExit("Link tidak didukung (YouTube / Facebook / Instagram / TikTok).")
  print(f"Platform terdeteksi: {platform}")

  print("\nMode: 1. Auto (video+audio)  2. Audio  3. Mute (tanpa suara)")
  mode = MODES[{"1": 0, "2": 1, "3": 2}.get(input("Pilih (1/2/3) [1]: ").strip() or "1", 0)]

  height, bitrate, trim = None, 192, None
  if platform == "youtube":
    print("\nMengambil info video...")
    info = get_video_info(link)
    if not info["ok"]:
      raise SystemExit(f"Gagal: {info['error']}")
    print(f"\nJudul : {info['title']}\nDurasi: {info['duration_text']}")

    if mode == "audio":
      for i, a in enumerate(info["audio_options"], 1):
        print(f"{i}. {a['label']:<18} ~{a['size_text']}")
      bitrate = info["audio_options"][int(input("Pilih kualitas [2]: ") or 2) - 1]["bitrate"]
    else:
      key = "size_mute_text" if mode == "mute" else "size_auto_text"
      for i, r in enumerate(info["resolutions"], 1):
        print(f"{i}. {r['label']:<7} MP4   ~{r[key]}")
      height = info["resolutions"][int(input("Pilih resolusi: ")) - 1]["height"]

    if input("\nAktifkan trimming? (y/N): ").strip().lower() == "y":
      t_start = _parse_time(input("Mulai  (HH:MM:SS): "))
      t_end = _parse_time(input("Akhir  (HH:MM:SS): "))
      trim = (t_start, t_end)
  else:
    print("Download otomatis dimulai...")

  result = download(
      link, mode, height=height, audio_bitrate=bitrate, trim=trim,
      output_dir=OUT_DIR, on_progress=_show_progress,
  )
  print()
  if result["ok"]:
    print(f"Berhasil! {result['file']} ({result['size_text']})")
  else:
    print(f"Gagal: {result['error']}")
