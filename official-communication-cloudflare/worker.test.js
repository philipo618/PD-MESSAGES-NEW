import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import worker, {
  hashPassword,
  verifyPassword,
  sanitizeText,
  sanitizeHttpsUrl,
  validateClientId,
  validateReaction,
} from "./src/worker.js";

const __dirname = dirname(fileURLToPath(import.meta.url));

// Valid 1x1 transparent PNG (67 bytes) for magic-byte upload verification.
const TINY_PNG_BASE64 =
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";

// Pure-JS in-memory D1 adapter supporting every SQL statement in src/worker.js.
// Avoids experimental node:sqlite flags so tests run cleanly on Node 20+.
function createFakeD1() {
  const settings = new Map();
  let avatarBlob = null;
  const announcements = new Map();
  const deliveries = new Set(); // `${announcementId}|${deviceId}`
  const readReceipts = new Set(); // `${announcementId}|${deviceId}`
  const sessions = new Map(); // tokenHash -> { token_hash, created_at, expires_at }
  const loginAttempts = []; // { id, ip, attempted_at }
  const feedbackItems = new Map(); // id -> row
  const reactions = new Map(); // `${target_type}|${target_id}|${client_id}` -> row
  const feedbackRateLimits = []; // { id, ip, action, created_at }
  let nextAttemptId = 1;
  let nextRateId = 1;

  function exec(sql, params) {
    const s = sql.replace(/\s+/g, " ").trim();

    if (/^CREATE (TABLE|INDEX)/i.test(s)) {
      return { results: [], success: true };
    }

    // ---- settings ----
    if (s.startsWith("SELECT value FROM settings WHERE key = ?")) {
      const row = settings.get(params[0]);
      return { results: row ? [{ value: row.value }] : [], success: true };
    }
    if (s.startsWith("INSERT INTO settings (key, value, updated_at)")) {
      settings.set(params[0], { value: String(params[1]), updated_at: Number(params[2]) });
      return { results: [], success: true };
    }

    // ---- channel_avatar_blob ----
    if (s.startsWith("SELECT updated_at FROM channel_avatar_blob WHERE id = 1")) {
      return { results: avatarBlob ? [{ updated_at: avatarBlob.updated_at }] : [], success: true };
    }
    if (s.startsWith("SELECT mime, data_base64 FROM channel_avatar_blob WHERE id = 1")) {
      return {
        results: avatarBlob ? [{ mime: avatarBlob.mime, data_base64: avatarBlob.data_base64 }] : [],
        success: true,
      };
    }
    if (s.startsWith("INSERT INTO channel_avatar_blob")) {
      avatarBlob = {
        id: 1,
        mime: String(params[0]),
        data_base64: String(params[1]),
        updated_at: Number(params[2]),
      };
      return { results: [], success: true };
    }
    if (s.startsWith("DELETE FROM channel_avatar_blob WHERE id = 1")) {
      avatarBlob = null;
      return { results: [], success: true };
    }

    // ---- admin_sessions ----
    if (s.startsWith("DELETE FROM admin_sessions WHERE expires_at <= ?")) {
      const now = Number(params[0]);
      for (const [k, v] of sessions.entries()) {
        if (v.expires_at <= now) sessions.delete(k);
      }
      return { results: [], success: true };
    }
    if (s.startsWith("DELETE FROM admin_sessions WHERE token_hash = ?")) {
      sessions.delete(params[0]);
      return { results: [], success: true };
    }
    if (s === "DELETE FROM admin_sessions") {
      sessions.clear();
      return { results: [], success: true };
    }
    if (s.startsWith("INSERT INTO admin_sessions")) {
      sessions.set(params[0], {
        token_hash: params[0],
        created_at: Number(params[1]),
        expires_at: Number(params[2]),
      });
      return { results: [], success: true };
    }
    if (s.startsWith("SELECT expires_at FROM admin_sessions WHERE token_hash = ?")) {
      const row = sessions.get(params[0]);
      return { results: row ? [{ expires_at: row.expires_at }] : [], success: true };
    }

    // ---- login_attempts ----
    if (s.startsWith("DELETE FROM login_attempts WHERE attempted_at < ?")) {
      const cutoff = Number(params[0]);
      for (let i = loginAttempts.length - 1; i >= 0; i -= 1) {
        if (loginAttempts[i].attempted_at < cutoff) loginAttempts.splice(i, 1);
      }
      return { results: [], success: true };
    }
    if (s.startsWith("DELETE FROM login_attempts WHERE ip = ?")) {
      const ip = params[0];
      for (let i = loginAttempts.length - 1; i >= 0; i -= 1) {
        if (loginAttempts[i].ip === ip) loginAttempts.splice(i, 1);
      }
      return { results: [], success: true };
    }
    if (s.startsWith("SELECT COUNT(*) AS cnt FROM login_attempts WHERE ip = ? AND attempted_at >= ?")) {
      const ip = params[0];
      const cutoff = Number(params[1]);
      const cnt = loginAttempts.filter((a) => a.ip === ip && a.attempted_at >= cutoff).length;
      return { results: [{ cnt }], success: true };
    }
    if (s.startsWith("INSERT INTO login_attempts")) {
      loginAttempts.push({ id: nextAttemptId++, ip: params[0], attempted_at: Number(params[1]) });
      return { results: [], success: true };
    }

    // ---- deliveries & read_receipts ----
    if (s.startsWith("INSERT OR IGNORE INTO deliveries")) {
      deliveries.add(`${params[0]}|${params[1]}`);
      return { results: [], success: true };
    }
    if (s.startsWith("INSERT OR IGNORE INTO read_receipts")) {
      readReceipts.add(`${params[0]}|${params[1]}`);
      return { results: [], success: true };
    }
    if (s.startsWith("SELECT COUNT(*) AS cnt FROM deliveries WHERE announcement_id = ?")) {
      const prefix = `${params[0]}|`;
      const cnt = [...deliveries].filter((k) => k.startsWith(prefix)).length;
      return { results: [{ cnt }], success: true };
    }
    if (s.startsWith("SELECT COUNT(*) AS cnt FROM read_receipts WHERE announcement_id = ?")) {
      const prefix = `${params[0]}|`;
      const cnt = [...readReceipts].filter((k) => k.startsWith(prefix)).length;
      return { results: [{ cnt }], success: true };
    }
    if (s === "SELECT COUNT(*) AS cnt FROM deliveries") {
      return { results: [{ cnt: deliveries.size }], success: true };
    }
    if (s === "SELECT COUNT(*) AS cnt FROM read_receipts") {
      return { results: [{ cnt: readReceipts.size }], success: true };
    }

    // ---- announcements ----
    if (s.startsWith("UPDATE announcements SET status = 'PUBLISHED', published_at = ?, updated_at = ? WHERE status = 'SCHEDULED'")) {
      const now = Number(params[2]);
      for (const row of announcements.values()) {
        if (row.status === "SCHEDULED" && row.scheduled_at !== null && row.scheduled_at <= now) {
          row.status = "PUBLISHED";
          row.published_at = Number(params[0]);
          row.updated_at = Number(params[1]);
        }
      }
      return { results: [], success: true };
    }
    if (s.startsWith("INSERT INTO announcements")) {
      const row = {
        id: params[0],
        title: params[1],
        body: params[2],
        category: params[3],
        priority: params[4],
        audience: params[5],
        attachment_url: params[6],
        action_url: params[7],
        action_label: params[8],
        is_pinned: Number(params[9]),
        status: params[10],
        created_at: Number(params[11]),
        updated_at: Number(params[12]),
        published_at: params[13] === null ? null : Number(params[13]),
        scheduled_at: params[14] === null ? null : Number(params[14]),
        edited_at: null,
        edit_history_json: "[]",
        error_message: "",
      };
      announcements.set(row.id, row);
      return { results: [], success: true };
    }
    if (s.startsWith("SELECT id FROM announcements WHERE id = ? AND status = 'PUBLISHED'")) {
      const row = announcements.get(params[0]);
      return { results: row && row.status === "PUBLISHED" ? [{ id: row.id }] : [], success: true };
    }
    if (s.startsWith("SELECT * FROM announcements WHERE id = ?")) {
      const row = announcements.get(params[0]);
      return { results: row ? [{ ...row }] : [], success: true };
    }
    if (s.startsWith("SELECT status, COUNT(*) AS cnt FROM announcements GROUP BY status")) {
      const counts = new Map();
      for (const row of announcements.values()) {
        counts.set(row.status, (counts.get(row.status) || 0) + 1);
      }
      return {
        results: [...counts.entries()].map(([status, cnt]) => ({ status, cnt })),
        success: true,
      };
    }
    if (s.startsWith("SELECT * FROM announcements WHERE status = 'PUBLISHED'")) {
      let idx = 0;
      const hasSince = s.includes("COALESCE(updated_at, published_at, 0) >= ?");
      const since = hasSince ? Number(params[idx++]) : 0;
      const hasAudience = s.includes("(audience = 'ALL' OR audience = ?)");
      const audience = hasAudience ? String(params[idx++]) : "";
      const list = [...announcements.values()]
        .filter((r) => r.status === "PUBLISHED")
        .filter((r) => !hasSince || (r.updated_at || r.published_at || 0) >= since)
        .filter((r) => !hasAudience || r.audience === "ALL" || r.audience === audience)
        .sort((a, b) => {
          if (b.is_pinned !== a.is_pinned) return b.is_pinned - a.is_pinned;
          return (b.published_at || b.created_at) - (a.published_at || a.created_at);
        })
        .map((r) => ({ ...r }));
      return { results: list, success: true };
    }
    if (s.startsWith("SELECT * FROM announcements WHERE status = ? ORDER BY")) {
      const list = [...announcements.values()]
        .filter((r) => r.status === params[0])
        .sort((a, b) => (b.updated_at || b.created_at) - (a.updated_at || a.created_at))
        .map((r) => ({ ...r }));
      return { results: list, success: true };
    }
    if (s.startsWith("SELECT * FROM announcements ORDER BY")) {
      const list = [...announcements.values()]
        .sort((a, b) => (b.updated_at || b.created_at) - (a.updated_at || a.created_at))
        .map((r) => ({ ...r }));
      return { results: list, success: true };
    }
    if (s.startsWith("UPDATE announcements SET status = ?, published_at = ?, scheduled_at = ?, updated_at = ?, edit_history_json = ? WHERE id = ?")) {
      const row = announcements.get(params[5]);
      if (row) {
        row.status = params[0];
        row.published_at = params[1] === null ? null : Number(params[1]);
        row.scheduled_at = params[2] === null ? null : Number(params[2]);
        row.updated_at = Number(params[3]);
        row.edit_history_json = String(params[4]);
      }
      return { results: [], success: true };
    }
    if (s.startsWith("UPDATE announcements SET title = ?, body = ?, category = ?")) {
      const row = announcements.get(params[15]);
      if (row) {
        row.title = params[0];
        row.body = params[1];
        row.category = params[2];
        row.priority = params[3];
        row.audience = params[4];
        row.attachment_url = params[5];
        row.action_url = params[6];
        row.action_label = params[7];
        row.is_pinned = Number(params[8]);
        row.status = params[9];
        row.published_at = params[10] === null ? null : Number(params[10]);
        row.scheduled_at = params[11] === null ? null : Number(params[11]);
        row.edited_at = Number(params[12]);
        row.updated_at = Number(params[13]);
        row.edit_history_json = String(params[14]);
      }
      return { results: [], success: true };
    }

    // ---- feedback_rate_limits ----
    if (s.startsWith("DELETE FROM feedback_rate_limits WHERE action = ? AND created_at < ?")) {
      const action = String(params[0]);
      const cutoff = Number(params[1]);
      for (let i = feedbackRateLimits.length - 1; i >= 0; i -= 1) {
        if (feedbackRateLimits[i].action === action && feedbackRateLimits[i].created_at < cutoff) {
          feedbackRateLimits.splice(i, 1);
        }
      }
      return { results: [], success: true };
    }
    if (s.startsWith("SELECT COUNT(*) AS cnt FROM feedback_rate_limits WHERE ip = ? AND action = ? AND created_at >= ?")) {
      const ip = String(params[0]);
      const action = String(params[1]);
      const cutoff = Number(params[2]);
      const cnt = feedbackRateLimits.filter((r) => r.ip === ip && r.action === action && r.created_at >= cutoff).length;
      return { results: [{ cnt }], success: true };
    }
    if (s.startsWith("INSERT INTO feedback_rate_limits (ip, action, created_at)")) {
      feedbackRateLimits.push({
        id: nextRateId++,
        ip: String(params[0]),
        action: String(params[1]),
        created_at: Number(params[2]),
      });
      return { results: [], success: true };
    }

    // ---- reactions ----
    if (s.startsWith("SELECT target_id, client_id, reaction_type FROM reactions WHERE target_type = ?")) {
      const t = String(params[0]);
      const results = [...reactions.values()]
        .filter((r) => r.target_type === t)
        .map((r) => ({ target_id: r.target_id, client_id: r.client_id, reaction_type: r.reaction_type }));
      return { results, success: true };
    }
    if (s.startsWith("SELECT client_id, reaction_type FROM reactions WHERE target_type = ? AND target_id = ?")) {
      const t = String(params[0]);
      const id = String(params[1]);
      const results = [...reactions.values()]
        .filter((r) => r.target_type === t && r.target_id === id)
        .map((r) => ({ client_id: r.client_id, reaction_type: r.reaction_type }));
      return { results, success: true };
    }
    if (s === "SELECT target_type, target_id, reaction_type FROM reactions") {
      const results = [...reactions.values()].map((r) => ({
        target_type: r.target_type,
        target_id: r.target_id,
        reaction_type: r.reaction_type,
      }));
      return { results, success: true };
    }
    if (s.startsWith("INSERT INTO reactions (target_type, target_id, client_id, reaction_type, created_at, updated_at) VALUES ('feedback', ?, ?, ?, ?, ?)")) {
      const key = `feedback|${params[0]}|${params[1]}`;
      reactions.set(key, {
        target_type: "feedback",
        target_id: String(params[0]),
        client_id: String(params[1]),
        reaction_type: String(params[2]),
        created_at: Number(params[3]),
        updated_at: Number(params[4]),
      });
      return { results: [], success: true };
    }
    if (s.startsWith("INSERT INTO reactions (target_type, target_id, client_id, reaction_type, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)")) {
      const key = `${params[0]}|${params[1]}|${params[2]}`;
      reactions.set(key, {
        target_type: String(params[0]),
        target_id: String(params[1]),
        client_id: String(params[2]),
        reaction_type: String(params[3]),
        created_at: Number(params[4]),
        updated_at: Number(params[5]),
      });
      return { results: [], success: true };
    }
    if (s.startsWith("DELETE FROM reactions WHERE target_type = ? AND target_id = ? AND client_id = ?")) {
      reactions.delete(`${params[0]}|${params[1]}|${params[2]}`);
      return { results: [], success: true };
    }
    if (s.startsWith("DELETE FROM reactions WHERE target_type = 'feedback' AND target_id = ?")) {
      const targetId = String(params[0]);
      for (const [k, v] of reactions.entries()) {
        if (v.target_type === "feedback" && v.target_id === targetId) reactions.delete(k);
      }
      return { results: [], success: true };
    }

    // ---- feedback_items ----
    if (s === "SELECT id, reaction_type, comment, is_reviewed FROM feedback_items") {
      const results = [...feedbackItems.values()].map((r) => ({
        id: r.id,
        reaction_type: r.reaction_type,
        comment: r.comment,
        is_reviewed: r.is_reviewed,
      }));
      return { results, success: true };
    }
    if (s.startsWith("SELECT id, announcement_id, author_label, reaction_type, comment, created_at, updated_at FROM feedback_items ORDER BY created_at ")) {
      const asc = s.endsWith("ASC");
      const results = [...feedbackItems.values()]
        .sort((a, b) => (asc ? a.created_at - b.created_at : b.created_at - a.created_at))
        .map((r) => ({ ...r }));
      return { results, success: true };
    }
    if (s.startsWith("SELECT id, announcement_id, author_label, reaction_type, comment, is_reviewed, reviewed_at, created_at, updated_at FROM feedback_items ORDER BY created_at ")) {
      const asc = s.endsWith("ASC");
      const results = [...feedbackItems.values()]
        .sort((a, b) => (asc ? a.created_at - b.created_at : b.created_at - a.created_at))
        .map((r) => ({ ...r }));
      return { results, success: true };
    }
    if (s.startsWith("SELECT id FROM feedback_items WHERE client_id = ? AND comment = ? AND created_at >= ?")) {
      const row = [...feedbackItems.values()].find(
        (r) => r.client_id === params[0] && r.comment === params[1] && r.created_at >= Number(params[2])
      );
      return { results: row ? [{ id: row.id }] : [], success: true };
    }
    if (s.startsWith("SELECT id FROM feedback_items WHERE client_id = ? AND comment = '' AND reaction_type = ? AND created_at >= ?")) {
      const row = [...feedbackItems.values()].find(
        (r) => r.client_id === params[0] && r.comment === "" && r.reaction_type === params[1] && r.created_at >= Number(params[2])
      );
      return { results: row ? [{ id: row.id }] : [], success: true };
    }
    if (s.startsWith("SELECT id, client_id FROM feedback_items WHERE id = ?")) {
      const row = feedbackItems.get(params[0]);
      return { results: row ? [{ id: row.id, client_id: row.client_id }] : [], success: true };
    }
    if (s.startsWith("SELECT id, is_reviewed FROM feedback_items WHERE id = ?")) {
      const row = feedbackItems.get(params[0]);
      return { results: row ? [{ id: row.id, is_reviewed: row.is_reviewed }] : [], success: true };
    }
    if (s.startsWith("SELECT id FROM feedback_items WHERE id = ?")) {
      const row = feedbackItems.get(params[0]);
      return { results: row ? [{ id: row.id }] : [], success: true };
    }
    if (s.startsWith("INSERT INTO feedback_items")) {
      const row = {
        id: String(params[0]),
        announcement_id: params[1] === null ? null : String(params[1]),
        client_id: String(params[2]),
        author_label: String(params[3]),
        reaction_type: params[4] === null ? null : String(params[4]),
        comment: String(params[5]),
        is_reviewed: 0,
        reviewed_at: null,
        created_at: Number(params[6]),
        updated_at: Number(params[7]),
      };
      feedbackItems.set(row.id, row);
      return { results: [], success: true };
    }
    if (s.startsWith("UPDATE feedback_items SET reaction_type = NULL, updated_at = ? WHERE id = ? AND client_id = ?")) {
      const row = feedbackItems.get(params[1]);
      if (row && row.client_id === params[2]) {
        row.reaction_type = null;
        row.updated_at = Number(params[0]);
      }
      return { results: [], success: true };
    }
    if (s.startsWith("UPDATE feedback_items SET reaction_type = ?, updated_at = ? WHERE id = ? AND client_id = ?")) {
      const row = feedbackItems.get(params[2]);
      if (row && row.client_id === params[3]) {
        row.reaction_type = String(params[0]);
        row.updated_at = Number(params[1]);
      }
      return { results: [], success: true };
    }
    if (s.startsWith("UPDATE feedback_items SET is_reviewed = ?, reviewed_at = ?, updated_at = ? WHERE id = ?")) {
      const row = feedbackItems.get(params[3]);
      if (row) {
        row.is_reviewed = Number(params[0]);
        row.reviewed_at = params[1] === null ? null : Number(params[1]);
        row.updated_at = Number(params[2]);
      }
      return { results: [], success: true };
    }
    if (s.startsWith("DELETE FROM feedback_items WHERE id = ?")) {
      feedbackItems.delete(params[0]);
      return { results: [], success: true };
    }

    throw new Error(`Unhandled SQL in test fake D1: ${s}`);
  }

  return {
    prepare(sql) {
      let bound = [];
      const stmt = {
        bind(...args) {
          bound = args;
          return stmt;
        },
        async run() {
          return exec(sql, bound);
        },
        async first() {
          const res = exec(sql, bound);
          return res.results[0] || null;
        },
        async all() {
          return exec(sql, bound);
        },
      };
      return stmt;
    },
  };
}

