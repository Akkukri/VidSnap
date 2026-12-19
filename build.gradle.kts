// Versi plugin dipilih sebagai satu paket yang saling cocok.
// Jangan upgrade AGP/Kotlin tanpa mengecek kompatibilitas Chaquopy di chaquo.com/chaquopy/doc
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
    id("com.chaquo.python") version "15.0.1" apply false
}
