"""bridge.py - jembatan Kotlin <-> Python.

Kotlin memanggil fungsi di sini lewat Chaquopy. Semua hasil dikembalikan sebagai
string JSON supaya mudah dibaca Kotlin (org.json.JSONObject).
"""
import json
import os
import threading

import downloader as dl

_cancel_events = {}


def setup(ffmpeg_path=None, node_path=None, cookies_file=None):
  """Dipanggil sekali saat aplikasi mulai. Isi None bila tidak tersedia."""
  if ffmpeg_path:
    # Supaya proses ffmpeg yang dibuat yt-dlp menemukan libav*.so di folder yang sama
    os.environ["LD_LIBRARY_PATH"] = os.path.dirname(ffmpeg_path)
  dl.configure(
      ffmpeg_location=ffmpeg_path, node_path=node_path, cookies_file=cookies_file
  )


def detect(url):
  """'youtube' | 'facebook' | 'instagram' | 'tiktok' | None."""
  return dl.detect_platform(url)


def info_json(url):
  return json.dumps(dl.get_video_info(url))


def cancel(task_id):
  event = _cancel_events.get(task_id)
  if event is not None:
    event.set()


def download_json(
    task_id, url, mode, height, bitrate, trim_start, trim_end, out_dir, listener
):
  """Mengunduh. `listener` adalah objek Kotlin dengan method onProgress(String)."""
  event = threading.Event()
  _cancel_events[task_id] = event

  def on_progress(p):
    try:
      listener.onProgress(json.dumps(p))
    except Exception:  # noqa: BLE001 - kegagalan UI tidak boleh menghentikan download
      pass

  trim = None
  if trim_start is not None and trim_end is not None:
    trim = (float(trim_start), float(trim_end))

  try:
    result = dl.download(
        url,
        mode,
        height=int(height) if height is not None else None,
        audio_bitrate=int(bitrate or 192),
        trim=trim,
        output_dir=out_dir,
        on_progress=on_progress,
        cancel_event=event,
    )
  finally:
    _cancel_events.pop(task_id, None)
  return json.dumps(result)