function createTestEnv(passwordHash) {
  return {
    DB: createFakeD1(),
    ADMIN_PASSWORD_HASH: passwordHash,
    MAX_LOGIN_ATTEMPTS: "3",
    RATE_WINDOW_MS: "60000",
    MAX_FEEDBACK_PER_WINDOW: "10",
    MAX_REACTIONS_PER_WINDOW: "40",
    ASSETS: {
      async fetch() {
        return new Response("<html><body>Admin UI</body></html>", {
          status: 200,
          headers: { "Content-Type": "text/html; charset=utf-8" },
        });
      },
    },
  };
}

async function req(env, method, path, { body, token, ip = "203.0.113.10" } = {}) {
  const headers = { "CF-Connecting-IP": ip };
  if (token) headers.Authorization = `Bearer ${token}`;
  let payload;
  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
    payload = JSON.stringify(body);
  }
  const request = new Request(`https://pd-messages-official.example.workers.dev${path}`, {
    method,
    headers,
    body: payload,
  });
  const response = await worker.fetch(request, env);
  const contentType = response.headers.get("Content-Type") || "";
  const data = contentType.includes("application/json")
    ? await response.json()
    : new Uint8Array(await response.arrayBuffer());
  return { status: response.status, headers: response.headers, data };
}

test("sanitizes HTML/scripts and enforces HTTPS URLs", () => {
  assert.equal(sanitizeText("<script>alert(1)</script>Habari <b>PD</b>"), "Habari PD");
  assert.equal(sanitizeHttpsUrl("https://example.com/update"), "https://example.com/update");
  assert.equal(sanitizeHttpsUrl("http://example.com/insecure"), "");
  assert.equal(sanitizeHttpsUrl("javascript:alert(1)"), "");
});

