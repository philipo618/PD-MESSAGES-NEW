-- PD MESSAGES OFFICIAL — Additive D1 Migration 0002: Feedback & Reactions System
-- Safe to run on an existing production D1 database.
-- Does NOT drop, alter, or overwrite any existing tables or records.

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
