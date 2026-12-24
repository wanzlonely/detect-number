# MetaDetect Engine

Aplikasi Android native untuk **mengecek status nomor WhatsApp secara massal** (batch checker).

![Platform](https://img.shields.io/badge/platform-Android-green)
![Language](https://img.shields.io/badge/language-Kotlin-blue)
![Min SDK](https://img.shields.io/badge/minSdk-24-orange)

## Fitur

- **Batch Check** — Input banyak nomor sekaligus (satu per baris)
- **Status Deteksi**:
  - `◈ READY` (hijau) → Nomor aktif & siap dipakai
  - `◐ COOLDOWN` (kuning) → Nomor dalam masa tunggu
  - `⊘ LAINNYA` (merah) → Blocked / Banned / Invalid / Error
- **Informasi Tambahan**: Negara, Cooldown time, Masked email
- **Salin Ready** — Copy semua nomor yang status Ready
- **Salin Laporan** — Copy seluruh hasil check
- **Konfigurasi Versi** — Ubah versi WhatsApp client & iOS version
- **Device Rotation** — Otomatis ganti device fingerprint (iPhone series)

## Cara Build

### Prerequisites
- Android Studio Ladybug / Hedgehog atau lebih baru
- JDK 17
- Android SDK 34

### Langkah
```bash
# Clone
git clone https://github.com/wanzlonely/detect-number.git
cd detect-number

# Buka di Android Studio, sync Gradle, lalu Build → Build APK(s)
# Atau via command line (setelah generate gradle wrapper):
./gradlew assembleDebug
```

APK akan berada di:
`app/build/outputs/apk/debug/app-debug.apk`

### GitHub Actions
Setiap push ke branch `main` akan otomatis build APK.  
Download artifact dari tab **Actions**.

## Struktur Proyek

```
detect-number/
├── .github/workflows/build-apk.yml   # CI build APK
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/
│       │   ├── wa_engine.html        # Bridge HTML
│       │   └── wa_detector_bundle_3.js  # Engine JS
│       └── java/com/wadetector/app/
│           └── MainActivity.kt       # UI + Logika
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

## Arsitektur

1. **UI** dibuat sepenuhnya programmatic (dark theme + monospace)
2. **WebView tersembunyi** menjalankan engine JavaScript
3. **JavascriptInterface** sebagai bridge antara Kotlin ↔ JS
4. **OkHttp** untuk request ke endpoint WhatsApp
5. **Dual-probe**: endpoint exist → (jika perlu) endpoint code
6. Parsing response dilakukan di sisi JS

## Konfigurasi

Tekan tombol **⚙ VERSI** untuk mengatur:
- Versi WhatsApp client (default: `2.26.49.77`)
- Versi iOS (default: `18.2`)

## Catatan

- Delay antar nomor: 450–950ms (random) untuk mengurangi risiko rate-limit
- Device fingerprint di-rotate otomatis dari pool iPhone
- Engine JS memuat mapping MCC/MNC & country profile lengkap

## License

Private / Personal use.
