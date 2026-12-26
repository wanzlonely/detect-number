# Deploy backend MetaDetect (Vercel + Upstash)

## 1. Prasyarat
- Akun Vercel
- Redis Upstash (REST URL + TOKEN)
- Google Cloud OAuth Web Client ID (sama dengan WEB_CLIENT_ID di MainActivity.kt)

## 2. Deploy
```bash
npx vercel@latest link
npx vercel@latest env add UPSTASH_REDIS_REST_URL
npx vercel@latest env add UPSTASH_REDIS_REST_TOKEN
npx vercel@latest env add GOOGLE_WEB_CLIENT_ID
npx vercel@latest env add OWNER_EMAIL
npx vercel@latest --prod
```

Salin domain produksi ke secret `METADETECT_AUTH_API_BASE_URL` (GitHub Actions / build lokal).

## 3. Env checklist

| Nama | Wajib | Keterangan |
|------|-------|------------|
| UPSTASH_REDIS_REST_URL | ya | REST Upstash |
| UPSTASH_REDIS_REST_TOKEN | ya | Token Upstash |
| GOOGLE_WEB_CLIENT_ID | ya | Web OAuth client ID |
| OWNER_EMAIL | disarankan | Email owner |
| OWNER_GOOGLE_SUB | alternatif | Google sub owner |

## 4. Uji
```bash
bash scripts/test-auth-endpoints.sh https://YOUR-DOMAIN.vercel.app
curl -s https://YOUR-DOMAIN.vercel.app/api/health
```

## 5. Endpoint
GET /api/health · POST /api/auth/nonce · POST /api/auth/google · POST /api/auth/setup · POST /api/auth/login · GET /api/auth/me · POST /api/auth/logout · GET /api/owner/accounts?q=
