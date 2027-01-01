# 📱 Find My Phone (Mobile Tracker HP)

Aplikasi Android berbasis **Kotlin & Jetpack Compose** untuk membantu memantau lokasi perangkat dan terhubung dengan backend **Cloudflare Workers (Hono/TypeScript)**. Dilengkapi mekanisme pengecekan pembaruan otomatis (*auto-update pop-up*) melalui **GitHub Releases**.

## ⬇️ Unduh Aplikasi

Unduh versi terbaru langsung dari halaman rilis GitHub:

* **Versi terbaru:** `v1.1` (`versionCode: 2`)
* **Download APK:** [find-my-phone.apk](https://github.com/Hakkul/mobile-tracker-hp/releases/latest/download/find-my-phone.apk)
* **Semua rilis:** [GitHub Releases](https://github.com/Hakkul/mobile-tracker-hp/releases)

## ✨ Fitur Utama

* **Pelacakan Lokasi:** Menggunakan Google Play Services Location untuk membaca koordinat perangkat.
* **Koneksi Backend API:** Komunikasi data menggunakan OkHttp ke layanan Cloudflare Workers.
* **Cek Update Otomatis:** Memeriksa versi terbaru dari endpoint `/api/app/version` saat aplikasi dibuka dan menampilkan pop-up pembaruan jika tersedia versi baru.

## 🛠️ Teknologi yang Digunakan

* **Bahasa & UI:** Kotlin, Jetpack Compose, Material 3
* **Location Services:** `com.google.android.gms:play-services-location:21.3.0`
* **Networking:** `com.squareup.okhttp3:okhttp:4.12.0`
* **Backend API:** Hono (TypeScript) di Cloudflare Workers
* **Konfigurasi SDK:**
  * `minSdk`: 24 (Android 7.0)
  * `compileSdk` / `targetSdk`: 37

## 🚀 Cara Build dari Source Code

1. Clone repositori ini:
   ```bash
   git clone [https://github.com/Hakkul/mobile-tracker-hp.git](https://github.com/Hakkul/mobile-tracker-hp.git)
   cd mobile-tracker-hp
