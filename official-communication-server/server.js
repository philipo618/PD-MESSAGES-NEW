import http from "node:http";
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PUBLIC_DIR = path.join(__dirname, "public");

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

export function hashPassword(password) {
  const salt = crypto.randomBytes(16);
  const derived = crypto.scryptSync(password, salt, 64);
  return `scrypt:${salt.toString("hex")}:${derived.toString("hex")}`;
}

export function verifyPassword(password, storedHash) {
  if (typeof password !== "string" || typeof storedHash !== "string") return false;
  const parts = storedHash.split(":");
  if (parts.length !== 3 || parts[0] !== "scrypt") return false;
  const [, saltHex, keyHex] = parts;
  try {
    const salt = Buffer.from(saltHex, "hex");
    const expected = Buffer.from(keyHex, "hex");
    if (salt.length === 0 || expected.length === 0) return false;
    const derived = crypto.scryptSync(password, salt, expected.length);
    return crypto.timingSafeEqual(derived, expected);
  } catch {
    return false;
  }
}

function detectImageFormat(buffer) {
  if (!Buffer.isBuffer(buffer) || buffer.length < 12) return null;
  // PNG: 89 50 4E 47 0D 0A 1A 0A
  if (
    buffer[0] === 0x89 && buffer[1] === 0x50 && buffer[2] === 0x4e && buffer[3] === 0x47 &&
    buffer[4] === 0x0d && buffer[5] === 0x0a && buffer[6] === 0x1a && buffer[7] === 0x0a
  ) {
    return { mime: "image/png", ext: ".png" };
  }
  // JPEG: FF D8 FF
  if (buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) {
    return { mime: "image/jpeg", ext: ".jpg" };
  }
  // WebP: RIFF....WEBP
  if (
    buffer.subarray(0, 4).toString("ascii") === "RIFF" &&
    buffer.subarray(8, 12).toString("ascii") === "WEBP"
  ) {
    return { mime: "image/webp", ext: ".webp" };
  }
  return null;
}

function emptyStore() {
  return {
    version: 1,
    adminPasswordHash: null,
    channelProfile: {
      displayName: "PD MESSAGES OFFICIAL",
      avatarUrl: "",
      avatarFile: "",
      avatarMime: "",
      updatedAt: 0,
    },
    announcements: [],
    readReceipts: {}, // announcementId -> [deviceId]
    deliveries: {}, // announcementId -> [deviceId]
  };
}

