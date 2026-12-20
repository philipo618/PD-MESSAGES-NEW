// PD MESSAGES OFFICIAL — Cloudflare Workers + D1 Backend
// Zero external dependencies. 100% Web Crypto + Parameterized D1 SQL.
// API-compatible with OfficialCommunicationRepository.kt and the responsive Admin Website.

const VALID_CATEGORIES = new Set([
  "ANNOUNCEMENT",
  "FEATURE",
  "SECURITY",
  "MAINTENANCE",
  "RELEASE_NOTE",
  "SUPPORT",
]);
const VALID_PRIORITIES = new Set(["LOW", "NORMAL", "HIGH", "URGENT"]);
const VALID_AUDIENCES = new Set(["ALL", "ANDROID_APP", "BETA"]);
const VALID_STATUSES = new Set(["DRAFT", "SCHEDULED", "PUBLISHED", "FAILED", "ARCHIVED"]);

const SCRIPT_STYLE_RE = /<(script|style|iframe|object|embed)[^>]*>[\s\S]*?<\/\1>/gi;
const HTML_TAG_RE = /<[^>]*>/g;
const CONTROL_CHAR_RE = /[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g;

const PBKDF2_ITERATIONS = 100_000;
const MAX_AVATAR_BYTES = 512 * 1024;
const DEFAULT_CHANNEL_NAME = "PD MESSAGES OFFICIAL";
const DEFAULT_SESSION_TTL_MS = 4 * 60 * 60 * 1000;
const DEFAULT_MAX_LOGIN_ATTEMPTS = 5;
const DEFAULT_RATE_WINDOW_MS = 15 * 60 * 1000;

const SECURITY_HEADERS = {
  "X-Content-Type-Options": "nosniff",
  "X-Frame-Options": "DENY",
  "Referrer-Policy": "no-referrer",
  "Content-Security-Policy":
    "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' https: data: blob:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'",
};

const SCHEMA_STATEMENTS = [
  `CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT NOT NULL, updated_at INTEGER NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS channel_avatar_blob (id INTEGER PRIMARY KEY CHECK (id = 1), mime TEXT NOT NULL, data_base64 TEXT NOT NULL, updated_at INTEGER NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS announcements (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'ANNOUNCEMENT',
    priority TEXT NOT NULL DEFAULT 'NORMAL',
    audience TEXT NOT NULL DEFAULT 'ALL',
    attachment_url TEXT NOT NULL DEFAULT '',
    action_url TEXT NOT NULL DEFAULT '',
    action_label TEXT NOT NULL DEFAULT '',
    is_pinned INTEGER NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT 'DRAFT',
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    published_at INTEGER,
    scheduled_at INTEGER,
    edited_at INTEGER,
    edit_history_json TEXT NOT NULL DEFAULT '[]',
    error_message TEXT NOT NULL DEFAULT ''
  )`,
  `CREATE INDEX IF NOT EXISTS idx_announcements_status_pub ON announcements (status, is_pinned, published_at)`,
  `CREATE INDEX IF NOT EXISTS idx_announcements_updated ON announcements (updated_at)`,
  `CREATE TABLE IF NOT EXISTS deliveries (announcement_id TEXT NOT NULL, device_id TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY (announcement_id, device_id))`,
  `CREATE TABLE IF NOT EXISTS read_receipts (announcement_id TEXT NOT NULL, device_id TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY (announcement_id, device_id))`,
  `CREATE TABLE IF NOT EXISTS admin_sessions (token_hash TEXT PRIMARY KEY, created_at INTEGER NOT NULL, expires_at INTEGER NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS login_attempts (id INTEGER PRIMARY KEY AUTOINCREMENT, ip TEXT NOT NULL, attempted_at INTEGER NOT NULL)`,
  `CREATE INDEX IF NOT EXISTS idx_login_attempts_ip_time ON login_attempts (ip, attempted_at)`,
];

let initializedDbs = new WeakSet();

export function sanitizeText(raw, maxLength = 4000) {
  if (typeof raw !== "string") return "";
  let clean = raw.replace(/\r\n/g, "\n").replace(/\r/g, "\n");
  clean = clean.replace(SCRIPT_STYLE_RE, "");
  clean = clean.replace(HTML_TAG_RE, "");
  clean = clean.replace(CONTROL_CHAR_RE, "");
  clean = clean.trim();
  return clean.length > maxLength ? clean.slice(0, maxLength).trimEnd() : clean;
}

export function sanitizeHttpsUrl(raw) {
  if (typeof raw !== "string") return "";
  const trimmed = raw.trim();
  if (!trimmed || trimmed.length > 1024) return "";
  try {
    const u = new URL(trimmed);
    if (u.protocol !== "https:" || !u.hostname || u.username || u.password) return "";
    return trimmed;
  } catch {
    return "";
  }
}

function bytesToHex(bytes) {
  let out = "";
  for (let i = 0; i < bytes.length; i += 1) {
    out += bytes[i].toString(16).padStart(2, "0");
  }
  return out;
}

function hexToBytes(hex) {
  if (typeof hex !== "string" || hex.length === 0 || hex.length % 2 !== 0) return null;
  if (!/^[0-9a-f]+$/i.test(hex)) return null;
  const out = new Uint8Array(hex.length / 2);
  for (let i = 0; i < out.length; i += 1) {
    out[i] = parseInt(hex.slice(i * 2, i * 2 + 2), 16);
  }
  return out;
}

function timingSafeEqualBytes(a, b) {
  if (!a || !b || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i += 1) {
    diff |= a[i] ^ b[i];
  }
  return diff === 0;
}

function base64ToBytes(b64) {
  const clean = b64.replace(/\s+/g, "");
  const binary = atob(clean);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function bytesToBase64(bytes) {
  let binary = "";
  const chunkSize = 0x8000;
  for (let i = 0; i < bytes.length; i += chunkSize) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunkSize));
  }
  return btoa(binary);
}

