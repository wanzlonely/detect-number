# MetaDetect Account Authentication (preview branch)
This branch adds Vercel Function endpoints:
- POST /api/auth/google: verify Google ID token and determine if setup is needed.
- POST /api/auth/setup: create username/password profile linked to verified Google identity.
- POST /api/auth/login: username/email + password login.
- Stable server-generated Account ID: MD- + 16 uppercase hexadecimal characters.
- Passwords are scrypt-hashed with a unique random salt.
- Accounts and Google/email/username indexes are stored in Upstash Redis.

## Vercel environment variables
- UPSTASH_REDIS_REST_URL
- UPSTASH_REDIS_REST_TOKEN
- GOOGLE_WEB_CLIENT_ID (same Web OAuth client ID used in Credential Manager)
- ACCOUNT_SESSION_SECRET (random secret, minimum 32 characters)

## Integration and production hardening still required
Android/WebView must POST the native Google ID token to /api/auth/google, show account setup when setupRequired is true, then submit username/password/display name plus ID token to /api/auth/setup. Store the returned session securely in Android encrypted storage, not localStorage, and attach it to protected API requests. Add rate limiting, session verification middleware, recovery flow, owner-only account lookup and owner role bootstrap. Configure Google OAuth Android client with package com.wadetector.app and correct signing SHA-1; use the matching Web client ID in Credential Manager and Vercel.

These endpoints are a backend foundation only, not a production-ready integrated auth release. Do not deploy until Android integration, secure session storage, rate limiting, owner permissions and CI tests are complete.