test("PBKDF2 password hashing and verification work reliably", async () => {
  const hash = await hashPassword("UnitTestPass#2026");
  assert.ok(hash.startsWith("pbkdf2-sha256:100000:"));
  assert.equal(await verifyPassword("UnitTestPass#2026", hash), true);
  assert.equal(await verifyPassword("WrongPassword", hash), false);
});

test("full announcement lifecycle, delivery/read counts, edits, and security headers", async () => {
  const adminPwd = "TestOwnerPass!99";
  const env = createTestEnv(await hashPassword(adminPwd));

  // Health & static security headers
  const health = await req(env, "GET", "/health");
  assert.equal(health.status, 200);
  assert.equal(health.data.engine, "cloudflare-d1");
  assert.equal(health.data.authConfigured, true);

  const page = await req(env, "GET", "/");
  assert.equal(page.status, 200);
  assert.equal(page.headers.get("X-Frame-Options"), "DENY");
  assert.ok((page.headers.get("Content-Security-Policy") || "").includes("frame-ancestors 'none'"));

  // Unauthorized blocked
  const unauth = await req(env, "GET", "/api/v1/admin/announcements");
  assert.equal(unauth.status, 401);

  // Login succeeds
  const login = await req(env, "POST", "/api/v1/admin/login", { body: { password: adminPwd } });
  assert.equal(login.status, 200);
  const token = login.data.token;
  assert.ok(token);

  // Rate limit blocks after MAX_LOGIN_ATTEMPTS (3) from a different IP
  for (let i = 0; i < 3; i += 1) {
    const fail = await req(env, "POST", "/api/v1/admin/login", {
      body: { password: "bad" },
      ip: "198.51.100.77",
    });
    assert.equal(fail.status, 401);
  }
  const blocked = await req(env, "POST", "/api/v1/admin/login", {
    body: { password: adminPwd },
    ip: "198.51.100.77",
  });
  assert.equal(blocked.status, 429);

  // Reject javascript: actionUrl
  const badUrl = await req(env, "POST", "/api/v1/admin/announcements", {
    token,
    body: { title: "Bad", body: "Link", actionUrl: "javascript:alert(1)" },
  });
  assert.equal(badUrl.status, 400);

  // Create draft (hidden from public)
  const draft = await req(env, "POST", "/api/v1/admin/announcements", {
    token,
    body: {
      title: "<script>x()</script>Tangazo la Majaribio",
      body: "Habari <b>watumiaji</b> wa PD MESSAGES.",
      category: "FEATURE",
      priority: "HIGH",
      publishNow: false,
    },
  });
  assert.equal(draft.status, 201);
  assert.equal(draft.data.announcement.title, "Tangazo la Majaribio");
  assert.equal(draft.data.announcement.body, "Habari watumiaji wa PD MESSAGES.");
  const id = draft.data.announcement.id;

  const emptyPublic = await req(env, "GET", "/api/v1/announcements?deviceId=dev-1");
  assert.equal(emptyPublic.status, 200);
  assert.equal(emptyPublic.data.announcements.length, 0);

  // Publish & verify delivery + read receipt + edit history
  const pub = await req(env, "POST", `/api/v1/admin/announcements/${id}/publish`, { token });
  assert.equal(pub.status, 200);
  assert.equal(pub.data.announcement.status, "PUBLISHED");

  const synced = await req(env, "GET", "/api/v1/announcements?deviceId=dev-1");
  assert.equal(synced.status, 200);
  assert.equal(synced.data.announcements.length, 1);
  assert.equal(synced.data.channelProfile.displayName, "PD MESSAGES OFFICIAL");

  const read = await req(env, "POST", `/api/v1/announcements/${id}/read`, {
    body: { deviceId: "dev-1" },
  });
  assert.equal(read.status, 200);

  const edited = await req(env, "PUT", `/api/v1/admin/announcements/${id}`, {
    token,
    body: {
      title: "Tangazo Lililorekebishwa",
      body: "Maudhui mapya yamesasishwa.",
      publishNow: true,
    },
  });
  assert.equal(edited.status, 200);
  assert.equal(edited.data.announcement.deliveredCount, 1);
  assert.equal(edited.data.announcement.readCount, 1);
  assert.ok(edited.data.announcement.editHistory.length >= 2);

  // Logout revokes token
  const logout = await req(env, "POST", "/api/v1/admin/logout", { token });
  assert.equal(logout.status, 200);
  const afterLogout = await req(env, "GET", "/api/v1/admin/stats", { token });
  assert.equal(afterLogout.status, 401);
});

