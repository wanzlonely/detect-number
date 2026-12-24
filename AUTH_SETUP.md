# MetaDetect Account Authentication

Sistem akun MetaDetect memakai Google Sign-In untuk verifikasi identitas, lalu mewajibkan pengguna baru membuat username, password, dan nama tampilan.

## Alur akun

1. Android Credential Manager mengambil Google ID token dengan nonce sekali pakai dari backend.
2. POST /api/auth/nonce membuat nonce acak dengan masa berlaku 5 menit.
3. POST /api/auth/google memverifikasi token melalui Google tokeninfo, audience, issuer, email terverifikasi, kedaluwarsa, dan nonce yang hanya boleh dipakai sekali.
4. Akun baru menerima setup ticket berumur 10 menit dan harus mengisi username (3–20 karakter), nama tampilan (maksimal 40 karakter), dan password (10–128 karakter; minimal 10).
5. Backend membuat Account ID unik dengan format MD- + 16 karakter heksadesimal, menyimpan password menggunakan scrypt + salt acak, serta indeks akun di Upstash Redis.
6. Backend memberikan session token acak yang berlaku 30 hari. Android menyimpan token bersama profil akun dalam SharedPreferences terenkripsi AES-GCM; kunci AES disimpan di Android Keystore. Token tidak masuk ke WebView/localStorage.
7. Saat aplikasi dibuka, Android memvalidasi session ke GET /api/auth/me. Logout memanggil POST /api/auth/logout untuk mencabut token di server.
8. Owner dapat mencari akun lewat GET /api/owner/accounts?q=...; backend selalu memvalidasi role owner dan session.

## Vercel environment variables

Wajib:
- UPSTASH_REDIS_REST_URL
- UPSTASH_REDIS_REST_TOKEN
- GOOGLE_WEB_CLIENT_ID — Web OAuth Client ID yang sama dengan WEB_CLIENT_ID pada MainActivity.kt.

Untuk menetapkan owner pertama kali, isi salah satu:
- OWNER_EMAIL — email Google terverifikasi milik owner, atau
- OWNER_GOOGLE_SUB — Google subject ID owner.

Role owner diberikan oleh backend setelah identitas Google terverifikasi. Jangan mengandalkan role dari data UI/perangkat.

Jangan mengisi ACCOUNT_SESSION_SECRET: versi ini menggunakan session token acak yang disimpan sebagai hash di Redis dan dapat dicabut.

## Alamat backend untuk APK

Build APK harus mengetahui domain Vercel tempat API di-deploy. Berikan alamat root HTTPS, tanpa trailing slash.

Linux/macOS:
```bash
METADETECT_AUTH_API_BASE_URL="https://<domain-vercel-anda>" gradle assembleDebug
```

Gradle property:
```bash
gradle assembleDebug -PmetadetectAuthApiBaseUrl="https://<domain-vercel-anda>"
```

GitHub Actions dapat menerima alamat itu dari repository secret bernama METADETECT_AUTH_API_BASE_URL. Jika tidak diberikan, aplikasi tetap dapat dibangun tetapi alur akun akan menampilkan pesan bahwa backend belum dikonfigurasi.

Jangan memakai URL preview yang berubah-ubah sebagai endpoint produksi. Gunakan domain proyek Vercel yang stabil.

## Google OAuth Android

Di Google Cloud Console, buat dua OAuth Client ID dalam project Google Cloud yang sama:

1. **Web application**: ID-nya harus sama dengan WEB_CLIENT_ID di aplikasi dan GOOGLE_WEB_CLIENT_ID di Vercel.
2. **Android**: package name harus tepat `com.wadetector.app`, dan SHA-1 harus sama dengan sertifikat APK yang dipasang.

CI menggunakan signing key tetap dari paket privat `MetaDetect-CI-Signing-Key.zip`.

Buat Android OAuth Client di Google Cloud Console dengan:
- Package name: `com.wadetector.app`
- SHA-1: `DF:05:1C:39:9C:21:6C:F2:8C:ED:BB:39:84:F4:90:A3:13:D8:61:8B`

Buat GitHub Actions repository secrets:
- `METADETECT_KEYSTORE_BASE64`: base64 satu baris dari file `metadetect-ci-debug.p12`.
- `METADETECT_KEYSTORE_PASSWORD`: isi `KEYSTORE_PASSWORD.txt` dari paket signing key.
- `METADETECT_KEY_ALIAS`: `metadetect-ci`.
- `METADETECT_KEY_PASSWORD`: isi `KEY_PASSWORD.txt` dari paket signing key.

Contoh membuat base64 di Termux setelah mengekstrak ZIP:
```sh
cd metadetect-ci-signing
base64 metadetect-ci-debug.p12 | tr -d '\\n'
```

Jangan commit file keystore atau password ke repository publik dan jangan bagikan isi secrets. Workflow sengaja menghentikan build jika signing secrets belum lengkap, agar APK tidak ditandatangani dengan SHA-1 acak.

Setelah empat secrets disimpan, jalankan **Actions → Build Android APK → Run workflow**. Versi APK berikutnya adalah 1.0.1. SHA-1 juga dicetak pada langkah **Verify APK signing certificate**.

Jangan pernah menaruh Google OAuth client secret di aplikasi Android.

## API endpoints

| Method | Endpoint | Fungsi |
|---|---|---|
| POST | /api/auth/nonce | Menerbitkan nonce Google satu kali |
| POST | /api/auth/google | Memverifikasi Google ID token; login atau meminta setup |
| POST | /api/auth/setup | Membuat akun dengan setup ticket |
| POST | /api/auth/login | Login username/email + password (endpoint backend) |
| GET | /api/auth/me | Memvalidasi session bearer |
| POST | /api/auth/logout | Mencabut session bearer |
| GET | /api/owner/accounts?q=... | Pencarian akun khusus owner |

Semua respons auth memakai Cache-Control: no-store. Password dan token sesi tidak pernah dikembalikan di data profil akun.

## Catatan audit / batas yang masih perlu diverifikasi

- Rate limit berbasis IP disimpan di Upstash Redis.
- Pendaftaran memakai Lua script agar pemakaian Google subject, email, dan username tidak saling bertabrakan.
- Owner console tidak bisa diakses hanya dengan mengubah UI; API memeriksa session dan role.
- Pengujian integrasi login end-to-end tetap membutuhkan environment Vercel/Upstash dan konfigurasi Google OAuth yang benar.
- Build APK belum membuktikan bahwa OAuth Cloud Console dan backend production sudah dikonfigurasi; lakukan pengujian Google login di perangkat nyata setelah konfigurasi di atas tersedia.