function atomicWriteJson(filePath, data) {
  fs.mkdirSync(path.dirname(filePath), { recursive: true });
  const tmp = `${filePath}.${crypto.randomUUID()}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(data, null, 2), { encoding: "utf8", mode: 0o600 });
  fs.renameSync(tmp, filePath);
}

function loadStore(storeFile, env) {
  let store = emptyStore();
  if (fs.existsSync(storeFile)) {
    try {
      const parsed = JSON.parse(fs.readFileSync(storeFile, "utf8"));
      store = { ...emptyStore(), ...parsed };
    } catch {
      store = emptyStore();
    }
  }
  // Configure password hash from deployment secret ONLY if not already persisted or overridden by ADMIN_PASSWORD_HASH
  if (env.ADMIN_PASSWORD_HASH && env.ADMIN_PASSWORD_HASH.startsWith("scrypt:")) {
    if (store.adminPasswordHash !== env.ADMIN_PASSWORD_HASH) {
      store.adminPasswordHash = env.ADMIN_PASSWORD_HASH;
      atomicWriteJson(storeFile, store);
    }
  } else if (!store.adminPasswordHash && env.ADMIN_PASSWORD && env.ADMIN_PASSWORD.length >= 6) {
    store.adminPasswordHash = hashPassword(env.ADMIN_PASSWORD);
    atomicWriteJson(storeFile, store);
  }
  return store;
}

function sendJson(res, status, payload, extraHeaders = {}) {
  const body = JSON.stringify(payload);
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Referrer-Policy": "no-referrer",
    "Content-Security-Policy": "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' https: data: blob:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'",
    ...extraHeaders,
  });
  res.end(body);
}

function readJsonBody(req, maxBytes = 64 * 1024) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > maxBytes) {
        reject(new Error("BODY_TOO_LARGE"));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      if (total === 0) return resolve({});
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString("utf8")));
      } catch {
        reject(new Error("INVALID_JSON"));
      }
    });
    req.on("error", reject);
  });
}

function getClientIp(req, trustProxy) {
  if (trustProxy) {
    const fwd = req.headers["x-forwarded-for"];
    if (typeof fwd === "string" && fwd.trim()) {
      return fwd.split(",")[0].trim();
    }
  }
  return req.socket?.remoteAddress || "unknown";
}

function getMimeType(filePath) {
  switch (path.extname(filePath).toLowerCase()) {
    case ".html": return "text/html; charset=utf-8";
    case ".css": return "text/css; charset=utf-8";
    case ".js": return "application/javascript; charset=utf-8";
    case ".svg": return "image/svg+xml";
    case ".png": return "image/png";
    default: return "application/octet-stream";
  }
}

export function createOfficialServer(options = {}) {
  const env = options.env || process.env;
  const dataDir = options.dataDir || env.DATA_DIR || path.join(__dirname, "data");
  const storeFile = path.join(dataDir, "store.json");
  const sessionTtlMs = Number(options.sessionTtlMs || env.SESSION_TTL_MS || 4 * 60 * 60 * 1000);
  const maxLoginAttempts = Number(options.maxLoginAttempts || 5);
  const rateWindowMs = Number(options.rateWindowMs || 15 * 60 * 1000);
  const trustProxy = String(options.trustProxy ?? env.TRUST_PROXY ?? "false") === "true";
  const allowedOrigins = new Set(
    String(env.ALLOWED_ORIGINS || "")
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean)
  );

  const store = loadStore(storeFile, env);
  const sessions = new Map(); // tokenHash -> { createdAt, expiresAt }
  const loginAttempts = new Map(); // ip -> [timestamps]

  function persist() {
    atomicWriteJson(storeFile, store);
  }

  function promoteScheduled() {
    const now = Date.now();
    let changed = false;
    for (const item of store.announcements) {
      if (item.status === "SCHEDULED" && item.scheduledAt && item.scheduledAt <= now) {
        item.status = "PUBLISHED";
        item.publishedAt = now;
        item.updatedAt = now;
        changed = true;
      }
    }
    if (changed) persist();
  }

  function hashToken(token) {
    return crypto.createHash("sha256").update(token).digest("hex");
  }

  function issueSession() {
    const raw = crypto.randomBytes(32).toString("base64url");
    const now = Date.now();
    const expiresAt = now + sessionTtlMs;
    sessions.set(hashToken(raw), { createdAt: now, expiresAt });
    return { token: raw, expiresAt };
  }

  function requireAdmin(req) {
    const auth = req.headers.authorization;
    if (typeof auth !== "string" || !auth.startsWith("Bearer ")) return null;
    const raw = auth.slice(7).trim();
    if (!raw) return null;
    const key = hashToken(raw);
    const session = sessions.get(key);
    if (!session) return null;
    if (session.expiresAt <= Date.now()) {
      sessions.delete(key);
      return null;
    }
    return key;
  }

  function checkRateLimit(ip) {
    const now = Date.now();
    const recent = (loginAttempts.get(ip) || []).filter((ts) => now - ts < rateWindowMs);
    loginAttempts.set(ip, recent);
    return recent.length < maxLoginAttempts;
  }

  function recordFailedAttempt(ip) {
    const now = Date.now();
    const recent = (loginAttempts.get(ip) || []).filter((ts) => now - ts < rateWindowMs);
    recent.push(now);
    loginAttempts.set(ip, recent);
  }

  function clearAttempts(ip) {
    loginAttempts.delete(ip);
  }

  function decorateAdminRecord(item) {
    const delivered = store.deliveries[item.id] || [];
    const reads = store.readReceipts[item.id] || [];
    return {
      ...item,
      deliveredCount: delivered.length,
      readCount: reads.length,
    };
  }

  function toPublicRecord(item) {
    return {
      id: item.id,
      title: item.title,
      body: item.body,
      category: item.category,
      priority: item.priority,
      audience: item.audience,
      attachmentUrl: item.attachmentUrl,
      actionUrl: item.actionUrl,
      actionLabel: item.actionLabel,
      publishedAt: item.publishedAt,
      updatedAt: item.updatedAt,
      editedAt: item.editedAt || null,
      isPinned: Boolean(item.isPinned),
      senderLabel: store.channelProfile?.displayName || "PD MESSAGES OFFICIAL",
    };
  }

  function publicChannelProfile() {
    const prof = store.channelProfile || {};
    const displayName = sanitizeText(prof.displayName || "PD MESSAGES OFFICIAL", 48) || "PD MESSAGES OFFICIAL";
    const updatedAt = Number(prof.updatedAt || 0) || 0;
    const hasFile = Boolean(prof.avatarFile) && fs.existsSync(path.join(dataDir, path.basename(prof.avatarFile)));
    const avatarUrl = hasFile
      ? `/api/v1/channel/avatar?v=${updatedAt}`
      : sanitizeHttpsUrl(prof.avatarUrl || "");
    return { displayName, avatarUrl, updatedAt };
  }

  function clearStoredAvatarFile() {
    const prev = store.channelProfile?.avatarFile;
    if (prev) {
      const target = path.join(dataDir, path.basename(prev));
      try {
        if (fs.existsSync(target)) fs.unlinkSync(target);
      } catch {}
    }
    store.channelProfile = {
      displayName: store.channelProfile?.displayName || "PD MESSAGES OFFICIAL",
      avatarUrl: "",
      avatarFile: "",
      avatarMime: "",
      updatedAt: Date.now(),
    };
  }

  function applyCors(req, res, isPublic) {
    const origin = req.headers.origin;
    if (!origin) return {};
    if (allowedOrigins.has(origin)) {
      return {
        "Access-Control-Allow-Origin": origin,
        "Access-Control-Allow-Headers": "Content-Type, Authorization",
        "Access-Control-Allow-Methods": "GET, POST, PUT, DELETE, OPTIONS",
        Vary: "Origin",
      };
    }
    if (isPublic && allowedOrigins.size === 0) {
      return {
        "Access-Control-Allow-Origin": "*",
        "Access-Control-Allow-Headers": "Content-Type",
        "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      };
    }
    return {};
  }

  function validateAnnouncementPayload(body) {
    const title = sanitizeText(body.title, 160);
    const messageBody = sanitizeText(body.body, 4000);
    if (!title || !messageBody) {
      return { error: "Title and message body are required." };
    }
    const category = VALID_CATEGORIES.has(String(body.category || "").toUpperCase())
      ? String(body.category).toUpperCase()
      : "ANNOUNCEMENT";
    const priority = VALID_PRIORITIES.has(String(body.priority || "").toUpperCase())
      ? String(body.priority).toUpperCase()
      : "NORMAL";
    const audience = VALID_AUDIENCES.has(String(body.audience || "").toUpperCase())
      ? String(body.audience).toUpperCase()
      : "ALL";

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

  const server = http.createServer(async (req, res) => {
    try {
      promoteScheduled();
      const parsedUrl = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
      const pathname = parsedUrl.pathname;
      const method = (req.method || "GET").toUpperCase();
      const isAdminRoute = pathname.startsWith("/api/v1/admin");
      const corsHeaders = applyCors(req, res, !isAdminRoute);

      if (method === "OPTIONS") {
        res.writeHead(204, corsHeaders);
        res.end();
        return;
      }

      if (pathname === "/health" && method === "GET") {
        return sendJson(res, 200, { ok: true, authConfigured: Boolean(store.adminPasswordHash) }, corsHeaders);
      }

      // ---- Public channel profile & avatar endpoints ----
      if (pathname === "/api/v1/channel/profile" && method === "GET") {
        return sendJson(res, 200, { channelProfile: publicChannelProfile() }, corsHeaders);
      }

      if (pathname === "/api/v1/channel/avatar" && method === "GET") {
        const prof = store.channelProfile || {};
        if (!prof.avatarFile || !prof.avatarMime) {
          return sendJson(res, 404, { error: "No custom avatar configured." }, corsHeaders);
        }
        const safeFile = path.join(dataDir, path.basename(prof.avatarFile));
        if (!safeFile.startsWith(dataDir) || !fs.existsSync(safeFile)) {
          return sendJson(res, 404, { error: "Avatar file not found." }, corsHeaders);
        }
        res.writeHead(200, {
          "Content-Type": prof.avatarMime,
          "Cache-Control": "public, max-age=300",
          "X-Content-Type-Options": "nosniff",
          ...corsHeaders,
        });
        fs.createReadStream(safeFile).pipe(res);
        return;
      }

      // ---- Public client sync endpoints ----
      if (pathname === "/api/v1/announcements" && method === "GET") {
        const since = Number(parsedUrl.searchParams.get("since") || "0") || 0;
        const deviceId = sanitizeText(parsedUrl.searchParams.get("deviceId") || "", 80);
        const audienceFilter = sanitizeText(parsedUrl.searchParams.get("audience") || "", 24).toUpperCase();

        const published = store.announcements
          .filter((item) => item.status === "PUBLISHED")
          .filter((item) => (since > 0 ? (item.updatedAt || item.publishedAt || 0) >= since : true))
          .filter((item) => (!audienceFilter || item.audience === "ALL" || item.audience === audienceFilter))
          .sort((a, b) => (b.isPinned - a.isPinned) || ((b.publishedAt || 0) - (a.publishedAt || 0)));

        if (deviceId) {
          let dirty = false;
          for (const item of published) {
            const list = store.deliveries[item.id] || [];
            if (!list.includes(deviceId)) {
              list.push(deviceId);
              store.deliveries[item.id] = list;
              dirty = true;
            }
          }
          if (dirty) persist();
        }

        return sendJson(
          res,
          200,
          {
            announcements: published.map(toPublicRecord),
            channelProfile: publicChannelProfile(),
            serverTime: Date.now(),
          },
          corsHeaders
        );
      }

      const readMatch = pathname.match(/^\/api\/v1\/announcements\/([^/]+)\/read$/);
      if (readMatch && method === "POST") {
        const id = decodeURIComponent(readMatch[1]);
        const target = store.announcements.find((a) => a.id === id && a.status === "PUBLISHED");
        if (!target) {
          return sendJson(res, 404, { error: "Announcement not found." }, corsHeaders);
        }
        const body = await readJsonBody(req);
        const deviceId = sanitizeText(body.deviceId || "", 80);
        if (deviceId) {
          const reads = store.readReceipts[id] || [];
          if (!reads.includes(deviceId)) {
            reads.push(deviceId);
            store.readReceipts[id] = reads;
            persist();
          }
        }
        return sendJson(res, 200, { ok: true }, corsHeaders);
      }

      // ---- Password-only Admin auth endpoints ----
      if (pathname === "/api/v1/admin/status" && method === "GET") {
        return sendJson(
          res,
          200,
          { configured: Boolean(store.adminPasswordHash), authenticated: Boolean(requireAdmin(req)) },
          corsHeaders
        );
      }

      if (pathname === "/api/v1/admin/bootstrap" && method === "POST") {
        if (store.adminPasswordHash) {
          return sendJson(res, 403, { error: "Admin password is already configured." }, corsHeaders);
        }
        const ip = getClientIp(req, trustProxy);
        if (!checkRateLimit(ip)) {
          return sendJson(res, 429, { error: "Too many attempts. Try again later." }, corsHeaders);
        }
        const body = await readJsonBody(req);
        const password = typeof body.password === "string" ? body.password : "";
        if (password.length < 8) {
          recordFailedAttempt(ip);
          return sendJson(res, 400, { error: "Initial password must be at least 8 characters." }, corsHeaders);
        }
        store.adminPasswordHash = hashPassword(password);
        persist();
        clearAttempts(ip);
        const session = issueSession();
        return sendJson(res, 200, { token: session.token, expiresAt: session.expiresAt }, corsHeaders);
      }

      if (pathname === "/api/v1/admin/login" && method === "POST") {
        if (!store.adminPasswordHash) {
          return sendJson(
            res,
            503,
            { error: "Admin password is not configured. Set ADMIN_PASSWORD_HASH or run one-time bootstrap." },
            corsHeaders
          );
        }
        const ip = getClientIp(req, trustProxy);
        if (!checkRateLimit(ip)) {
          return sendJson(res, 429, { error: "Too many login attempts. Please wait before retrying." }, corsHeaders);
        }
        const body = await readJsonBody(req);
        const password = typeof body.password === "string" ? body.password : "";
        if (!verifyPassword(password, store.adminPasswordHash)) {
          recordFailedAttempt(ip);
          return sendJson(res, 401, { error: "Invalid password." }, corsHeaders);
        }
        clearAttempts(ip);
        const session = issueSession();
        return sendJson(res, 200, { token: session.token, expiresAt: session.expiresAt }, corsHeaders);
      }

      if (pathname === "/api/v1/admin/logout" && method === "POST") {
        const key = requireAdmin(req);
        if (key) sessions.delete(key);
        return sendJson(res, 200, { ok: true }, corsHeaders);
      }

      // ---- Protected Admin API endpoints ----
      if (isAdminRoute) {
        const sessionKey = requireAdmin(req);
        if (!sessionKey) {
          return sendJson(res, 401, { error: "Admin authentication required." }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/change-password" && method === "POST") {
          const body = await readJsonBody(req);
          const currentPassword = typeof body.currentPassword === "string" ? body.currentPassword : "";
          const newPassword = typeof body.newPassword === "string" ? body.newPassword : "";
          if (!verifyPassword(currentPassword, store.adminPasswordHash)) {
            return sendJson(res, 403, { error: "Current password is incorrect." }, corsHeaders);
          }
          if (newPassword.length < 8) {
            return sendJson(res, 400, { error: "New password must be at least 8 characters." }, corsHeaders);
          }
          store.adminPasswordHash = hashPassword(newPassword);
          persist();
          // Revoke all previous sessions and issue a fresh token for this caller
          sessions.clear();
          const fresh = issueSession();
          return sendJson(res, 200, { ok: true, token: fresh.token, expiresAt: fresh.expiresAt }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/profile" && method === "GET") {
          return sendJson(res, 200, { channelProfile: publicChannelProfile() }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/profile" && method === "PUT") {
          const body = await readJsonBody(req);
          const current = store.channelProfile || emptyStore().channelProfile;
          const nextName =
            typeof body.displayName === "string"
              ? sanitizeText(body.displayName, 48) || "PD MESSAGES OFFICIAL"
              : current.displayName || "PD MESSAGES OFFICIAL";
          const clearAvatar = Boolean(body.clearAvatar);
          let nextAvatarUrl = current.avatarUrl || "";
          let nextAvatarFile = current.avatarFile || "";
          let nextAvatarMime = current.avatarMime || "";

          if (clearAvatar) {
            clearStoredAvatarFile();
            nextAvatarUrl = "";
            nextAvatarFile = "";
            nextAvatarMime = "";
          } else if (typeof body.avatarUrl === "string") {
            const trimmed = body.avatarUrl.trim();
            if (!trimmed) {
              // Keep existing uploaded file unless caller explicitly passed clearAvatar
            } else if (trimmed.startsWith("/api/v1/channel/avatar")) {
              // Caller sent back the server-served relative URL; keep uploaded file intact
            } else {
              const safeUrl = sanitizeHttpsUrl(trimmed);
              if (!safeUrl) {
                return sendJson(res, 400, { error: "Profile image URL must use https://." }, corsHeaders);
              }
              clearStoredAvatarFile();
              nextAvatarUrl = safeUrl;
              nextAvatarFile = "";
              nextAvatarMime = "";
            }
          }

          store.channelProfile = {
            displayName: nextName,
            avatarUrl: nextAvatarUrl,
            avatarFile: nextAvatarFile,
            avatarMime: nextAvatarMime,
            updatedAt: Date.now(),
          };
          persist();
          return sendJson(res, 200, { channelProfile: publicChannelProfile() }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/profile/avatar" && method === "POST") {
          const body = await readJsonBody(req, 800 * 1024);
          const raw = typeof body.imageBase64 === "string" ? body.imageBase64.trim() : "";
          if (!raw) {
            return sendJson(res, 400, { error: "Image data is required." }, corsHeaders);
          }
          const commaIdx = raw.indexOf(",");
          const base64Part = raw.startsWith("data:") && commaIdx > 0 ? raw.slice(commaIdx + 1) : raw;
          let buffer;
          try {
            buffer = Buffer.from(base64Part, "base64");
          } catch {
            return sendJson(res, 400, { error: "Invalid base64 image data." }, corsHeaders);
          }
          const maxBytes = 512 * 1024;
          if (buffer.length === 0 || buffer.length > maxBytes) {
            return sendJson(res, 400, { error: "Image must be between 1 byte and 512 KB." }, corsHeaders);
          }
          const detected = detectImageFormat(buffer);
          if (!detected) {
            return sendJson(res, 400, { error: "Only PNG, JPEG, or WebP images are allowed." }, corsHeaders);
          }
          const prevDisplayName = store.channelProfile?.displayName || "PD MESSAGES OFFICIAL";
          clearStoredAvatarFile();
          const fileName = `channel-avatar${detected.ext}`;
          fs.mkdirSync(dataDir, { recursive: true });
          const dest = path.join(dataDir, fileName);
          const tmp = `${dest}.${crypto.randomUUID()}.tmp`;
          fs.writeFileSync(tmp, buffer, { mode: 0o600 });
          fs.renameSync(tmp, dest);
          store.channelProfile = {
            displayName: prevDisplayName,
            avatarUrl: "",
            avatarFile: fileName,
            avatarMime: detected.mime,
            updatedAt: Date.now(),
          };
          persist();
          return sendJson(res, 200, { channelProfile: publicChannelProfile() }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/profile/avatar" && method === "DELETE") {
          const prevDisplayName = store.channelProfile?.displayName || "PD MESSAGES OFFICIAL";
          clearStoredAvatarFile();
          store.channelProfile.displayName = prevDisplayName;
          persist();
          return sendJson(res, 200, { channelProfile: publicChannelProfile() }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/stats" && method === "GET") {
          const counts = { total: 0, draft: 0, scheduled: 0, published: 0, failed: 0, archived: 0, totalDeliveries: 0, totalReads: 0 };
          for (const item of store.announcements) {
            counts.total += 1;
            const k = item.status.toLowerCase();
            if (k in counts) counts[k] += 1;
            counts.totalDeliveries += (store.deliveries[item.id] || []).length;
            counts.totalReads += (store.readReceipts[item.id] || []).length;
          }
          return sendJson(res, 200, counts, corsHeaders);
        }

        if (pathname === "/api/v1/admin/announcements" && method === "GET") {
          const filter = sanitizeText(parsedUrl.searchParams.get("status") || "", 24).toUpperCase();
          const items = store.announcements
            .filter((item) => (!filter || !VALID_STATUSES.has(filter) || item.status === filter))
            .sort((a, b) => (b.updatedAt || b.createdAt || 0) - (a.updatedAt || a.createdAt || 0))
            .map(decorateAdminRecord);
          return sendJson(res, 200, { announcements: items }, corsHeaders);
        }

        if (pathname === "/api/v1/admin/announcements" && method === "POST") {
          const body = await readJsonBody(req);
          const validated = validateAnnouncementPayload(body);
          if (validated.error) return sendJson(res, 400, { error: validated.error }, corsHeaders);
          const v = validated.value;
          const now = Date.now();
          let status = "DRAFT";
          let publishedAt = null;
          if (v.publishNow) {
            status = "PUBLISHED";
            publishedAt = now;
          } else if (v.scheduledAt && v.scheduledAt > now) {
            status = "SCHEDULED";
          }
          const item = {
            id: `pd_off_${crypto.randomUUID()}`,
            title: v.title,
            body: v.body,
            category: v.category,
            priority: v.priority,
            audience: v.audience,
            attachmentUrl: v.attachmentUrl,
            actionUrl: v.actionUrl,
            actionLabel: v.actionLabel,
            isPinned: v.isPinned,
            status,
            createdAt: now,
            updatedAt: now,
            publishedAt,
            scheduledAt: status === "SCHEDULED" ? v.scheduledAt : null,
            editedAt: null,
            editHistory: [],
            errorMessage: "",
          };
          store.announcements.push(item);
          persist();
          return sendJson(res, 201, { announcement: decorateAdminRecord(item) }, corsHeaders);
        }

        const actionMatch = pathname.match(/^\/api\/v1\/admin\/announcements\/([^/]+)\/(publish|archive)$/);
        if (actionMatch && method === "POST") {
          const id = decodeURIComponent(actionMatch[1]);
          const action = actionMatch[2];
          const item = store.announcements.find((a) => a.id === id);
          if (!item) return sendJson(res, 404, { error: "Announcement not found." }, corsHeaders);
          const now = Date.now();
          item.editHistory = item.editHistory || [];
          item.editHistory.push({ at: now, action, previousStatus: item.status });
          if (action === "publish") {
            item.status = "PUBLISHED";
            item.publishedAt = item.publishedAt || now;
            item.scheduledAt = null;
          } else {
            item.status = "ARCHIVED";
          }
          item.updatedAt = now;
          persist();
          return sendJson(res, 200, { announcement: decorateAdminRecord(item) }, corsHeaders);
        }

        const itemMatch = pathname.match(/^\/api\/v1\/admin\/announcements\/([^/]+)$/);
        if (itemMatch && method === "PUT") {
          const id = decodeURIComponent(itemMatch[1]);
          const item = store.announcements.find((a) => a.id === id);
          if (!item) return sendJson(res, 404, { error: "Announcement not found." }, corsHeaders);
          const body = await readJsonBody(req);
          const validated = validateAnnouncementPayload(body);
          if (validated.error) return sendJson(res, 400, { error: validated.error }, corsHeaders);
          const v = validated.value;
          const now = Date.now();
          item.editHistory = item.editHistory || [];
          item.editHistory.push({
            at: now,
            action: "edit",
            previousTitle: item.title,
            previousBody: item.body,
            previousStatus: item.status,
          });
          item.title = v.title;
          item.body = v.body;
          item.category = v.category;
          item.priority = v.priority;
          item.audience = v.audience;
          item.attachmentUrl = v.attachmentUrl;
          item.actionUrl = v.actionUrl;
          item.actionLabel = v.actionLabel;
          item.isPinned = v.isPinned;
          item.editedAt = now;
          item.updatedAt = now;
          if (v.publishNow) {
            item.status = "PUBLISHED";
            item.publishedAt = item.publishedAt || now;
            item.scheduledAt = null;
          } else if (v.scheduledAt && v.scheduledAt > now) {
            item.status = "SCHEDULED";
            item.scheduledAt = v.scheduledAt;
          }
          persist();
          return sendJson(res, 200, { announcement: decorateAdminRecord(item) }, corsHeaders);
        }

        return sendJson(res, 404, { error: "Admin endpoint not found." }, corsHeaders);
      }

      // ---- Static Responsive Admin Website ----
      if (method === "GET") {
        const reqPath = pathname === "/" ? "/index.html" : pathname;
        const safePath = path.normalize(reqPath).replace(/^(\.\.[/\\])+/, "");
        const resolved = path.join(PUBLIC_DIR, safePath);
        if (resolved.startsWith(PUBLIC_DIR) && fs.existsSync(resolved) && fs.statSync(resolved).isFile()) {
          res.writeHead(200, {
            "Content-Type": getMimeType(resolved),
            "X-Content-Type-Options": "nosniff",
            "X-Frame-Options": "DENY",
            "Referrer-Policy": "no-referrer",
            "Content-Security-Policy": "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' https: data: blob:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'",
          });
          fs.createReadStream(resolved).pipe(res);
          return;
        }
      }

      sendJson(res, 404, { error: "Not found." }, corsHeaders);
    } catch (err) {
      if (err && err.message === "BODY_TOO_LARGE") {
        return sendJson(res, 413, { error: "Request body too large." });
      }
      if (err && err.message === "INVALID_JSON") {
        return sendJson(res, 400, { error: "Invalid JSON payload." });
      }
      sendJson(res, 500, { error: "Internal server error." });
    }
  });

  return server;
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const port = Number(process.env.PORT || 8787);
  const server = createOfficialServer();
  server.listen(port, () => {
    console.log(`PD Official Communication Server listening on port ${port}`);
  });
}
