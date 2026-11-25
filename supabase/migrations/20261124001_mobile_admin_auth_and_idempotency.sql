-- Additive migration for native Android Admin API support.
-- Preserves all existing web session, roll-call, and portal_records behavior.

alter table public.portal_admin_sessions
  add column if not exists client_type text not null default 'web'
    check (client_type in ('web', 'android')),
  add column if not exists refresh_token_hash text,
  add column if not exists session_family_id uuid,
  add column if not exists device_label text,
  add column if not exists rotated_at timestamptz;

alter table public.portal_admin_sessions
  drop constraint if exists portal_admin_sessions_refresh_hash_check;

alter table public.portal_admin_sessions
  add constraint portal_admin_sessions_refresh_hash_check
  check (refresh_token_hash is null or refresh_token_hash ~ '^[0-9a-f]{64}$');

create unique index if not exists portal_admin_sessions_refresh_hash_idx
  on public.portal_admin_sessions (refresh_token_hash)
  where refresh_token_hash is not null;

create index if not exists portal_admin_sessions_family_idx
  on public.portal_admin_sessions (session_family_id)
  where session_family_id is not null;

create index if not exists portal_admin_sessions_user_active_idx
  on public.portal_admin_sessions (auth_user_id, revoked_at)
  where revoked_at is null;

create table if not exists public.portal_mobile_idempotency (
  idempotency_key text not null,
  actor_user_id uuid not null,
  endpoint text not null,
  request_hash text not null check (request_hash ~ '^[0-9a-f]{64}$'),
  status_code integer not null check (status_code between 200 and 599),
  response_body jsonb not null,
  created_at timestamptz not null default now(),
  primary key (actor_user_id, endpoint, idempotency_key)
);

create index if not exists portal_mobile_idempotency_created_idx
  on public.portal_mobile_idempotency (created_at);

alter table public.portal_mobile_idempotency enable row level security;
revoke all on public.portal_mobile_idempotency from public, anon, authenticated;
grant select, insert, update, delete on public.portal_mobile_idempotency to service_role;