test("channel profile name & avatar upload validate magic bytes, HTTPS URL, and reset", async () => {
  const adminPwd = "AvatarTestPass#88";
  const env = createTestEnv(await hashPassword(adminPwd));
  const login = await req(env, "POST", "/api/v1/admin/login", { body: { password: adminPwd } });
  const token = login.data.token;

  // Reject non-HTTPS avatar URL
  const badAvatarUrl = await req(env, "PUT", "/api/v1/admin/profile", {
    token,
    body: { displayName: "PD News", avatarUrl: "http://evil.example/a.png" },
  });
  assert.equal(badAvatarUrl.status, 400);

  // Save custom display name + HTTPS URL
  const savedUrl = await req(env, "PUT", "/api/v1/admin/profile", {
    token,
    body: { displayName: "PD Official Channel", avatarUrl: "https://example.com/logo.png" },
  });
  assert.equal(savedUrl.status, 200);
  assert.equal(savedUrl.data.channelProfile.displayName, "PD Official Channel");
  assert.equal(savedUrl.data.channelProfile.avatarUrl, "https://example.com/logo.png");

  // Reject SVG masquerading as base64 image
  const svgBase64 = Buffer.from("<svg xmlns='http://www.w3.org/2000/svg'><script>alert(1)</script></svg>").toString("base64");
  const badSvg = await req(env, "POST", "/api/v1/admin/profile/avatar", {
    token,
    body: { imageBase64: `data:image/svg+xml;base64,${svgBase64}` },
  });
  assert.equal(badSvg.status, 400);

  // Accept valid PNG upload & serve raw bytes via /api/v1/channel/avatar
  const uploaded = await req(env, "POST", "/api/v1/admin/profile/avatar", {
    token,
    body: { imageBase64: `data:image/png;base64,${TINY_PNG_BASE64}` },
  });
  assert.equal(uploaded.status, 200);
  assert.ok(uploaded.data.channelProfile.avatarUrl.startsWith("/api/v1/channel/avatar?v="));

  const fetchedAvatar = await req(env, "GET", "/api/v1/channel/avatar");
  assert.equal(fetchedAvatar.status, 200);
  assert.equal(fetchedAvatar.headers.get("Content-Type"), "image/png");
  assert.equal(fetchedAvatar.headers.get("X-Content-Type-Options"), "nosniff");
  assert.ok(fetchedAvatar.data.byteLength > 0);

  // Delete/reset avatar -> 404
  const reset = await req(env, "DELETE", "/api/v1/admin/profile/avatar", { token });
  assert.equal(reset.status, 200);
  assert.equal(reset.data.channelProfile.avatarUrl, "");

  const afterReset = await req(env, "GET", "/api/v1/channel/avatar");
  assert.equal(afterReset.status, 404);
});

