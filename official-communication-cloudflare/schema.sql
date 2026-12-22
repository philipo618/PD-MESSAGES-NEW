-- PD MESSAGES OFFICIAL — Cloudflare D1 (SQLite) Schema
-- Permanent free storage for announcements, stats, settings, avatar image, sessions, and rate limits.

CREATE TABLE IF NOT EXISTS settings (
  key TEXT PRIMARY KEY,
  value TEXT NOT NULL,
  updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS channel_avatar_blob (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  mime TEXT NOT NULL,
  data_base64 TEXT NOT NULL,
  updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS announcements (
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
);

CREATE INDEX IF NOT EXISTS idx_announcements_status_pub
  ON announcements (status, is_pinned, published_at);

CREATE INDEX IF NOT EXISTS idx_announcements_updated
  ON announcements (updated_at);

CREATE TABLE IF NOT EXISTS deliveries (
  announcement_id TEXT NOT NULL,
  device_id TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  PRIMARY KEY (announcement_id, device_id)
);

CREATE TABLE IF NOT EXISTS read_receipts (
  announcement_id TEXT NOT NULL,
  device_id TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  PRIMARY KEY (announcement_id, device_id)
);

CREATE TABLE IF NOT EXISTS admin_sessions (
  token_hash TEXT PRIMARY KEY,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS login_attempts (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  ip TEXT NOT NULL,
  attempted_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_login_attempts_ip_time
  ON login_attempts (ip, attempted_at);

-- Additive Feedback & Reactions System tables (Migration 0002)
CREATE TABLE IF NOT EXISTS feedback_items (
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
);

CREATE INDEX IF NOT EXISTS idx_feedback_created
  ON feedback_items (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_feedback_reaction
  ON feedback_items (reaction_type);

CREATE INDEX IF NOT EXISTS idx_feedback_reviewed
  ON feedback_items (is_reviewed);

CREATE TABLE IF NOT EXISTS reactions (
  target_type TEXT NOT NULL,
  target_id TEXT NOT NULL,
  client_id TEXT NOT NULL,
  reaction_type TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  PRIMARY KEY (target_type, target_id, client_id)
);

CREATE INDEX IF NOT EXISTS idx_reactions_target
  ON reactions (target_type, target_id);

CREATE TABLE IF NOT EXISTS feedback_rate_limits (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  ip TEXT NOT NULL,
  action TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_feedback_rate_ip_time
  ON feedback_rate_limits (ip, action, created_at);

