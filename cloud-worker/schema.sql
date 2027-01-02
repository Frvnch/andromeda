-- Andromeda Cloud D1 Schema
-- Enforces strict one-time-only invite codes and encrypted per-user cloud sync.

CREATE TABLE IF NOT EXISTS app_vault (
    key TEXT PRIMARY KEY,
    encrypted_value TEXT NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY,
    username TEXT NOT NULL UNIQUE COLLATE NOCASE,
    avatar_id TEXT,
    avatar_color TEXT NOT NULL DEFAULT '#8AB4F8',
    avatar_image_url TEXT,
    role TEXT NOT NULL DEFAULT 'viewer',            -- 'admin' | 'viewer'
    status TEXT NOT NULL DEFAULT 'active',          -- 'active' | 'revoked'
    profile_state_json TEXT NOT NULL DEFAULT '{}',  -- PlayerSettings, WatchProgress, custom sources, SimklProfileConfig
    encrypted_secrets_json TEXT NOT NULL DEFAULT '',-- AES-256-GCM encrypted Simkl clientId & OAuth tokens
    last_code_generated_at INTEGER,                 -- epoch ms when the most recent invite code was created
    last_redeemed_at INTEGER,                       -- epoch ms when the user last redeemed an invite code
    last_synced_at INTEGER,                         -- epoch ms when profile state was last saved to cloud
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS invite_codes (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    code_hash TEXT NOT NULL UNIQUE,                 -- SHA-256 hex of normalized code (ANDRXXXXXXXX)
    code_display TEXT NOT NULL,                     -- Plaintext shown to Admin ONLY while unused; masked on use
    code_type TEXT NOT NULL DEFAULT 'initial',      -- 'initial' | 'relogin'
    created_at INTEGER NOT NULL,
    used_at INTEGER,                                -- NULL until atomically redeemed once
    revoked_at INTEGER                              -- Non-NULL if superseded or user revoked
);

CREATE INDEX IF NOT EXISTS idx_invite_codes_user_created
    ON invite_codes(user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS sessions (
    token_hash TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    role TEXT NOT NULL DEFAULT 'viewer',            -- 'admin' | 'viewer'
    device_name TEXT NOT NULL DEFAULT '',
    created_at INTEGER NOT NULL,
    last_seen_at INTEGER NOT NULL,
    revoked_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_sessions_user
    ON sessions(user_id);

-- Spam-protected viewer code requests (approved via Admin panel or 1-tap phone notification link)
CREATE TABLE IF NOT EXISTS code_requests (
    id TEXT PRIMARY KEY,
    requester_name TEXT NOT NULL,
    request_type TEXT NOT NULL DEFAULT 'new',       -- 'new' | 'returning'
    note TEXT NOT NULL DEFAULT '',
    device_name TEXT NOT NULL DEFAULT '',
    ip_hash TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'pending',         -- 'pending' | 'approved' | 'declined'
    action_token_hash TEXT UNIQUE,                  -- SHA-256 of 256-bit single-use mobile approval token
    resolved_user_id TEXT,
    generated_code_masked TEXT,
    created_at INTEGER NOT NULL,
    resolved_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_code_requests_status_created
    ON code_requests(status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_code_requests_ip_created
    ON code_requests(ip_hash, created_at DESC);

-- Native iOS/Android Web Push subscriptions for Admin phones (zero 3rd-party relays, 100% free)
CREATE TABLE IF NOT EXISTS push_subscriptions (
    id TEXT PRIMARY KEY,
    endpoint TEXT NOT NULL UNIQUE,
    p256dh TEXT NOT NULL,
    auth TEXT NOT NULL,
    device_label TEXT NOT NULL DEFAULT 'Admin Phone',
    created_at INTEGER NOT NULL,
    last_used_at INTEGER
);

-- Admin-configured Live Sports Stremio Add-ons (globally available to viewers with Live Sports enabled)
CREATE TABLE IF NOT EXISTS sports_addons (
    id TEXT PRIMARY KEY,
    manifest_url TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL,
    version TEXT NOT NULL DEFAULT '',
    icon_url TEXT,
    description TEXT NOT NULL DEFAULT '',
    capabilities_json TEXT NOT NULL DEFAULT '{}',
    enabled INTEGER NOT NULL DEFAULT 1,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

-- Global runtime configuration (e.g. stream_routing_mode = 'direct' | 'proxied', imdb_ratings_last_sync)
CREATE TABLE IF NOT EXISTS app_settings (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL,
    updated_at INTEGER NOT NULL
);

-- Daily IMDb non-commercial ratings dataset (title.ratings.tsv.gz) indexed by tconst
CREATE TABLE IF NOT EXISTS imdb_ratings (
    tconst TEXT PRIMARY KEY,
    rating REAL NOT NULL,
    votes INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

-- User Feedback & Problem Reports (submitted from Android TV, macOS, Windows; managed by Admins)
CREATE TABLE IF NOT EXISTS feedback_reports (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    username TEXT NOT NULL DEFAULT '',
    profile_name TEXT NOT NULL DEFAULT '',
    category TEXT NOT NULL DEFAULT 'other',       -- 'bug' | 'playback' | 'live_sports' | 'feature' | 'other'
    subject TEXT NOT NULL DEFAULT '',
    message TEXT NOT NULL,
    platform TEXT NOT NULL DEFAULT 'android-tv',  -- 'android-tv' | 'macos' | 'windows'
    app_version TEXT NOT NULL DEFAULT '',
    app_language TEXT NOT NULL DEFAULT 'en',
    status TEXT NOT NULL DEFAULT 'open',          -- 'open' | 'in_progress' | 'resolved'
    is_read INTEGER NOT NULL DEFAULT 0,           -- 0 | 1
    admin_note TEXT NOT NULL DEFAULT '',
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_feedback_reports_created
    ON feedback_reports(created_at DESC);

CREATE INDEX IF NOT EXISTS idx_feedback_reports_status_read
    ON feedback_reports(status, is_read, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_feedback_reports_user_created
    ON feedback_reports(user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS hidden_catalog_titles (
    id TEXT PRIMARY KEY,
    tmdb_id TEXT NOT NULL DEFAULT '',
    imdb_id TEXT NOT NULL DEFAULT '',
    title TEXT NOT NULL DEFAULT '',
    media_type TEXT NOT NULL DEFAULT '',
    reason TEXT NOT NULL DEFAULT '',
    created_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_hidden_catalog_titles_created
    ON hidden_catalog_titles(created_at DESC);

-- Daily Cloudflare Worker request counter (batched atomic upserts for free-tier safety)
CREATE TABLE IF NOT EXISTS worker_daily_usage (
    day_utc TEXT PRIMARY KEY,
    request_count INTEGER NOT NULL DEFAULT 0,
    updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS cam_badge_overrides (
    id TEXT PRIMARY KEY,
    tmdb_id TEXT NOT NULL DEFAULT '',
    imdb_id TEXT NOT NULL DEFAULT '',
    title TEXT NOT NULL DEFAULT '',
    media_type TEXT NOT NULL DEFAULT 'movie',
    preferred_server TEXT NOT NULL DEFAULT '',
    note TEXT NOT NULL DEFAULT '',
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_cam_badge_overrides_updated
    ON cam_badge_overrides(updated_at DESC);

CREATE TABLE IF NOT EXISTS title_corner_notifications (
    id TEXT PRIMARY KEY,
    tmdb_id TEXT NOT NULL DEFAULT '',
    imdb_id TEXT NOT NULL DEFAULT '',
    title TEXT NOT NULL DEFAULT '',
    media_type TEXT NOT NULL DEFAULT 'movie',
    poster_url TEXT NOT NULL DEFAULT '',
    year INTEGER,
    headline TEXT NOT NULL,
    message TEXT NOT NULL DEFAULT '',
    linked_server TEXT NOT NULL DEFAULT '',
    trigger_mode TEXT NOT NULL DEFAULT 'both',
    duration_ms INTEGER NOT NULL DEFAULT 5000,
    expires_at INTEGER,
    active INTEGER NOT NULL DEFAULT 1,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_title_corner_notifications_active_created
    ON title_corner_notifications(active, created_at DESC);
