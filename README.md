# 🎬 LayarKita (LK21) — Premium Android Movie Streaming App

![Android](https://img.shields.io/badge/Platform-Android-green.svg?style=flat&logo=android)
![Kotlin](https://img.shields.io/badge/Language-Kotlin-purple.svg?style=flat&logo=kotlin)
![Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-blue.svg?style=flat&logo=jetpackcompose)
![ExoPlayer](https://img.shields.io/badge/Player-Media3%20ExoPlayer-red.svg?style=flat)
![Firebase](https://img.shields.io/badge/Backend-Firebase%20Firestore-orange.svg?style=flat&logo=firebase)

**LayarKita (LK21)** adalah aplikasi streaming film modern berbasis Android native yang mengusung antarmuka bergaya **Netflix Dark Theme**. Dipersenjatai dengan **Jetpack Compose**, **Media3 ExoPlayer**, **Jsoup Web Scraper**, **Stream Sniffer Interceptor**, dan **Konfigurasi Domain Dinamis Firestore**, aplikasi ini memberikan pengalaman menonton film dan serial TV HD dengan cepat, tanpa iklan mengganggu, serta hemat kuota.

---

## ✨ Fitur Utama (*Key Features*)

- 🎨 **Antarmuka Bergaya Netflix (Material 3)**: Desain mewah berbasis Jetpack Compose dengan skema warna merah khas Netflix (`#E50914`), banner interaktif, poster grid responsif, dan animasi transisi yang mulus.
- ⚡ **Pemutar Video Native ExoPlayer**: Pemutaran video HLS (`.m3u8`) dan `.mp4` menggunakan Google Media3 ExoPlayer native yang cepat dan hemat daya.
- 📊 **Real-time Download Speedometer**: Fitur pengukur kecepatan unduh/streaming langsung (*real-time speed tracking*) pada pemutar video (contoh: `2.4 MB/s`).
- 🔄 **Indikator Loading Kustom**: Komponen `LK21LoadingIndicator` eksklusif dengan busur merah berputar di atas cincin lingkaran biru berlapis teks status putih tebal.
- 🎯 **Smart Stream Sniffer**: Sistem penyergap otomatis (*Network Interceptor*) yang mendeteksi link video asli dari berbagai server pemutar (`videonode.de`, `hydrax`, `cast`, `p2p`, `abyssplayer`, `iamcdn`).
- 🌐 **Konfigurasi Domain Dinamis (Firestore)**: Domain situs dan host player dikelola secara dinamis via Firebase Firestore (`app_config/domains`), sehingga aplikasi tetap berjalan meskipun domain utama berganti.
- 📺 **Dukungan Android TV & D-Pad Navigation**: Kompatibel dengan Smart TV & Android Box menggunakan kontrol D-Pad Remote Control.
- 📺 **Serial TV & Manajemen Episode**: Mendukung navigasi Season dan Episode serial TV secara otomatis dengan deteksi slug URL presisi.
- 📥 **Unduhan & Riwayat Tontonan**: Fitur penyimpanan riwayat film yang telah ditonton dan manajemen unduhan video.

---

## 🛠️ Teknologi & Library (*Tech Stack*)

| Komponen | Teknologi / Library |
| :--- | :--- |
| **Bahasa Utama** | 100% Kotlin |
| **UI Toolkit** | Jetpack Compose (Material 3) |
| **Media Player** | AndroidX Media3 ExoPlayer (`androidx.media3:media3-exoplayer`) |
| **Parsing HTML** | Jsoup (`org.jsoup:jsoup:1.17.2`) |
| **Jaringan (HTTP)** | OkHttp3 & Retrofit2 |
| **Database & Config** | Firebase Firestore & SharedPreferences |
| **Concurrency** | Kotlin Coroutines & StateFlow |
| **Image Loading** | Coil (`io.coil-kt:coil-compose`) |

---

## 📱 Tampilan Antarmuka (*Screenshots*)

```text
┌─────────────────────────┐  ┌─────────────────────────┐  ┌─────────────────────────┐
│     BERANDA / HOME      │  │      DETAIL FILM        │  │     PEMUTAR VIDEO       │
├─────────────────────────┤  ├─────────────────────────┤  ├─────────────────────────┤
│ [🔥 BANNER UTAMA      ] │  │ [ BANNER UTAMA        ] │  │ ┌─────────────────────┐ │
│ 🎬 Populer di LayarKita │  │ 🎬 Judul Film (2026)    │  │ │ ▶ Native ExoPlayer  │ │
│ [📷][📷][📷][📷][📷]    │  │ ⭐ 8.8/10 • 2j 15m      │  │ │ ⚡ 2.4 MB/s Speed   │ │
│ 📺 Serial TV & Anime    │  │ 📜 Sinopsis Lengkap...  │  │ └─────────────────────┘ │
│ [📷][📷][📷][📷][📷]    │  │ 🔘 [PLAY] [SERVERS...]  │  │ ⏪  ⏸️  ⏩  ⚙️ Fullscreen │
└─────────────────────────┘  └─────────────────────────┘  └─────────────────────────┘
```

---

## 🚀 Cara Menjalankan Proyek (*Getting Started*)

### Prasyarat:
* Android Studio Jellyfish / Koala / Ladybug atau versi lebih baru.
* JDK 17 / Kotlin 2.0+
* Perangkat Android / Emulator (API Level 24+ / Android 7.0+)

### Langkah Kloning & Kompilasi:

```bash
# 1. Kloning repositori GitHub
git clone https://github.com/Nikkk0/lk21.git

# 2. Masuk ke direktori proyek
cd lk21

# 3. Kompilasi aplikasi mengunakan Gradle Wrapper
./gradlew assembleDebug
```

---

## 🤝 Kontribusi

Kontribusi selalu terbuka! Jika Anda menemukan kendala (*bug*) atau ingin menambahkan fitur baru, silakan buka *Issue* atau kirimkan *Pull Request*.

---

## 📜 Lisensi

Proyek ini dikembangkan untuk tujuan edukasi dan riset pengembangan aplikasi Android Native berbasis Jetpack Compose.