test("change-password revokes old session and issues new valid token", async () => {
  const initialPwd = "InitialOwnerPass1";
  const nextPwd = "UpdatedOwnerPass2";
  // Leave ADMIN_PASSWORD_HASH unset and test bootstrap -> change-password
  const env = createTestEnv("");

  const boot = await req(env, "POST", "/api/v1/admin/bootstrap", {
    body: { password: initialPwd },
  });
  assert.equal(boot.status, 200);
  const oldToken = boot.data.token;

  const changed = await req(env, "POST", "/api/v1/admin/change-password", {
    token: oldToken,
    body: { currentPassword: initialPwd, newPassword: nextPwd },
  });
  assert.equal(changed.status, 200);
  const newToken = changed.data.token;
  assert.ok(newToken && newToken !== oldToken);

  const oldCheck = await req(env, "GET", "/api/v1/admin/stats", { token: oldToken });
  assert.equal(oldCheck.status, 401);

  const newCheck = await req(env, "GET", "/api/v1/admin/stats", { token: newToken });
  assert.equal(newCheck.status, 200);

  // When ADMIN_PASSWORD_HASH secret is pinned in env, change-password returns 409 instead of silently reverting
  const pinnedEnv = createTestEnv(await hashPassword("PinnedOwnerPass#1"));
  const pinnedLogin = await req(pinnedEnv, "POST", "/api/v1/admin/login", {
    body: { password: "PinnedOwnerPass#1" },
  });
  const pinnedChange = await req(pinnedEnv, "POST", "/api/v1/admin/change-password", {
    token: pinnedLogin.data.token,
    body: { currentPassword: "PinnedOwnerPass#1", newPassword: "AttemptedNewPass#2" },
  });
  assert.equal(pinnedChange.status, 409);
});

