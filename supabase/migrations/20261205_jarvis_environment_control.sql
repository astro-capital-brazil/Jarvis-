-- Additive schema for JARVIS Personal Intelligence & Environment Control Upgrade
-- Preserves all existing tables, triggers, and policies.

CREATE TABLE IF NOT EXISTS jarvis_device_bridges (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    device_id TEXT NOT NULL,
    device_name TEXT NOT NULL,
    platform TEXT NOT NULL DEFAULT 'ANDROID',
    status TEXT NOT NULL DEFAULT 'ONLINE',
    battery_percent INT DEFAULT 100,
    last_seen_millis BIGINT NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS jarvis_cross_device_commands (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    source_device TEXT NOT NULL,
    target_device TEXT NOT NULL,
    action_command TEXT NOT NULL,
    payload_json TEXT DEFAULT '{}',
    signature_hex TEXT DEFAULT '',
    status TEXT NOT NULL DEFAULT 'PENDING',
    created_at_millis BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS jarvis_saved_locations (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    label TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'CUSTOM',
    address_or_query TEXT NOT NULL,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    updated_at_millis BIGINT NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_jarvis_cross_device_user_status
    ON jarvis_cross_device_commands (user_id, status, created_at_millis DESC);

DO $$
DECLARE tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'jarvis_device_bridges','jarvis_cross_device_commands','jarvis_saved_locations'
    ] LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY;', tbl);
        EXECUTE format('DROP POLICY IF EXISTS "jarvis_client_access" ON %I;', tbl);
        EXECUTE format(
            'CREATE POLICY "jarvis_client_access" ON %I FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);',
            tbl
        );
    END LOOP;
END $$;
