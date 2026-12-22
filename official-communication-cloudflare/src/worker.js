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
const VALID_REACTIONS = new Set(["love", "like", "funny", "wow", "sad", "dislike"]);
const REACTION_ORDER = ["love", "like", "funny", "wow", "sad", "dislike"];
const POSITIVE_REACTIONS = new Set(["love", "like", "funny"]);
const NEUTRAL_REACTIONS = new Set(["wow"]);
const NEGATIVE_REACTIONS = new Set(["sad", "dislike"]);
const VALID_REACTION_TARGETS = new Set(["announcement", "feedback"]);
const CLIENT_ID_RE = /^[a-zA-Z0-9_-]{8,80}$/;

const SCRIPT_STYLE_RE = /<(script|style|iframe|object|embed)[^>]*>[\s\S]*?<\/\1>/gi;
const HTML_TAG_RE = /<[^>]*>/g;
const CONTROL_CHAR_RE = /[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g;

const PBKDF2_ITERATIONS = 100_000;
const MAX_AVATAR_BYTES = 512 * 1024;
const MAX_COMMENT_LENGTH = 1000;
const MAX_AUTHOR_LENGTH = 40;
const DEFAULT_CHANNEL_NAME = "PD MESSAGES OFFICIAL";
const DEFAULT_SESSION_TTL_MS = 4 * 60 * 60 * 1000;
const DEFAULT_MAX_LOGIN_ATTEMPTS = 5;
const DEFAULT_RATE_WINDOW_MS = 15 * 60 * 1000;
const DEFAULT_MAX_FEEDBACK_PER_WINDOW = 10;
const DEFAULT_FEEDBACK_WINDOW_MS = 10 * 60 * 1000;
const DEFAULT_MAX_REACTIONS_PER_WINDOW = 40;
const DEFAULT_REACTION_WINDOW_MS = 5 * 60 * 1000;
const DUPLICATE_COMMENT_WINDOW_MS = 60 * 1000;
const DUPLICATE_REACTION_ONLY_WINDOW_MS = 15 * 1000;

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
  `CREATE TABLE IF NOT EXISTS feedback_items (
    id TEXT PRIMARY KEY,
    announcement_id TEXT,
    client_id TEXT NOT NULL,
    author_label TEXT NOT NULL DEFAULT 'PD User',
    reaction_type TEXT,
    comment TEXT NOT NULL DEFAULT '',
    is_reviewed INTEGER NOT NULL DEFAULT 0,
    reviewed_at INTEGER,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
  )`,
  `CREATE INDEX IF NOT EXISTS idx_feedback_created ON feedback_items (created_at DESC)`,
  `CREATE INDEX IF NOT EXISTS idx_feedback_reaction ON feedback_items (reaction_type)`,
  `CREATE INDEX IF NOT EXISTS idx_feedback_reviewed ON feedback_items (is_reviewed)`,
  `CREATE TABLE IF NOT EXISTS reactions (
    target_type TEXT NOT NULL,
    target_id TEXT NOT NULL,
    client_id TEXT NOT NULL,
    reaction_type TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    PRIMARY KEY (target_type, target_id, client_id)
  )`,
  `CREATE INDEX IF NOT EXISTS idx_reactions_target ON reactions (target_type, target_id)`,
  `CREATE TABLE IF NOT EXISTS feedback_rate_limits (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ip TEXT NOT NULL,
    action TEXT NOT NULL,
    created_at INTEGER NOT NULL
  )`,
  `CREATE INDEX IF NOT EXISTS idx_feedback_rate_ip_time ON feedback_rate_limits (ip, action, created_at)`,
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
      "Access-Control-Allow-Methods": "GET, POST, PUT, DELETE, OPTIONS",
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

export function validateClientId(raw) {
  if (typeof raw !== "string") return "";
  const trimmed = raw.trim();
  return CLIENT_ID_RE.test(trimmed) ? trimmed : "";
}

export function validateReaction(raw) {
  if (raw === null || raw === undefined) return "";
  if (typeof raw !== "string") return null;
  const norm = raw.trim().toLowerCase();
  if (!norm || norm === "none") return "";
  return VALID_REACTIONS.has(norm) ? norm : null;
}

function createEmptyReactionCounts() {
  return { love: 0, like: 0, funny: 0, wow: 0, sad: 0, dislike: 0 };
}

function computeSentimentFromCounts(counts) {
  let positive = 0;
  let neutral = 0;
  let negative = 0;
  for (const key of REACTION_ORDER) {
    const val = Number(counts[key] || 0);
    if (POSITIVE_REACTIONS.has(key)) positive += val;
    else if (NEUTRAL_REACTIONS.has(key)) neutral += val;
    else if (NEGATIVE_REACTIONS.has(key)) negative += val;
  }
  return { positive, neutral, negative };
}

function createEmptyReactionSummary() {
  return { counts: createEmptyReactionCounts(), total: 0, myReaction: null };
}

async function getReactionSummaries(db, targetType, viewerClientId = "") {
  const { results } = await db
    .prepare("SELECT target_id, client_id, reaction_type FROM reactions WHERE target_type = ?")
    .bind(targetType)
    .all();
  const map = new Map();
  for (const row of results || []) {
    const targetId = String(row.target_id);
    const type = String(row.reaction_type || "").toLowerCase();
    if (!VALID_REACTIONS.has(type)) continue;
    let entry = map.get(targetId);
    if (!entry) {
      entry = createEmptyReactionSummary();
      map.set(targetId, entry);
    }
    entry.counts[type] += 1;
    entry.total += 1;
    if (viewerClientId && String(row.client_id) === viewerClientId) {
      entry.myReaction = type;
    }
  }
  return map;
}

async function getReactionSummaryForTarget(db, targetType, targetId, viewerClientId = "") {
  const { results } = await db
    .prepare("SELECT client_id, reaction_type FROM reactions WHERE target_type = ? AND target_id = ?")
    .bind(targetType, targetId)
    .all();
  const summary = createEmptyReactionSummary();
  for (const row of results || []) {
    const type = String(row.reaction_type || "").toLowerCase();
    if (!VALID_REACTIONS.has(type)) continue;
    summary.counts[type] += 1;
    summary.total += 1;
    if (viewerClientId && String(row.client_id) === viewerClientId) {
      summary.myReaction = type;
    }
  }
  return summary;
}

async function isFeedbackRateLimited(db, ip, action, env) {
  const maxAllowed =
    action === "reaction"
      ? Number(env.MAX_REACTIONS_PER_WINDOW || DEFAULT_MAX_REACTIONS_PER_WINDOW)
      : Number(env.MAX_FEEDBACK_PER_WINDOW || DEFAULT_MAX_FEEDBACK_PER_WINDOW);
  const windowMs =
    action === "reaction"
      ? Number(env.REACTION_RATE_WINDOW_MS || DEFAULT_REACTION_WINDOW_MS)
      : Number(env.FEEDBACK_RATE_WINDOW_MS || DEFAULT_FEEDBACK_WINDOW_MS);
  const cutoff = Date.now() - windowMs;
  await db
    .prepare("DELETE FROM feedback_rate_limits WHERE action = ? AND created_at < ?")
    .bind(action, cutoff)
    .run();
  const row = await db
    .prepare("SELECT COUNT(*) AS cnt FROM feedback_rate_limits WHERE ip = ? AND action = ? AND created_at >= ?")
    .bind(ip, action, cutoff)
    .first();
  return Number(row?.cnt || 0) >= maxAllowed;
}

async function recordFeedbackRateEvent(db, ip, action, now = Date.now()) {
  await db
    .prepare("INSERT INTO feedback_rate_limits (ip, action, created_at) VALUES (?, ?, ?)")
    .bind(ip, action, now)
    .run();
}

async function buildAggregateFeedbackSummary(db) {
  const { results: fbRows } = await db
    .prepare("SELECT id, reaction_type, comment, is_reviewed FROM feedback_items")
    .all();
  const { results: rxRows } = await db
    .prepare("SELECT target_type, target_id, reaction_type FROM reactions")
    .all();

  const reactionCounts = createEmptyReactionCounts();
  const feedbackReactionCounts = createEmptyReactionCounts();
  const announcementReactionCounts = createEmptyReactionCounts();
  let totalReactions = 0;

  for (const r of rxRows || []) {
    const type = String(r.reaction_type || "").toLowerCase();
    if (!VALID_REACTIONS.has(type)) continue;
    reactionCounts[type] += 1;
    totalReactions += 1;
    if (r.target_type === "announcement") announcementReactionCounts[type] += 1;
    else if (r.target_type === "feedback") feedbackReactionCounts[type] += 1;
  }

  let totalSubmissions = 0;
  let totalComments = 0;
  let totalReactionOnly = 0;
  let reviewedCount = 0;
  let pendingCount = 0;

  for (const row of fbRows || []) {
    totalSubmissions += 1;
    const hasComment = Boolean(String(row.comment || "").trim());
    if (hasComment) totalComments += 1;
    else totalReactionOnly += 1;
    if (Number(row.is_reviewed) === 1) reviewedCount += 1;
    else pendingCount += 1;
  }

  return {
    totalSubmissions,
    totalComments,
    totalReactionOnly,
    totalReactions,
    reviewedCount,
    pendingCount,
    reactionCounts,
    feedbackReactionCounts,
    announcementReactionCounts,
    sentiment: computeSentimentFromCounts(reactionCounts),
  };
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
        const viewerClientId = validateClientId(url.searchParams.get("clientId") || "");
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
        const reactionMap = await getReactionSummaries(db, "announcement", viewerClientId);
        return jsonResponse(
          200,
          {
            announcements: rows.map((r) => ({
              ...rowToPublicAnnouncement(r, channelProfile.displayName),
              reactions: reactionMap.get(String(r.id)) || createEmptyReactionSummary(),
            })),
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

      // ---- Public Feedback & Emoji Reactions ----
      if (pathname === "/api/v1/feedback" && method === "GET") {
        const viewerClientId = validateClientId(url.searchParams.get("clientId") || "");
        const sort = url.searchParams.get("sort") === "oldest" ? "ASC" : "DESC";
        const limitRaw = Number(url.searchParams.get("limit") || "60");
        const limit = Number.isInteger(limitRaw) && limitRaw > 0 ? Math.min(limitRaw, 200) : 60;
        const offsetRaw = Number(url.searchParams.get("offset") || "0");
        const offset = Number.isInteger(offsetRaw) && offsetRaw >= 0 ? offsetRaw : 0;

        const { results } = await db
          .prepare(
            `SELECT id, announcement_id, author_label, reaction_type, comment, created_at, updated_at FROM feedback_items ORDER BY created_at ${sort}`
          )
          .all();
        const allRows = results || [];
        const reactionMap = await getReactionSummaries(db, "feedback", viewerClientId);

        const commentRows = allRows.filter((r) => String(r.comment || "").trim().length > 0);
        const paged = commentRows.slice(offset, offset + limit).map((r) => ({
          id: r.id,
          announcementId: r.announcement_id || null,
          authorLabel: r.author_label || "PD User",
          reaction: r.reaction_type || null,
          comment: r.comment || "",
          createdAt: Number(r.created_at),
          updatedAt: Number(r.updated_at || r.created_at),
          reactions: reactionMap.get(String(r.id)) || createEmptyReactionSummary(),
        }));

        const reactionOnlyMap = createEmptyReactionCounts();
        for (const r of allRows) {
          if (String(r.comment || "").trim().length > 0) continue;
          const rt = String(r.reaction_type || "").toLowerCase();
          if (VALID_REACTIONS.has(rt)) reactionOnlyMap[rt] += 1;
        }

        const summary = await buildAggregateFeedbackSummary(db);
        return jsonResponse(
          200,
          {
            items: paged,
            reactionOnlyCounts: reactionOnlyMap,
            totalCommentItems: commentRows.length,
            summary: {
              totalSubmissions: summary.totalSubmissions,
              totalComments: summary.totalComments,
              totalReactionOnly: summary.totalReactionOnly,
              totalReactions: summary.totalReactions,
              reactionCounts: summary.reactionCounts,
              feedbackReactionCounts: summary.feedbackReactionCounts,
              announcementReactionCounts: summary.announcementReactionCounts,
              sentiment: summary.sentiment,
            },
          },
          corsHeaders
        );
      }

      if (pathname === "/api/v1/feedback" && method === "POST") {
        const ip = getClientIp(request);
        if (await isFeedbackRateLimited(db, ip, "feedback", env)) {
          return jsonResponse(429, { error: "Too many feedback submissions. Please wait a few minutes." }, corsHeaders);
        }

        const body = await readJsonBody(request, 16 * 1024);
        const clientId = validateClientId(body.clientId || "");
        if (!clientId) {
          return jsonResponse(400, { error: "A valid client session ID is required." }, corsHeaders);
        }

        const rawComment = typeof body.comment === "string" ? body.comment : "";
        const sanitizedRawLen = rawComment.trim().length;
        if (sanitizedRawLen > MAX_COMMENT_LENGTH) {
          return jsonResponse(400, { error: `Comment must be ${MAX_COMMENT_LENGTH} characters or fewer.` }, corsHeaders);
        }
        const comment = sanitizeText(rawComment, MAX_COMMENT_LENGTH);
        const reaction = validateReaction(body.reaction);
        if (reaction === null) {
          return jsonResponse(400, { error: "Invalid reaction type." }, corsHeaders);
        }
        if (!comment && !reaction) {
          return jsonResponse(400, { error: "Please choose a reaction or write a feedback comment." }, corsHeaders);
        }

        const authorLabel = sanitizeText(body.authorLabel || "", MAX_AUTHOR_LENGTH) || "PD User";
        let announcementId = null;
        if (typeof body.announcementId === "string" && body.announcementId.trim()) {
          const candId = sanitizeText(body.announcementId, 120);
          const ann = await db
            .prepare("SELECT id FROM announcements WHERE id = ? AND status = 'PUBLISHED'")
            .bind(candId)
            .first();
          if (!ann) {
            return jsonResponse(404, { error: "Referenced announcement was not found." }, corsHeaders);
          }
          announcementId = String(ann.id);
        }

        const now = Date.now();
        if (comment) {
          const dup = await db
            .prepare("SELECT id FROM feedback_items WHERE client_id = ? AND comment = ? AND created_at >= ?")
            .bind(clientId, comment, now - DUPLICATE_COMMENT_WINDOW_MS)
            .first();
          if (dup) {
            return jsonResponse(409, { error: "You already submitted this feedback moments ago." }, corsHeaders);
          }
        } else {
          const dupRx = await db
            .prepare("SELECT id FROM feedback_items WHERE client_id = ? AND comment = '' AND reaction_type = ? AND created_at >= ?")
            .bind(clientId, reaction, now - DUPLICATE_REACTION_ONLY_WINDOW_MS)
            .first();
          if (dupRx) {
            return jsonResponse(409, { error: "You just sent this reaction moments ago." }, corsHeaders);
          }
        }

        const id = `fb_${crypto.randomUUID()}`;
        await db
          .prepare(
            `INSERT INTO feedback_items (
              id, announcement_id, client_id, author_label, reaction_type, comment, is_reviewed, reviewed_at, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, 0, NULL, ?, ?)`
          )
          .bind(id, announcementId, clientId, authorLabel, reaction || null, comment, now, now)
          .run();

        if (reaction) {
          await db
            .prepare(
              `INSERT INTO reactions (target_type, target_id, client_id, reaction_type, created_at, updated_at)
               VALUES ('feedback', ?, ?, ?, ?, ?)
               ON CONFLICT(target_type, target_id, client_id) DO UPDATE SET reaction_type = excluded.reaction_type, updated_at = excluded.updated_at`
            )
            .bind(id, clientId, reaction, now, now)
            .run();
        }

        await recordFeedbackRateEvent(db, ip, "feedback", now);
        const itemReactions = await getReactionSummaryForTarget(db, "feedback", id, clientId);
        const summary = await buildAggregateFeedbackSummary(db);

        return jsonResponse(
          201,
          {
            item: {
              id,
              announcementId,
              authorLabel,
              reaction: reaction || null,
              comment,
              createdAt: now,
              updatedAt: now,
              reactions: itemReactions,
            },
            summary: {
              totalSubmissions: summary.totalSubmissions,
              totalComments: summary.totalComments,
              totalReactionOnly: summary.totalReactionOnly,
              totalReactions: summary.totalReactions,
              reactionCounts: summary.reactionCounts,
              feedbackReactionCounts: summary.feedbackReactionCounts,
              announcementReactionCounts: summary.announcementReactionCounts,
              sentiment: summary.sentiment,
            },
          },
          corsHeaders
        );
      }

      if (pathname === "/api/v1/reactions" && (method === "POST" || method === "PUT" || method === "DELETE")) {
        const ip = getClientIp(request);
        if (await isFeedbackRateLimited(db, ip, "reaction", env)) {
          return jsonResponse(429, { error: "Too many reaction updates. Please slow down." }, corsHeaders);
        }

        let targetType = "";
        let targetId = "";
        let clientId = "";
        let reaction = "";

        if (method === "DELETE") {
          const qsTargetType = url.searchParams.get("targetType") || "";
          const qsTargetId = url.searchParams.get("targetId") || "";
          const qsClientId = url.searchParams.get("clientId") || "";
          const body = qsTargetId ? {} : await readJsonBody(request, 8 * 1024);
          targetType = String(qsTargetType || body.targetType || "").trim().toLowerCase();
          targetId = sanitizeText(String(qsTargetId || body.targetId || ""), 120);
          clientId = validateClientId(qsClientId || body.clientId || "");
          reaction = "";
        } else {
          const body = await readJsonBody(request, 8 * 1024);
          targetType = String(body.targetType || "").trim().toLowerCase();
          targetId = sanitizeText(String(body.targetId || ""), 120);
          clientId = validateClientId(body.clientId || "");
          const parsedReaction = validateReaction(body.reaction);
          if (parsedReaction === null) {
            return jsonResponse(400, { error: "Invalid reaction type." }, corsHeaders);
          }
          reaction = parsedReaction;
        }

        if (!VALID_REACTION_TARGETS.has(targetType) || !targetId) {
          return jsonResponse(400, { error: "Valid targetType and targetId are required." }, corsHeaders);
        }
        if (!clientId) {
          return jsonResponse(400, { error: "A valid client session ID is required." }, corsHeaders);
        }

        if (targetType === "announcement") {
          const target = await db
            .prepare("SELECT id FROM announcements WHERE id = ? AND status = 'PUBLISHED'")
            .bind(targetId)
            .first();
          if (!target) {
            return jsonResponse(404, { error: "Announcement not found." }, corsHeaders);
          }
        } else {
          const target = await db
            .prepare("SELECT id, client_id FROM feedback_items WHERE id = ?")
            .bind(targetId)
            .first();
          if (!target) {
            return jsonResponse(404, { error: "Feedback item not found." }, corsHeaders);
          }
        }

        const now = Date.now();
        if (!reaction) {
          await db
            .prepare("DELETE FROM reactions WHERE target_type = ? AND target_id = ? AND client_id = ?")
            .bind(targetType, targetId, clientId)
            .run();
          if (targetType === "feedback") {
            await db
              .prepare("UPDATE feedback_items SET reaction_type = NULL, updated_at = ? WHERE id = ? AND client_id = ?")
              .bind(now, targetId, clientId)
              .run();
          }
        } else {
          await db
            .prepare(
              `INSERT INTO reactions (target_type, target_id, client_id, reaction_type, created_at, updated_at)
               VALUES (?, ?, ?, ?, ?, ?)
               ON CONFLICT(target_type, target_id, client_id) DO UPDATE SET reaction_type = excluded.reaction_type, updated_at = excluded.updated_at`
            )
            .bind(targetType, targetId, clientId, reaction, now, now)
            .run();
          if (targetType === "feedback") {
            await db
              .prepare("UPDATE feedback_items SET reaction_type = ?, updated_at = ? WHERE id = ? AND client_id = ?")
              .bind(reaction, now, targetId, clientId)
              .run();
          }
        }

        await recordFeedbackRateEvent(db, ip, "reaction", now);
        const reactions = await getReactionSummaryForTarget(db, targetType, targetId, clientId);
        return jsonResponse(200, { ok: true, targetType, targetId, reactions }, corsHeaders);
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

        // ---- Admin Feedback Management ----
        if (pathname === "/api/v1/admin/feedback" && method === "GET") {
          const reactionFilter = sanitizeText(url.searchParams.get("reaction") || "all", 24).toLowerCase();
          const statusFilter = sanitizeText(url.searchParams.get("status") || "all", 24).toLowerCase();
          const searchQuery = sanitizeText(url.searchParams.get("q") || "", 120).toLowerCase();
          const sortDir = url.searchParams.get("sort") === "oldest" ? "ASC" : "DESC";

          const { results } = await db
            .prepare(
              `SELECT id, announcement_id, author_label, reaction_type, comment, is_reviewed, reviewed_at, created_at, updated_at
               FROM feedback_items ORDER BY created_at ${sortDir}`
            )
            .all();
          const reactionMap = await getReactionSummaries(db, "feedback");

          const filtered = (results || []).filter((row) => {
            const hasComment = Boolean(String(row.comment || "").trim());
            const rt = String(row.reaction_type || "").toLowerCase();
            if (reactionFilter && reactionFilter !== "all") {
              if (reactionFilter === "comment_only") {
                if (rt || !hasComment) return false;
              } else if (VALID_REACTIONS.has(reactionFilter)) {
                const itemCounts = reactionMap.get(String(row.id))?.counts;
                if (rt !== reactionFilter && !(itemCounts && itemCounts[reactionFilter] > 0)) {
                  return false;
                }
              }
            }
            if (statusFilter === "reviewed" && Number(row.is_reviewed) !== 1) return false;
            if (statusFilter === "pending" && Number(row.is_reviewed) === 1) return false;
            if (searchQuery) {
              const haystack = `${row.comment || ""} ${row.author_label || ""}`.toLowerCase();
              if (!haystack.includes(searchQuery)) return false;
            }
            return true;
          });

          const items = filtered.map((r) => ({
            id: r.id,
            announcementId: r.announcement_id || null,
            authorLabel: r.author_label || "PD User",
            reaction: r.reaction_type || null,
            comment: r.comment || "",
            isReviewed: Number(r.is_reviewed) === 1,
            reviewedAt: r.reviewed_at ? Number(r.reviewed_at) : null,
            createdAt: Number(r.created_at),
            updatedAt: Number(r.updated_at || r.created_at),
            reactions: reactionMap.get(String(r.id)) || createEmptyReactionSummary(),
          }));

          const stats = await buildAggregateFeedbackSummary(db);
          return jsonResponse(200, { items, stats }, corsHeaders);
        }

        const fbReviewMatch = pathname.match(/^\/api\/v1\/admin\/feedback\/([^/]+)\/review$/);
        if (fbReviewMatch && method === "POST") {
          const id = decodeURIComponent(fbReviewMatch[1]);
          const existing = await db.prepare("SELECT id, is_reviewed FROM feedback_items WHERE id = ?").bind(id).first();
          if (!existing) {
            return jsonResponse(404, { error: "Feedback item not found." }, corsHeaders);
          }
          const body = await readJsonBody(request, 4 * 1024);
          const reviewed = typeof body.reviewed === "boolean" ? body.reviewed : Number(existing.is_reviewed) !== 1;
          const now = Date.now();
          await db
            .prepare("UPDATE feedback_items SET is_reviewed = ?, reviewed_at = ?, updated_at = ? WHERE id = ?")
            .bind(reviewed ? 1 : 0, reviewed ? now : null, now, id)
            .run();
          return jsonResponse(
            200,
            { ok: true, id, isReviewed: reviewed, reviewedAt: reviewed ? now : null },
            corsHeaders
          );
        }

        const fbItemMatch = pathname.match(/^\/api\/v1\/admin\/feedback\/([^/]+)$/);
        if (fbItemMatch && method === "DELETE") {
          const id = decodeURIComponent(fbItemMatch[1]);
          const existing = await db.prepare("SELECT id FROM feedback_items WHERE id = ?").bind(id).first();
          if (!existing) {
            return jsonResponse(404, { error: "Feedback item not found." }, corsHeaders);
          }
          await db.prepare("DELETE FROM reactions WHERE target_type = 'feedback' AND target_id = ?").bind(id).run();
          await db.prepare("DELETE FROM feedback_items WHERE id = ?").bind(id).run();
          return jsonResponse(200, { ok: true, deletedId: id }, corsHeaders);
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
