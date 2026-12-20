# PD Official Communication Center — Deployment Guide

This service provides a shared HTTPS API and responsive web Admin Dashboard for **PD MESSAGES OFFICIAL** announcements. It is **completely independent** of Android's carrier SMS provider and independent of the GitHub Releases Smart Auto Update system.

## 1. Zero-Hardcoded-Secret Setup

No password is stored anywhere in this repository, the Android app, or the frontend JS.

Generate a strong `scrypt` password hash on your own machine or server terminal:

```bash
node -e "
import('node:crypto').then(crypto => {
  const pwd = process.argv[1];
  const salt = crypto.randomBytes(16);
  const hash = crypto.scryptSync(pwd, salt, 64);
  console.log('scrypt:' + salt.toString('hex') + ':' + hash.toString('hex'));
});
" "YOUR_CHOSEN_INITIAL_PASSWORD"
```

Store the resulting `scrypt:...` string in your host's **environment secrets** as `ADMIN_PASSWORD_HASH`.

Alternatively, on first boot you may set `ADMIN_PASSWORD` temporarily (the server hashes it into `DATA_DIR/store.json` using `scrypt` with a random salt), then immediately remove `ADMIN_PASSWORD` from the environment. You can rotate the password anytime from the Admin Dashboard or Android `Settings → Admin Center`.

## 2. Running with HTTPS

Deploy behind any TLS-terminating host/reverse proxy (e.g., Caddy, Nginx, Render, Railway, Fly.io, Cloud Run) pointing to `node server.js` on `PORT` (default `8787`), with persistent storage mounted at `DATA_DIR`.

Set:
- `ADMIN_PASSWORD_HASH` (secret)
- `DATA_DIR` (persistent directory)
- `ALLOWED_ORIGINS` (your exact HTTPS Admin Dashboard origin if hosted on a separate domain)
- `TRUST_PROXY=true` (when behind a trusted reverse proxy so rate limiting sees real client IPs)

Then enter your deployed `https://...` URL in PD MESSAGES under `Settings → Admin Center`.

## 3. Delivery & Push Architecture

- **Implemented now**: REST pull sync (`GET /api/v1/announcements?since=...`), read receipts (`POST /api/v1/announcements/:id/read`), local Room storage with deletion tombstones, and **WorkManager periodic background sync** (every 6 hours when connected) posting to the dedicated `pd_official_announcements_v1` notification channel.
- **Instant push (future external step)**: Because this project intentionally excludes Firebase/FCM per preservation rules, instant push delivery when the app is killed requires connecting your own external push relay (e.g., UnifiedPush, WebSocket foreground service, or FCM configured outside this repo). The backend is structured so a push hook can be invoked right after status transitions to `PUBLISHED`.

## 4. Security Notes

- Admin auth uses password-only verification with `scrypt` + constant-time `timingSafeEqual`.
- Failed login attempts are rate-limited per IP (default: 5 attempts / 15 minutes).
- Bearer session tokens are cryptographically random (32 bytes), stored hashed in memory, expire automatically (default 4h), and are revoked on logout or password change.
- All announcement text is stripped of HTML/scripts/control chars on both server and Android client; only `https://` URLs are allowed for images and action links.
- Admin Dashboard renders exclusively via DOM `textContent` (no `innerHTML`).
