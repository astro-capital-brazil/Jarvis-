-- Additive non-destructive Supabase schema extension for JARVIS Advanced Intelligence & Autonomous Upgrade
-- Preserves all existing tables, rows, and policies.

create table if not exists public.jarvis_missions (
    id text primary key,
    user_id text not null default 'offline_boss',
    dedup_key text not null,
    title text not null,
    goal text not null,
    priority text not null default 'NORMAL',
    status text not null default 'QUEUED',
    progress_percent integer not null default 0,
    stall_reason text not null default '',
    subtasks_json jsonb not null default '[]'::jsonb,
    scheduled_at_millis bigint not null,
    deadline_at_millis bigint,
    updated_at_millis bigint not null
);

create index if not exists idx_jarvis_missions_user_status
    on public.jarvis_missions (user_id, status);

create table if not exists public.jarvis_academic_assignments (
    id text primary key,
    user_id text not null default 'offline_boss',
    signature text not null,
    course_code text not null,
    title text not null,
    deadline_label text not null,
    questions_json jsonb not null default '[]'::jsonb,
    solution_notes text not null default '',
    source_channel text not null default 'screen',
    solved boolean not null default false,
    detected_at_millis bigint not null
);

create table if not exists public.jarvis_prediction_logs (
    id text primary key,
    user_id text not null default 'offline_boss',
    domain text not null,
    forecast_headline text not null,
    likelihood_percent integer not null,
    uncertainty_caveat text not null,
    preventive_action text not null,
    generated_at_millis bigint not null
);
