# Android Mods Manager

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [Русский](README.ru.md) · [Português (Brasil)](README.pt-BR.md) · Bahasa Indonesia · [Türkçe](README.tr.md) · [Español](README.es.md)

Android Mods Manager memungkinkan Anda mencari, menginstal, dan memperbarui aplikasi dari Android Mods Tools dalam satu layar.

- **Persyaratan** — Khusus Android 15 (API 35) atau lebih baru pada ARM64 (`arm64-v8a`). Root dan Vector tidak diperlukan untuk penggunaan normal.
- **Unduh** — Dapatkan APK dari [GitHub Releases](https://github.com/Android-Mods-Tools/AndroidModsManager/releases).

## Katalog publik

Anda dapat menyegarkan [katalog publik](../catalog/apps.json) saat aplikasi sedang berjalan. Salinan katalog yang dibuat dari file yang sama saat build sudah dibundel di dalam APK, sehingga Anda tetap dapat menelusuri daftar aplikasi secara offline.

Saat ini katalog mencantumkan sembilan aplikasi:

- Android Mods Manager
- Dark App Tools
- Package Installer Compatibility
- Tail ADB
- Legacy Game Tools
- Rain Compatibility Tools
- Profile Tools
- Speaker Sound Tools
- App Isolation Tools

## Fitur utama

- **Pencarian** — Cari berdasarkan nama aplikasi, deskripsi, atau nama paket, lalu saring menurut status pemasangan (terpasang atau belum terpasang).
- **Pemeriksaan rilis** — Memeriksa rilis publik GitHub secara paralel, hingga 4 sekaligus tanpa autentikasi atau hingga 6 menggunakan token akses pribadi GitHub (opsional). Menggunakan ETag untuk mendeteksi perubahan, memakai ulang data cache saat menerima respons HTTP 304, serta menyesuaikan waktu coba ulang sesuai batas permintaan.
- **Pembaruan** — Di tab **Pembaruan**, unduh pembaruan secara massal lalu instal APK yang sudah siap secara berurutan. Gunakan opsi **Sertakan rilis pratinjau** di **Setelan** untuk menentukan apakah prarilis ditampilkan sebagai kandidat pembaruan.
- **Verifikasi APK** — Sebelum instalasi, pengelola memverifikasi nama paket, sertifikat penandatanganan, hash SHA-256, versi, dan kompatibilitas APK yang diunduh dengan versi Android perangkat (`minSdk`). APK yang dapat di-debug (`debuggable`) maupun khusus pengujian (`test-only`) akan ditolak.
- **Migrasi** — Untuk aplikasi yang didukung dan mengalami perubahan nama paket, layar detail aplikasi menampilkan petunjuk migrasi saat paket sebelumnya terdeteksi.
- **Tampilan dan bahasa** — Antarmuka Material 3 mendukung tema terang dan gelap serta memungkinkan peralihan di antara seluruh 10 bahasa yang didukung.
- **Lisensi** — Di **Setelan → Lisensi**, cari daftar komponen dan buka setiap entri untuk membaca teks lisensi serta pemberitahuan hak ciptanya.

## Memilih pemasang

Di **Setelan → Pemasang**, pilih pemasang bawaan Android, Shizuku, root, Sui, atau pemasang APK pihak ketiga. Untuk pemasang pihak ketiga, Anda dapat menentukan satu aplikasi tertentu atau memilihnya setiap kali menginstal.

- Shizuku dan Sui hanya muncul sebagai opsi jika terdeteksi. Jika pemasang yang telah dipilih tidak lagi terdeteksi, opsi tersebut tetap ditampilkan sebagai “tidak tersedia”.
- Saat Anda memilih root, Shizuku, atau Sui, pengelola langsung memeriksa izin dan hanya menyimpan pilihan jika akses diberikan.

## Bahasa yang didukung

Aplikasi ini mendukung 10 bahasa:

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

Anda dapat mengganti bahasa tampilan melalui pemilih bahasa di dalam aplikasi (bahasa sistem ditambah seluruh 10 bahasa) maupun melalui pengaturan bahasa per aplikasi pada Android 13+ (`locales_config.xml`).

## Build rilis

Build rilis menggunakan R8 untuk mengoptimalkan kode (`minifyEnabled`) dan menghapus resource yang tidak terpakai (`shrinkResources`). Agar ukuran APK tetap ringkas, build hanya menargetkan ABI `arm64-v8a`, hanya menyertakan resource untuk 10 bahasa yang didukung, serta mengecualikan informasi build dan metadata pustaka yang tidak diperlukan.

[Panduan build dan penandatanganan](releasing.md) · [MIT License](../LICENSE)

## Dukung pengembangan

Jika proyek ini bermanfaat bagi Anda, Anda bisa mendukung pengembangannya melalui [GitHub Sponsors](https://github.com/sponsors/ryuya0124).

[![Dukung pengembangan](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