test("validators accept safe client IDs and known reactions only", () => {
  assert.equal(validateClientId("pd_user_123456"), "pd_user_123456");
  assert.equal(validateClientId("short"), "");
  assert.equal(validateClientId("bad<script>id"), "");
  assert.equal(validateReaction("love"), "love");
  assert.equal(validateReaction("DISLIKE"), "dislike");
  assert.equal(validateReaction("none"), "");
  assert.equal(validateReaction(null), "");
  assert.equal(validateReaction("angry"), null);
});

test("feedback & reactions: add/change/remove, comment validation, duplicate guard, rate limit, and privacy", async () => {
  const adminPwd = "FeedbackOwnerPass!7";
  const env = createTestEnv(await hashPassword(adminPwd));
  env.MAX_FEEDBACK_PER_WINDOW = "5";
  const login = await req(env, "POST", "/api/v1/admin/login", { body: { password: adminPwd } });
  const token = login.data.token;

  // Publish an announcement with an update/download actionUrl to ensure preservation
  const annRes = await req(env, "POST", "/api/v1/admin/announcements", {
    token,
    body: {
      title: "PD MESSAGES v1.3.1",
      body: "New Christmas theme and animated emojis!",
      actionUrl: "https://github.com/philipo618/PD-MESSAGES-NEW/releases/latest",
      actionLabel: "Download Update",
      publishNow: true,
    },
  });
  assert.equal(annRes.status, 201);
  const annId = annRes.data.announcement.id;

  // Reject empty feedback submission
  const emptyFb = await req(env, "POST", "/api/v1/feedback", {
    body: { clientId: "pd_client_alpha_1", comment: "   ", reaction: null },
  });
  assert.equal(emptyFb.status, 400);

  // Reject excessively long feedback (> 1000 chars)
  const longFb = await req(env, "POST", "/api/v1/feedback", {
    body: { clientId: "pd_client_alpha_1", comment: "a".repeat(1001) },
  });
  assert.equal(longFb.status, 400);

  // Reject invalid reaction
  const badRx = await req(env, "POST", "/api/v1/feedback", {
    body: { clientId: "pd_client_alpha_1", reaction: "rocket" },
  });
  assert.equal(badRx.status, 400);

  // Submit reaction + written comment (HTML stripped!)
  const bothRes = await req(env, "POST", "/api/v1/feedback", {
    body: {
      clientId: "pd_client_alpha_1",
      authorLabel: "<b>Amina</b>",
      reaction: "love",
      comment: "<script>alert(1)</script>App nzuri sana!",
    },
  });
  assert.equal(bothRes.status, 201);
  assert.equal(bothRes.data.item.authorLabel, "Amina");
  assert.equal(bothRes.data.item.comment, "App nzuri sana!");
  assert.equal(bothRes.data.item.reaction, "love");
  assert.equal(bothRes.data.item.reactions.counts.love, 1);
  const fbBothId = bothRes.data.item.id;

  // Duplicate comment blocked within 60s
  const dupRes = await req(env, "POST", "/api/v1/feedback", {
    body: {
      clientId: "pd_client_alpha_1",
      reaction: "like",
      comment: "App nzuri sana!",
    },
  });
  assert.equal(dupRes.status, 409);

  // Written comment only
  const commentOnlyRes = await req(env, "POST", "/api/v1/feedback", {
    body: {
      clientId: "pd_client_beta_2",
      comment: "Ongeza dark mode zaidi.",
    },
  });
  assert.equal(commentOnlyRes.status, 201);
  assert.equal(commentOnlyRes.data.item.reaction, null);

  // Reaction-only feedback
  const rxOnlyRes = await req(env, "POST", "/api/v1/feedback", {
    body: {
      clientId: "pd_client_gamma_3",
      reaction: "dislike",
    },
  });
  assert.equal(rxOnlyRes.status, 201);
  assert.equal(rxOnlyRes.data.item.comment, "");
  assert.equal(rxOnlyRes.data.item.reaction, "dislike");

  // React to published announcement: add -> change -> verify counts -> remove
  const addAnnRx = await req(env, "POST", "/api/v1/reactions", {
    body: { targetType: "announcement", targetId: annId, clientId: "pd_client_alpha_1", reaction: "like" },
  });
  assert.equal(addAnnRx.status, 200);
  assert.equal(addAnnRx.data.reactions.counts.like, 1);
  assert.equal(addAnnRx.data.reactions.myReaction, "like");

  const changeAnnRx = await req(env, "POST", "/api/v1/reactions", {
    body: { targetType: "announcement", targetId: annId, clientId: "pd_client_alpha_1", reaction: "wow" },
  });
  assert.equal(changeAnnRx.status, 200);
  assert.equal(changeAnnRx.data.reactions.counts.like, 0);
  assert.equal(changeAnnRx.data.reactions.counts.wow, 1);
  assert.equal(changeAnnRx.data.reactions.myReaction, "wow");

  // Verify public announcement preserves actionUrl & carries reaction summary
  const pubAnn = await req(env, "GET", "/api/v1/announcements?clientId=pd_client_alpha_1");
  assert.equal(pubAnn.status, 200);
  assert.equal(
    pubAnn.data.announcements[0].actionUrl,
    "https://github.com/philipo618/PD-MESSAGES-NEW/releases/latest"
  );
  assert.equal(pubAnn.data.announcements[0].reactions.counts.wow, 1);
  assert.equal(pubAnn.data.announcements[0].reactions.myReaction, "wow");

  // Other user sees count but NOT myReaction
  const otherPubAnn = await req(env, "GET", "/api/v1/announcements?clientId=pd_other_user_99");
  assert.equal(otherPubAnn.data.announcements[0].reactions.counts.wow, 1);
  assert.equal(otherPubAnn.data.announcements[0].reactions.myReaction, null);

  // Remove reaction via DELETE
  const delAnnRx = await req(env, "DELETE", "/api/v1/reactions", {
    body: { targetType: "announcement", targetId: annId, clientId: "pd_client_alpha_1" },
  });
  assert.equal(delAnnRx.status, 200);
  assert.equal(delAnnRx.data.reactions.total, 0);
  assert.equal(delAnnRx.data.reactions.myReaction, null);

  // React to another user's feedback item
  const fbRx = await req(env, "POST", "/api/v1/reactions", {
    body: { targetType: "feedback", targetId: fbBothId, clientId: "pd_client_beta_2", reaction: "funny" },
  });
  assert.equal(fbRx.status, 200);
  assert.equal(fbRx.data.reactions.counts.love, 1);
  assert.equal(fbRx.data.reactions.counts.funny, 1);
  assert.equal(fbRx.data.reactions.total, 2);

  // Public feedback endpoint separates written comments & leaks no private/admin fields
  const publicFb = await req(env, "GET", "/api/v1/feedback?clientId=pd_client_beta_2");
  assert.equal(publicFb.status, 200);
  assert.equal(publicFb.data.items.length, 2); // reaction-only excluded from written comments list
  assert.equal(publicFb.data.reactionOnlyCounts.dislike, 1);
  assert.equal(publicFb.data.summary.totalComments, 2);
  assert.equal(publicFb.data.summary.totalReactionOnly, 1);
  assert.equal(publicFb.data.summary.sentiment.positive, 2); // love + funny
  assert.equal(publicFb.data.summary.sentiment.negative, 1); // dislike
  for (const item of publicFb.data.items) {
    assert.equal("client_id" in item, false);
    assert.equal("clientId" in item, false);
    assert.equal("isReviewed" in item, false);
    assert.equal("ip" in item, false);
  }

  // Rate limit blocks after MAX_FEEDBACK_PER_WINDOW (5)
  const ipSpam = "198.51.100.222";
  for (let i = 0; i < 5; i += 1) {
    const ok = await req(env, "POST", "/api/v1/feedback", {
      ip: ipSpam,
      body: { clientId: `pd_spammer_${i}_x`, comment: `Unique message ${i}` },
    });
    assert.equal(ok.status, 201);
  }
  const rateLimited = await req(env, "POST", "/api/v1/feedback", {
    ip: ipSpam,
    body: { clientId: "pd_spammer_9_x", comment: "One too many" },
  });
  assert.equal(rateLimited.status, 429);
});

