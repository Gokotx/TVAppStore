PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS schema_migrations (
    version INTEGER PRIMARY KEY,
    applied_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS sources (
    id TEXT PRIMARY KEY,
    type TEXT NOT NULL,
    base_url TEXT NOT NULL,
    trust_level TEXT NOT NULL,
    enabled INTEGER NOT NULL DEFAULT 1,
    etag TEXT,
    last_modified TEXT,
    last_success_at TEXT,
    last_error TEXT,
    timeout_count INTEGER NOT NULL DEFAULT 0,
    updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS search_cursors (
    source_type TEXT NOT NULL,
    query TEXT NOT NULL,
    cursor TEXT,
    last_run_at TEXT,
    total_discovered INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (source_type, query)
);

CREATE TABLE IF NOT EXISTS candidates (
    id TEXT PRIMARY KEY,
    source_type TEXT NOT NULL,
    source_id TEXT NOT NULL,
    repo_full_name TEXT,
    package_name TEXT,
    url TEXT NOT NULL,
    qualification_status TEXT NOT NULL DEFAULT 'pending',
    qualification_reason TEXT,
    raw_metadata_json TEXT,
    discovered_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    UNIQUE (source_type, source_id)
);

CREATE INDEX IF NOT EXISTS idx_candidates_status ON candidates(qualification_status);
CREATE INDEX IF NOT EXISTS idx_candidates_pkg ON candidates(package_name);

CREATE TABLE IF NOT EXISTS apps (
    id TEXT PRIMARY KEY,
    package_name TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL,
    name_en TEXT,
    summary TEXT NOT NULL DEFAULT '',
    description TEXT NOT NULL DEFAULT '',
    developer TEXT,
    website TEXT,
    repository TEXT,
    license TEXT,
    pinyin TEXT NOT NULL DEFAULT '',
    pinyin_initials TEXT NOT NULL DEFAULT '',
    stars INTEGER,
    forks INTEGER,
    watchers INTEGER,
    open_issues INTEGER,
    compat_level TEXT NOT NULL DEFAULT 'T4',
    compat_score INTEGER NOT NULL DEFAULT 0,
    compat_confidence REAL NOT NULL DEFAULT 0.0,
    compat_summary TEXT,
    verified_on_device INTEGER NOT NULL DEFAULT 0,
    icon_url TEXT,
    tile_url TEXT,
    banner_url TEXT,
    hero_url TEXT,
    featured INTEGER NOT NULL DEFAULT 0,
    review_status TEXT NOT NULL DEFAULT 'pending',
    updated_at TEXT,
    created_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_apps_compat ON apps(compat_level, compat_score DESC);
CREATE INDEX IF NOT EXISTS idx_apps_review ON apps(review_status);
CREATE INDEX IF NOT EXISTS idx_apps_featured ON apps(featured);

CREATE TABLE IF NOT EXISTS app_sources (
    app_id TEXT NOT NULL,
    source_type TEXT NOT NULL,
    source_id TEXT NOT NULL,
    url TEXT NOT NULL,
    repo_full_name TEXT,
    trust_level TEXT NOT NULL,
    last_fetched_at TEXT,
    PRIMARY KEY (app_id, source_type, source_id),
    FOREIGN KEY (app_id) REFERENCES apps(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS categories (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    name_en TEXT NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS app_categories (
    app_id TEXT NOT NULL,
    category_id TEXT NOT NULL,
    confidence REAL NOT NULL DEFAULT 0.0,
    is_primary INTEGER NOT NULL DEFAULT 0,
    source TEXT NOT NULL DEFAULT 'rule',
    PRIMARY KEY (app_id, category_id),
    FOREIGN KEY (app_id) REFERENCES apps(id) ON DELETE CASCADE,
    FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS tags (
    name TEXT PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS app_tags (
    app_id TEXT NOT NULL,
    tag_name TEXT NOT NULL,
    PRIMARY KEY (app_id, tag_name),
    FOREIGN KEY (app_id) REFERENCES apps(id) ON DELETE CASCADE,
    FOREIGN KEY (tag_name) REFERENCES tags(name) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS releases (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    app_id TEXT NOT NULL,
    version_name TEXT NOT NULL,
    version_code INTEGER,
    published_at TEXT,
    changelog TEXT,
    prerelease INTEGER NOT NULL DEFAULT 0,
    release_url TEXT,
    UNIQUE (app_id, version_name),
    FOREIGN KEY (app_id) REFERENCES apps(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS apk_assets (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    release_id INTEGER NOT NULL,
    url TEXT NOT NULL,
    file_name TEXT NOT NULL,
    size_bytes INTEGER,
    abis_json TEXT NOT NULL DEFAULT '[]',
    min_sdk INTEGER,
    target_sdk INTEGER,
    sha256 TEXT,
    local_sha256 TEXT,
    signing_cert_sha256 TEXT,
    is_split_apk INTEGER NOT NULL DEFAULT 0,
    has_tv_banner INTEGER,
    source_type TEXT NOT NULL,
    UNIQUE (release_id, url),
    FOREIGN KEY (release_id) REFERENCES releases(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS screenshots (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    app_id TEXT NOT NULL,
    url TEXT NOT NULL,
    source TEXT,
    license TEXT,
    width INTEGER,
    height INTEGER,
    sort_order INTEGER NOT NULL DEFAULT 0,
    FOREIGN KEY (app_id) REFERENCES apps(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS compatibility_evidence (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    app_id TEXT NOT NULL,
    kind TEXT NOT NULL CHECK (kind IN ('positive', 'negative', 'unknown', 'blocking')),
    code TEXT,
    content TEXT NOT NULL,
    source TEXT NOT NULL,
    method TEXT NOT NULL,
    confidence REAL NOT NULL DEFAULT 0.0,
    detected_at TEXT NOT NULL,
    FOREIGN KEY (app_id) REFERENCES apps(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_evidence_app ON compatibility_evidence(app_id, kind);

CREATE TABLE IF NOT EXISTS review_decisions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    app_id TEXT NOT NULL,
    decision TEXT NOT NULL CHECK (decision IN ('pending', 'approved', 'rejected', 'deferred')),
    reviewer TEXT,
    note TEXT,
    overrides_json TEXT,
    decided_at TEXT NOT NULL,
    FOREIGN KEY (app_id) REFERENCES apps(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS catalog_meta (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL,
    updated_at TEXT NOT NULL
);

CREATE VIRTUAL TABLE IF NOT EXISTS apps_fts USING fts5(
    app_id UNINDEXED,
    name,
    name_en,
    pinyin,
    pinyin_initials,
    package_name,
    developer,
    summary,
    tags
);