function bytesToBase64Url(bytes) {
  return bytesToBase64(bytes).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function detectImageMime(bytes) {
  if (!bytes || bytes.length < 12) return null;
  // PNG: 89 50 4E 47 0D 0A 1A 0A
  if (
    bytes[0] === 0x89 && bytes[1] === 0x50 && bytes[2] === 0x4e && bytes[3] === 0x47 &&
    bytes[4] === 0x0d && bytes[5] === 0x0a && bytes[6] === 0x1a && bytes[7] === 0x0a
  ) {
    return "image/png";
  }
  // JPEG: FF D8 FF
  if (bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) {
    return "image/jpeg";
  }
  // WebP: RIFF....WEBP
  if (
    bytes[0] === 0x52 && bytes[1] === 0x49 && bytes[2] === 0x46 && bytes[3] === 0x46 &&
    bytes[8] === 0x57 && bytes[9] === 0x45 && bytes[10] === 0x42 && bytes[11] === 0x50
  ) {
    return "image/webp";
  }
  return null;
}

export async function hashPassword(password) {
  const salt = crypto.getRandomValues(new Uint8Array(16));
  const enc = new TextEncoder();
  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    enc.encode(password),
    "PBKDF2",
    false,
    ["deriveBits"]
  );
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", hash: "SHA-256", salt, iterations: PBKDF2_ITERATIONS },
    keyMaterial,
    256
  );
  return `pbkdf2-sha256:${PBKDF2_ITERATIONS}:${bytesToHex(salt)}:${bytesToHex(new Uint8Array(bits))}`;
}

export async function verifyPassword(password, storedHash) {
  if (typeof password !== "string" || typeof storedHash !== "string") return false;
  const parts = storedHash.split(":");
  if (parts.length !== 4 || parts[0] !== "pbkdf2-sha256") return false;
  const iterations = Number(parts[1]);
  if (!Number.isInteger(iterations) || iterations < 10_000 || iterations > 1_000_000) return false;
  const salt = hexToBytes(parts[2]);
  const expected = hexToBytes(parts[3]);
  if (!salt || !expected || salt.length === 0 || expected.length === 0) return false;
  try {
    const enc = new TextEncoder();
    const keyMaterial = await crypto.subtle.importKey(
      "raw",
      enc.encode(password),
      "PBKDF2",
      false,
      ["deriveBits"]
    );
    const bits = await crypto.subtle.deriveBits(
      { name: "PBKDF2", hash: "SHA-256", salt, iterations },
      keyMaterial,
      expected.length * 8
    );
    return timingSafeEqualBytes(new Uint8Array(bits), expected);
  } catch {
    return false;
  }
}

async function sha256Hex(text) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return bytesToHex(new Uint8Array(digest));
}

function jsonResponse(status, payload, extraHeaders = {}) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...SECURITY_HEADERS,
      ...extraHeaders,
    },
  });
}

function corsHeadersFor(request, env, isPublic) {
  const origin = request.headers.get("Origin");
  if (!origin) return {};
  const allowed = new Set(
    String(env.ALLOWED_ORIGINS || "")
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean)
  );
  if (allowed.has(origin)) {
    return {
      "Access-Control-Allow-Origin": origin,
      "Access-Control-Allow-Headers": "Content-Type, Authorization",
      "Access-Control-Allow-Methods": "GET, POST, PUT, DELETE, OPTIONS",
      Vary: "Origin",
    };
  }
  if (isPublic && allowed.size === 0) {
    return {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "Content-Type",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    };
  }
  return {};
}