test("admin feedback management enforces auth, filters, searches, sorts, reviews, and cascades delete", async () => {
  const adminPwd = "AdminModPass#42";
  const env = createTestEnv(await hashPassword(adminPwd));

  // Unauthenticated blocked
  const unauth = await req(env, "GET", "/api/v1/admin/feedback");
  assert.equal(unauth.status, 401);

  const login = await req(env, "POST", "/api/v1/admin/login", { body: { password: adminPwd } });
  const token = login.data.token;

  const fb1 = await req(env, "POST", "/api/v1/feedback", {
    body: { clientId: "pd_mod_user_1", authorLabel: "Juma", reaction: "love", comment: "Mandhari ya Krismasi ni mazuri" },
  });
  const fb2 = await req(env, "POST", "/api/v1/feedback", {
    body: { clientId: "pd_mod_user_2", authorLabel: "Neema", reaction: "sad", comment: "Notification inachelewa" },
  });
  await req(env, "POST", "/api/v1/feedback", {
    body: { clientId: "pd_mod_user_3", authorLabel: "Salim", comment: "Tafadhali ongeza backup" },
  });
  const fb1Id = fb1.data.item.id;
  const fb2Id = fb2.data.item.id;

  // Filter by reaction
  const loveOnly = await req(env, "GET", "/api/v1/admin/feedback?reaction=love", { token });
  assert.equal(loveOnly.status, 200);
  assert.equal(loveOnly.data.items.length, 1);
  assert.equal(loveOnly.data.items[0].id, fb1Id);
  assert.equal(loveOnly.data.stats.sentiment.positive, 1);
  assert.equal(loveOnly.data.stats.sentiment.negative, 1);

  // Filter comment_only
  const commentsOnly = await req(env, "GET", "/api/v1/admin/feedback?reaction=comment_only", { token });
  assert.equal(commentsOnly.data.items.length, 1);
  assert.equal(commentsOnly.data.items[0].authorLabel, "Salim");

  // Search query
  const search = await req(env, "GET", "/api/v1/admin/feedback?q=notification", { token });
  assert.equal(search.data.items.length, 1);
  assert.equal(search.data.items[0].id, fb2Id);

  // Mark reviewed -> filter by reviewed & pending
  const reviewRes = await req(env, "POST", `/api/v1/admin/feedback/${fb1Id}/review`, {
    token,
    body: { reviewed: true },
  });
  assert.equal(reviewRes.status, 200);
  assert.equal(reviewRes.data.isReviewed, true);

  const reviewedList = await req(env, "GET", "/api/v1/admin/feedback?status=reviewed", { token });
  assert.equal(reviewedList.data.items.length, 1);
  assert.equal(reviewedList.data.stats.reviewedCount, 1);
  assert.equal(reviewedList.data.stats.pendingCount, 2);

  // Unreview
  const unreviewRes = await req(env, "POST", `/api/v1/admin/feedback/${fb1Id}/review`, {
    token,
    body: { reviewed: false },
  });
  assert.equal(unreviewRes.data.isReviewed, false);

  // Delete cascades to reactions
  const delRes = await req(env, "DELETE", `/api/v1/admin/feedback/${fb2Id}`, { token });
  assert.equal(delRes.status, 200);
  const afterDel = await req(env, "GET", "/api/v1/admin/feedback", { token });
  assert.equal(afterDel.data.items.length, 2);
  assert.equal(afterDel.data.stats.sentiment.negative, 0);
});

