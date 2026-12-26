# Password login + setup verification polish

## Status
Implementasi sudah disiapkan. Karena ukuran file `MainActivity.kt` / `index.html` besar, push konten penuh sempat gagal dan `MainActivity.kt` di `main` sempat rusak (placeholder).

## Cara restore + apply (wajib dijalankan sekali)

```bash
cd detect-number
git pull

# 1) Pulihkan MainActivity dari commit bagus
git checkout 158298683371bbc199c74fb637c2f71cf1dc3c83 -- app/src/main/java/com/wadetector/app/MainActivity.kt

# 2) Terapkan patch login password (Kotlin)
patch -p1 < patches/MainActivity.password-login.patch

# 3) Terapkan patch UI (index.html) — jika file patch sudah ada
# patch -p1 < patches/index.html.auth-login.patch

git add -A
git commit -m "feat(auth): username/password login + setup verification UX"
git push
```

Atau:
```bash
bash scripts/apply-auth-login-patch.sh
```

## Yang ditambahkan

### Android (`MainActivity.kt`)
- `loginWithPassword(login, password)` → `POST /api/auth/login`
- `@JavascriptInterface fun loginWithPassword`
- Validasi native ekstra pada `submitAccountSetup`

### UI (`index.html`)
- Form login username/email + password di kartu guest (selain Google)
- Validasi live, hint error/ok, password strength pada setup
- Loading state bersama Google / password / create account
- Judul setup: **Lengkapi verifikasi akun**

### Backend
Tidak diubah — endpoint `POST /api/auth/login` sudah ada.