async function readJsonBody(request, maxBytes = 64 * 1024) {
  const contentLength = Number(request.headers.get("Content-Length") || "0");
  if (contentLength > maxBytes) {
    throw new Error("BODY_TOO_LARGE");
  }
  const text = await request.text();
  if (new TextEncoder().encode(text).length > maxBytes) {
    throw new Error("BODY_TOO_LARGE");
  }
  if (!text.trim()) return {};
  try {
    return JSON.parse(text);
  } catch {
    throw new Error("INVALID_JSON");
  }
}

async function ensureSchema(db) {
  if (initializedDbs.has(db)) return;
  for (const sql of SCHEMA_STATEMENTS) {
    await db.prepare(sql).run();
  }
  initializedDbs.add(db);
}

async function getSetting(db, key) {
  const row = await db.prepare("SELECT value FROM settings WHERE key = ?").bind(key).first();
  return row ? String(row.value) : "";
}

async function setSetting(db, key, value, now = Date.now()) {
  await db
    .prepare(
      "INSERT INTO settings (key, value, updated_at) VALUES (?, ?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at"
    )
    .bind(key, String(value), now)
    .run();
}

async function resolveAdminPasswordHash(db, env) {
  const envHash = typeof env.ADMIN_PASSWORD_HASH === "string" ? env.ADMIN_PASSWORD_HASH.trim() : "";
  if (envHash.startsWith("pbkdf2-sha256:")) {
    const stored = await getSetting(db, "admin_password_hash");
    if (stored !== envHash) {
      await setSetting(db, "admin_password_hash", envHash);
    }
    return envHash;
  }
  let stored = await getSetting(db, "admin_password_hash");
  if (!stored && typeof env.ADMIN_PASSWORD === "string" && env.ADMIN_PASSWORD.length >= 8) {
    stored = await hashPassword(env.ADMIN_PASSWORD);
    await setSetting(db, "admin_password_hash", stored);
  }
  return stored;
}

async function getPublicChannelProfile(db) {
  const displayName =
    sanitizeText((await getSetting(db, "channel_display_name")) || DEFAULT_CHANNEL_NAME, 48) ||
    DEFAULT_CHANNEL_NAME;
  const updatedAt = Number((await getSetting(db, "channel_avatar_updated_at")) || "0") || 0;
  const blobRow = await db.prepare("SELECT updated_at FROM channel_avatar_blob WHERE id = 1").first();
  if (blobRow) {
    const v = Number(blobRow.updated_at || updatedAt || 0) || 0;
    return { displayName, avatarUrl: `/api/v1/channel/avatar?v=${v}`, updatedAt: v };
  }
  const externalUrl = sanitizeHttpsUrl(await getSetting(db, "channel_avatar_url"));
  return { displayName, avatarUrl: externalUrl, updatedAt };
}

async function promoteScheduled(db, now = Date.now()) {
  await db
    .prepare(
      "UPDATE announcements SET status = 'PUBLISHED', published_at = ?, updated_at = ? WHERE status = 'SCHEDULED' AND scheduled_at IS NOT NULL AND scheduled_at <= ?"
    )
    .bind(now, now, now)
    .run();
}

async function issueSession(db, env) {
  const ttlMs = Number(env.SESSION_TTL_MS || DEFAULT_SESSION_TTL_MS);
  const raw = bytesToBase64Url(crypto.getRandomValues(new Uint8Array(32)));
  const tokenHash = await sha256Hex(raw);
  const now = Date.now();
  const expiresAt = now + ttlMs;
  await db.prepare("DELETE FROM admin_sessions WHERE expires_at <= ?").bind(now).run();
  await db
    .prepare("INSERT INTO admin_sessions (token_hash, created_at, expires_at) VALUES (?, ?, ?)")
    .bind(tokenHash, now, expiresAt)
    .run();
  return { token: raw, expiresAt };
}

async function requireAdmin(request, db) {
  const auth = request.headers.get("Authorization") || "";
  if (!auth.startsWith("Bearer ")) return null;
  const raw = auth.slice(7).trim();
  if (!raw) return null;
  const tokenHash = await sha256Hex(raw);
  const row = await db
    .prepare("SELECT expires_at FROM admin_sessions WHERE token_hash = ?")
    .bind(tokenHash)
    .first();
  if (!row) return null;
  if (Number(row.expires_at) <= Date.now()) {
    await db.prepare("DELETE FROM admin_sessions WHERE token_hash = ?").bind(tokenHash).run();
    return null;
  }
  return tokenHash;
}

function getClientIp(request) {
  return (
    request.headers.get("CF-Connecting-IP") ||
    (request.headers.get("X-Forwarded-For") || "").split(",")[0].trim() ||
    "unknown"
  );
}

async function isRateLimited(db, ip, env) {
  const maxAttempts = Number(env.MAX_LOGIN_ATTEMPTS || DEFAULT_MAX_LOGIN_ATTEMPTS);
  const windowMs = Number(env.RATE_WINDOW_MS || DEFAULT_RATE_WINDOW_MS);
  const cutoff = Date.now() - windowMs;
  await db.prepare("DELETE FROM login_attempts WHERE attempted_at < ?").bind(cutoff).run();
  const row = await db
    .prepare("SELECT COUNT(*) AS cnt FROM login_attempts WHERE ip = ? AND attempted_at >= ?")
    .bind(ip, cutoff)
    .first();
  return Number(row?.cnt || 0) >= maxAttempts;
}