test("static frontend preserves Admin Center, includes TOA MAONI YAKO, and obeys strict CSP", () => {
  const html = readFileSync(join(__dirname, "public/index.html"), "utf8");
  const js = readFileSync(join(__dirname, "public/app.js"), "utf8");

  assert.ok(html.includes("TOA MAONI YAKO"), "Missing TOA MAONI YAKO button");
  assert.ok(html.includes('id="latestUpdateLink"'), "Missing preserved update/download button");
  assert.ok(html.includes('id="loginForm"'), "Missing preserved admin loginForm");
  assert.ok(html.includes('id="composerForm"'), "Missing preserved announcement composerForm");
  assert.ok(html.includes('id="adminFeedbackPanel"'), "Missing admin feedback management panel");

  assert.equal(/\.innerHTML\b/.test(js), false, "app.js must not assign or read .innerHTML");
  assert.equal(/\.outerHTML\b/.test(js), false, "app.js must not assign or read .outerHTML");
  assert.equal(/\binsertAdjacentHTML\b/.test(js), false, "app.js must not call insertAdjacentHTML");
  assert.equal(/\.style\./.test(js), false, "app.js must not mutate inline styles under strict CSP");
  assert.equal(/\sstyle="/i.test(html), false, "index.html must not contain inline style attributes");
  assert.equal(/<script[^>]*>[\s\S]+?<\/script>/i.test(html), false, "index.html must not contain inline scripts");
});

