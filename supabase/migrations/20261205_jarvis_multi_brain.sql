-- JARVIS Multi-Brain & 8-Helper-Agent Supabase Schema Migration
-- Safe & non-destructive: preserves all existing tables and adds task, log, diagnostic, and changelog persistence.

CREATE TABLE IF NOT EXISTS agent_tasks (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    title TEXT NOT NULL,
    goal TEXT NOT NULL,
    state TEXT NOT NULL DEFAULT 'PENDING',
    assigned_agents TEXT DEFAULT '',
    brains_used TEXT DEFAULT '',
    progress_percent INT DEFAULT 0,
    result_summary TEXT DEFAULT '',
    error_note TEXT DEFAULT '',
    created_at_millis BIGINT NOT NULL,
    updated_at_millis BIGINT NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS task_execution_logs (
    id TEXT PRIMARY KEY,
    task_id TEXT,
    user_id TEXT NOT NULL,
    agent_role TEXT NOT NULL,
    brain_used TEXT DEFAULT '',
    event_type TEXT NOT NULL,
    detail TEXT NOT NULL,
    success BOOLEAN DEFAULT TRUE,
    latency_ms BIGINT DEFAULT 0,
    timestamp_millis BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS system_diagnostics (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    brain_id TEXT NOT NULL,
    status TEXT NOT NULL,
    detail TEXT DEFAULT '',
    latency_ms BIGINT DEFAULT 0,
    checked_at_millis BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS system_updates_changelog (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    version_name TEXT NOT NULL,
    component TEXT NOT NULL,
    change_summary TEXT NOT NULL,
    compatibility_status TEXT DEFAULT 'COMPATIBLE',
    rollback_reference TEXT DEFAULT '',
    approved_by_user BOOLEAN DEFAULT FALSE,
    applied_at_millis BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

DO $$
DECLARE tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'agent_tasks','task_execution_logs','system_diagnostics','system_updates_changelog'
    ] LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY;', tbl);
        EXECUTE format('DROP POLICY IF EXISTS "jarvis_client_access" ON %I;', tbl);
        EXECUTE format(
            'CREATE POLICY "jarvis_client_access" ON %I FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);',
            tbl
        );
    END LOOP;
END $$;