async function recordFailedAttempt(db, ip) {
  await db
    .prepare("INSERT INTO login_attempts (ip, attempted_at) VALUES (?, ?)")
    .bind(ip, Date.now())
    .run();
}

async function clearFailedAttempts(db, ip) {
  await db.prepare("DELETE FROM login_attempts WHERE ip = ?").bind(ip).run();
}

function validateAnnouncementPayload(body) {
  const title = sanitizeText(body.title, 160);
  const messageBody = sanitizeText(body.body, 4000);
  if (!title || !messageBody) {
    return { error: "Title and message body are required." };
  }
  const catRaw = String(body.category || "").toUpperCase();
  const category = VALID_CATEGORIES.has(catRaw) ? catRaw : "ANNOUNCEMENT";
  const prioRaw = String(body.priority || "").toUpperCase();
  const priority = VALID_PRIORITIES.has(prioRaw) ? prioRaw : "NORMAL";
  const audRaw = String(body.audience || "").toUpperCase();
  const audience = VALID_AUDIENCES.has(audRaw) ? audRaw : "ALL";

  const rawAttachment = typeof body.attachmentUrl === "string" ? body.attachmentUrl.trim() : "";
  const attachmentUrl = rawAttachment ? sanitizeHttpsUrl(rawAttachment) : "";
  if (rawAttachment && !attachmentUrl) {
    return { error: "Attachment URL must use https://." };
  }

  const rawAction = typeof body.actionUrl === "string" ? body.actionUrl.trim() : "";
  const actionUrl = rawAction ? sanitizeHttpsUrl(rawAction) : "";
  if (rawAction && !actionUrl) {
    return { error: "Action URL must use https://." };
  }

  const actionLabel = sanitizeText(body.actionLabel || "", 48);
  const isPinned = Boolean(body.isPinned);
  const publishNow = Boolean(body.publishNow);
  const scheduledAt =
    typeof body.scheduledAt === "number" && Number.isFinite(body.scheduledAt) && body.scheduledAt > 0
      ? Math.floor(body.scheduledAt)
      : null;

  return {
    value: {
      title,
      body: messageBody,
      category,
      priority,
      audience,
      attachmentUrl,
      actionUrl,
      actionLabel,
      isPinned,
      publishNow,
      scheduledAt,
    },
  };
}

function rowToPublicAnnouncement(row, displayName) {
  return {
    id: row.id,
    title: row.title,
    body: row.body,
    category: row.category,
    priority: row.priority,
    audience: row.audience,
    attachmentUrl: row.attachment_url || "",
    actionUrl: row.action_url || "",
    actionLabel: row.action_label || "",
    publishedAt: row.published_at || row.created_at,
    updatedAt: row.updated_at || row.published_at || row.created_at,
    editedAt: row.edited_at || null,
    isPinned: Boolean(row.is_pinned),
    senderLabel: displayName || DEFAULT_CHANNEL_NAME,
  };
}

async function rowToAdminAnnouncement(db, row) {
  const delRow = await db
    .prepare("SELECT COUNT(*) AS cnt FROM deliveries WHERE announcement_id = ?")
    .bind(row.id)
    .first();
  const readRow = await db
    .prepare("SELECT COUNT(*) AS cnt FROM read_receipts WHERE announcement_id = ?")
    .bind(row.id)
    .first();
  let editHistory = [];
  try {
    editHistory = JSON.parse(row.edit_history_json || "[]");
  } catch {
    editHistory = [];
  }
  return {
    id: row.id,
    title: row.title,
    body: row.body,
    category: row.category,
    priority: row.priority,
    audience: row.audience,
    attachmentUrl: row.attachment_url || "",
    actionUrl: row.action_url || "",
    actionLabel: row.action_label || "",
    status: row.status,
    isPinned: Boolean(row.is_pinned),
    createdAt: row.created_at,
    updatedAt: row.updated_at,
    publishedAt: row.published_at || null,
    scheduledAt: row.scheduled_at || null,
    editedAt: row.edited_at || null,
    editHistory,
    errorMessage: row.error_message || "",
    deliveredCount: Number(delRow?.cnt || 0),
    readCount: Number(readRow?.cnt || 0),
  };
}

export default {
  async fetch(request, env) {
    const db = env.DB;
    const url = new URL(request.url);
    const pathname = url.pathname;
    const method = (request.method || "GET").toUpperCase();
    const isAdminRoute = pathname.startsWith("/api/v1/admin");
    const isApiRoute = pathname === "/health" || pathname.startsWith("/api/");
    const corsHeaders = corsHeadersFor(request, env, !isAdminRoute);

    if (method === "OPTIONS" && isApiRoute) {
      return new Response(null, { status: 204, headers: { ...SECURITY_HEADERS, ...corsHeaders } });
    }

    if (!isApiRoute) {
      if (env.ASSETS) {
        const assetResp = await env.ASSETS.fetch(request);
        const headers = new Headers(assetResp.headers);
        for (const [k, v] of Object.entries(SECURITY_HEADERS)) {
          headers.set(k, v);
        }
        return new Response(assetResp.body, {
          status: assetResp.status,
          statusText: assetResp.statusText,
          headers,
        });
      }
      return jsonResponse(404, { error: "Not found." }, corsHeaders);
    }

    if (!db) {
      return jsonResponse(500, { error: "D1 database binding (DB) is missing." }, corsHeaders);
    }

    try {
      await ensureSchema(db);
      await promoteScheduled(db);

      if (pathname === "/health" && method === "GET") {
        const pwdHash = await resolveAdminPasswordHash(db, env);
        return jsonResponse(200, { ok: true, authConfigured: Boolean(pwdHash), engine: "cloudflare-d1" }, corsHeaders);
      }

      // ---- Public Channel Profile & Avatar ----
      if (pathname === "/api/v1/channel/profile" && method === "GET") {
        const channelProfile = await getPublicChannelProfile(db);
        return jsonResponse(200, { channelProfile }, corsHeaders);
      }

      if (pathname === "/api/v1/channel/avatar" && method === "GET") {
        const blob = await db
          .prepare("SELECT mime, data_base64 FROM channel_avatar_blob WHERE id = 1")
          .first();
        if (!blob) {
          return jsonResponse(404, { error: "No custom avatar configured." }, corsHeaders);
        }
        const bytes = base64ToBytes(String(blob.data_base64));
        return new Response(bytes, {
          status: 200,
          headers: {
            "Content-Type": String(blob.mime),
            "Cache-Control": "public, max-age=300",
            "X-Content-Type-Options": "nosniff",
            ...corsHeaders,
          },
        });
      }

      // ---- Public Client Sync ----
      if (pathname === "/api/v1/announcements" && method === "GET") {
        const since = Number(url.searchParams.get("since") || "0") || 0;
        const deviceId = sanitizeText(url.searchParams.get("deviceId") || "", 80);
        const audienceFilter = sanitizeText(url.searchParams.get("audience") || "", 24).toUpperCase();

        const conditions = ["status = 'PUBLISHED'"];
        const params = [];
        if (since > 0) {
          conditions.push("COALESCE(updated_at, published_at, 0) >= ?");
          params.push(since);
        }
        if (audienceFilter) {
          conditions.push("(audience = 'ALL' OR audience = ?)");
          params.push(audienceFilter);
        }

        const stmt = db
          .prepare(
            `SELECT * FROM announcements WHERE ${conditions.join(" AND ")} ORDER BY is_pinned DESC, COALESCE(published_at, created_at) DESC`
          )
          .bind(...params);
        const { results } = await stmt.all();
        const rows = results || [];
        const now = Date.now();

        if (deviceId && rows.length > 0) {
          for (const row of rows) {
            await db
              .prepare("INSERT OR IGNORE INTO deliveries (announcement_id, device_id, created_at) VALUES (?, ?, ?)")
              .bind(row.id, deviceId, now)
              .run();
          }
        }

        const channelProfile = await getPublicChannelProfile(db);
        return jsonResponse(
          200,
          {
            announcements: rows.map((r) => rowToPublicAnnouncement(r, channelProfile.displayName)),
            channelProfile,
            serverTime: now,
          },
          corsHeaders
        );
      }

      const readMatch = pathname.match(/^\/api\/v1\/announcements\/([^/]+)\/read$/);
      if (readMatch && method === "POST") {
        const id = decodeURIComponent(readMatch[1]);
        const target = await db
          .prepare("SELECT id FROM announcements WHERE id = ? AND status = 'PUBLISHED'")
          .bind(id)
          .first();
        if (!target) {
          return jsonResponse(404, { error: "Announcement not found." }, corsHeaders);
        }
        const body = await readJsonBody(request);
        const deviceId = sanitizeText(body.deviceId || "", 80);
        if (deviceId) {
          await db
            .prepare("INSERT OR IGNORE INTO read_receipts (announcement_id, device_id, created_at) VALUES (?, ?, ?)")
            .bind(id, deviceId, Date.now())
            .run();
        }
        return jsonResponse(200, { ok: true }, corsHeaders);
      }

      // ---- Password-only Admin Auth ----
      if (pathname === "/api/v1/admin/status" && method === "GET") {
        const pwdHash = await resolveAdminPasswordHash(db, env);
        const authenticated = Boolean(await requireAdmin(request, db));
        return jsonResponse(200, { configured: Boolean(pwdHash), authenticated }, corsHeaders);
      }

      if (pathname === "/api/v1/admin/bootstrap" && method === "POST") {
        const existing = await resolveAdminPasswordHash(db, env);
        if (existing) {
          return jsonResponse(403, { error: "Admin password is already configured." }, corsHeaders);
        }
        const ip = getClientIp(request);
        if (await isRateLimited(db, ip, env)) {
          return jsonResponse(429, { error: "Too many attempts. Try again later." }, corsHeaders);
        }
        const body = await readJsonBody(request);
        const password = typeof body.password === "string" ? body.password : "";
        if (password.length < 8) {
          await recordFailedAttempt(db, ip);
          return jsonResponse(400, { error: "Initial password must be at least 8 characters." }, corsHeaders);
        }
        await setSetting(db, "admin_password_hash", await hashPassword(password));
        await clearFailedAttempts(db, ip);
        const session = await issueSession(db, env);
        return jsonResponse(200, session, corsHeaders);
      }

      if (pathname === "/api/v1/admin/login" && method === "POST") {
        const storedHash = await resolveAdminPasswordHash(db, env);
        if (!storedHash) {
          return jsonResponse(
            503,
            { error: "Admin password is not configured. Set ADMIN_PASSWORD_HASH secret or run bootstrap." },
            corsHeaders
          );
        }
        const ip = getClientIp(request);
        if (await isRateLimited(db, ip, env)) {
          return jsonResponse(429, { error: "Too many login attempts. Please wait before retrying." }, corsHeaders);
        }
        const body = await readJsonBody(request);
        const password = typeof body.password === "string" ? body.password : "";
        const ok = await verifyPassword(password, storedHash);
        if (!ok) {
          await recordFailedAttempt(db, ip);
          return jsonResponse(401, { error: "Invalid password." }, corsHeaders);
        }
        await clearFailedAttempts(db, ip);
        const session = await issueSession(db, env);
        return jsonResponse(200, session, corsHeaders);
      }

      if (pathname === "/api/v1/admin/logout" && method === "POST") {
        const tokenHash = await requireAdmin(request, db);
        if (tokenHash) {
          await db.prepare("DELETE FROM admin_sessions WHERE token_hash = ?").bind(tokenHash).run();
        }
        return jsonResponse(200, { ok: true }, corsHeaders);
      }

      // ---- Protected Admin Endpoints ----
      if (isAdminRoute) {
        const sessionHash = await requireAdmin(request, db);
        if (!sessionHash) {
          return jsonResponse(401, { error: "Admin authentication required." }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/change-password" && method === "POST") {
          const envHash = typeof env.ADMIN_PASSWORD_HASH === "string" ? env.ADMIN_PASSWORD_HASH.trim() : "";
          if (envHash.startsWith("pbkdf2-sha256:")) {
            return jsonResponse(
              409,
              {
                error:
                  "Password is managed by the ADMIN_PASSWORD_HASH secret. Update it with: npx wrangler secret put ADMIN_PASSWORD_HASH",
              },
              corsHeaders
            );
          }
          const body = await readJsonBody(request);
          const currentPassword = typeof body.currentPassword === "string" ? body.currentPassword : "";
          const newPassword = typeof body.newPassword === "string" ? body.newPassword : "";
          const storedHash = await resolveAdminPasswordHash(db, env);
          if (!(await verifyPassword(currentPassword, storedHash))) {
            return jsonResponse(403, { error: "Current password is incorrect." }, corsHeaders);
          }
          if (newPassword.length < 8) {
            return jsonResponse(400, { error: "New password must be at least 8 characters." }, corsHeaders);
          }
          await setSetting(db, "admin_password_hash", await hashPassword(newPassword));
          await db.prepare("DELETE FROM admin_sessions").run();
          const fresh = await issueSession(db, env);
          return jsonResponse(200, { ok: true, ...fresh }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/profile" && method === "GET") {
          return jsonResponse(200, { channelProfile: await getPublicChannelProfile(db) }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/profile" && method === "PUT") {
          const body = await readJsonBody(request);
          const now = Date.now();
          if (typeof body.displayName === "string") {
            const cleanName = sanitizeText(body.displayName, 48) || DEFAULT_CHANNEL_NAME;
            await setSetting(db, "channel_display_name", cleanName, now);
          }
          if (body.clearAvatar) {
            await db.prepare("DELETE FROM channel_avatar_blob WHERE id = 1").run();
            await setSetting(db, "channel_avatar_url", "", now);
            await setSetting(db, "channel_avatar_updated_at", now, now);
          } else if (typeof body.avatarUrl === "string") {
            const trimmed = body.avatarUrl.trim();
            if (trimmed && !trimmed.startsWith("/api/v1/channel/avatar")) {
              const safeUrl = sanitizeHttpsUrl(trimmed);
              if (!safeUrl) {
                return jsonResponse(400, { error: "Profile image URL must use https://." }, corsHeaders);
              }
              await db.prepare("DELETE FROM channel_avatar_blob WHERE id = 1").run();
              await setSetting(db, "channel_avatar_url", safeUrl, now);
              await setSetting(db, "channel_avatar_updated_at", now, now);
            }
          }
          return jsonResponse(200, { channelProfile: await getPublicChannelProfile(db) }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/profile/avatar" && method === "POST") {
          const body = await readJsonBody(request, 800 * 1024);
          const raw = typeof body.imageBase64 === "string" ? body.imageBase64.trim() : "";
          if (!raw) {
            return jsonResponse(400, { error: "Image data is required." }, corsHeaders);
          }
          const commaIdx = raw.indexOf(",");
          const base64Part = raw.startsWith("data:") && commaIdx > 0 ? raw.slice(commaIdx + 1) : raw;
          let bytes;
          try {
            bytes = base64ToBytes(base64Part);
          } catch {
            return jsonResponse(400, { error: "Invalid base64 image data." }, corsHeaders);
          }
          if (bytes.length === 0 || bytes.length > MAX_AVATAR_BYTES) {
            return jsonResponse(400, { error: "Image must be between 1 byte and 512 KB." }, corsHeaders);
          }
          const mime = detectImageMime(bytes);
          if (!mime) {
            return jsonResponse(400, { error: "Only PNG, JPEG, or WebP images are allowed." }, corsHeaders);
          }
          const now = Date.now();
          await db
            .prepare(
              "INSERT INTO channel_avatar_blob (id, mime, data_base64, updated_at) VALUES (1, ?, ?, ?) ON CONFLICT(id) DO UPDATE SET mime = excluded.mime, data_base64 = excluded.data_base64, updated_at = excluded.updated_at"
            )
            .bind(mime, bytesToBase64(bytes), now)
            .run();
          await setSetting(db, "channel_avatar_url", "", now);
          await setSetting(db, "channel_avatar_updated_at", now, now);
          return jsonResponse(200, { channelProfile: await getPublicChannelProfile(db) }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/profile/avatar" && method === "DELETE") {
          const now = Date.now();
          await db.prepare("DELETE FROM channel_avatar_blob WHERE id = 1").run();
          await setSetting(db, "channel_avatar_url", "", now);
          await setSetting(db, "channel_avatar_updated_at", now, now);
          return jsonResponse(200, { channelProfile: await getPublicChannelProfile(db) }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/stats" && method === "GET") {
          const { results } = await db
            .prepare("SELECT status, COUNT(*) AS cnt FROM announcements GROUP BY status")
            .all();
          const counts = {
            total: 0,
            draft: 0,
            scheduled: 0,
            published: 0,
            failed: 0,
            archived: 0,
            totalDeliveries: 0,
            totalReads: 0,
          };
          for (const r of results || []) {
            const c = Number(r.cnt || 0);
            counts.total += c;
            const key = String(r.status || "").toLowerCase();
            if (key in counts) counts[key] += c;
          }
          const delCnt = await db.prepare("SELECT COUNT(*) AS cnt FROM deliveries").first();
          const readCnt = await db.prepare("SELECT COUNT(*) AS cnt FROM read_receipts").first();
          counts.totalDeliveries = Number(delCnt?.cnt || 0);
          counts.totalReads = Number(readCnt?.cnt || 0);
          return jsonResponse(200, counts, corsHeaders);
        }

        if (pathname === "/api/v1/admin/announcements" && method === "GET") {
          const filter = sanitizeText(url.searchParams.get("status") || "", 24).toUpperCase();
          const stmt =
            filter && VALID_STATUSES.has(filter)
              ? db
                  .prepare("SELECT * FROM announcements WHERE status = ? ORDER BY COALESCE(updated_at, created_at) DESC")
                  .bind(filter)
              : db.prepare("SELECT * FROM announcements ORDER BY COALESCE(updated_at, created_at) DESC");
          const { results } = await stmt.all();
          const decorated = [];
          for (const row of results || []) {
            decorated.push(await rowToAdminAnnouncement(db, row));
          }
          return jsonResponse(200, { announcements: decorated }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/announcements" && method === "POST") {
          const body = await readJsonBody(request);
          const validated = validateAnnouncementPayload(body);
          if (validated.error) return jsonResponse(400, { error: validated.error }, corsHeaders);
          const v = validated.value;
          const now = Date.now();
          let status = "DRAFT";
          let publishedAt = null;
          let scheduledAt = null;
          if (v.publishNow) {
            status = "PUBLISHED";
            publishedAt = now;
          } else if (v.scheduledAt && v.scheduledAt > now) {
            status = "SCHEDULED";
            scheduledAt = v.scheduledAt;
          }
          const id = `pd_off_${crypto.randomUUID()}`;
          await db
            .prepare(
              `INSERT INTO announcements (
                id, title, body, category, priority, audience, attachment_url, action_url, action_label,
                is_pinned, status, created_at, updated_at, published_at, scheduled_at, edited_at, edit_history_json, error_message
              ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, '[]', '')`
            )
            .bind(
              id, v.title, v.body, v.category, v.priority, v.audience, v.attachmentUrl,
              v.actionUrl, v.actionLabel, v.isPinned ? 1 : 0, status, now, now, publishedAt, scheduledAt
            )
            .run();
          const created = await db.prepare("SELECT * FROM announcements WHERE id = ?").bind(id).first();
          return jsonResponse(201, { announcement: await rowToAdminAnnouncement(db, created) }, corsHeaders);
        }

        const actionMatch = pathname.match(/^\/api\/v1\/admin\/announcements\/([^/]+)\/(publish|archive)$/);
        if (actionMatch && method === "POST") {
          const id = decodeURIComponent(actionMatch[1]);
          const action = actionMatch[2];
          const item = await db.prepare("SELECT * FROM announcements WHERE id = ?").bind(id).first();
          if (!item) return jsonResponse(404, { error: "Announcement not found." }, corsHeaders);
          const now = Date.now();
          let history = [];
          try { history = JSON.parse(item.edit_history_json || "[]"); } catch { history = []; }
          history.push({ at: now, action, previousStatus: item.status });
          const nextStatus = action === "publish" ? "PUBLISHED" : "ARCHIVED";
          const nextPub = action === "publish" ? item.published_at || now : item.published_at;
          const nextSched = action === "publish" ? null : item.scheduled_at;
          await db
            .prepare(
              "UPDATE announcements SET status = ?, published_at = ?, scheduled_at = ?, updated_at = ?, edit_history_json = ? WHERE id = ?"
            )
            .bind(nextStatus, nextPub, nextSched, now, JSON.stringify(history), id)
            .run();
          const updated = await db.prepare("SELECT * FROM announcements WHERE id = ?").bind(id).first();
          return jsonResponse(200, { announcement: await rowToAdminAnnouncement(db, updated) }, corsHeaders);
        }

        const itemMatch = pathname.match(/^\/api\/v1\/admin\/announcements\/([^/]+)$/);
        if (itemMatch && method === "PUT") {
          const id = decodeURIComponent(itemMatch[1]);
          const item = await db.prepare("SELECT * FROM announcements WHERE id = ?").bind(id).first();
          if (!item) return jsonResponse(404, { error: "Announcement not found." }, corsHeaders);
          const body = await readJsonBody(request);
          const validated = validateAnnouncementPayload(body);
          if (validated.error) return jsonResponse(400, { error: validated.error }, corsHeaders);
          const v = validated.value;
          const now = Date.now();
          let history = [];
          try { history = JSON.parse(item.edit_history_json || "[]"); } catch { history = []; }
          history.push({
            at: now,
            action: "edit",
            previousTitle: item.title,
            previousBody: item.body,
            previousStatus: item.status,
          });
          let nextStatus = item.status;
          let nextPub = item.published_at;
          let nextSched = item.scheduled_at;
          if (v.publishNow) {
            nextStatus = "PUBLISHED";
            nextPub = item.published_at || now;
            nextSched = null;
          } else if (v.scheduledAt && v.scheduledAt > now) {
            nextStatus = "SCHEDULED";
            nextSched = v.scheduledAt;
          }
          await db
            .prepare(
              `UPDATE announcements SET
                title = ?, body = ?, category = ?, priority = ?, audience = ?,
                attachment_url = ?, action_url = ?, action_label = ?, is_pinned = ?,
                status = ?, published_at = ?, scheduled_at = ?, edited_at = ?, updated_at = ?, edit_history_json = ?
              WHERE id = ?`
            )
            .bind(
              v.title, v.body, v.category, v.priority, v.audience,
              v.attachmentUrl, v.actionUrl, v.actionLabel, v.isPinned ? 1 : 0,
              nextStatus, nextPub, nextSched, now, now, JSON.stringify(history), id
            )
            .run();
          const updated = await db.prepare("SELECT * FROM announcements WHERE id = ?").bind(id).first();
          return jsonResponse(200, { announcement: await rowToAdminAnnouncement(db, updated) }, corsHeaders);
        }

        return jsonResponse(404, { error: "Admin endpoint not found." }, corsHeaders);
      }

      return jsonResponse(404, { error: "Not found." }, corsHeaders);
    } catch (err) {
      if (err && err.message === "BODY_TOO_LARGE") {
        return jsonResponse(413, { error: "Request body too large." }, corsHeaders);
      }
      if (err && err.message === "INVALID_JSON") {
        return jsonResponse(400, { error: "Invalid JSON payload." }, corsHeaders);
      }
      return jsonResponse(500, { error: "Internal server error." }, corsHeaders);
    }
  },
};
