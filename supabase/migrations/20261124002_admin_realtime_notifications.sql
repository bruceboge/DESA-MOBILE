-- Additive migration for Admin Portal real-time notification acknowledgments and Supabase Realtime streaming.
-- Preserves all existing tables, triggers, and RLS policies.

create table if not exists public.portal_admin_notification_reads (
  notification_id text primary key check (char_length(notification_id) between 3 and 240),
  actor_email text,
  read_at timestamptz not null default now()
);

create index if not exists portal_admin_notification_reads_read_at_idx
  on public.portal_admin_notification_reads (read_at desc);

alter table public.portal_admin_notification_reads enable row level security;
revoke all on public.portal_admin_notification_reads from public, anon, authenticated;
grant select, insert, update, delete on public.portal_admin_notification_reads to service_role;

-- Ensure portal_records emits Postgres Realtime events when running against hosted Supabase.
do $$
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    begin
      alter publication supabase_realtime add table public.portal_records;
    exception
      when duplicate_object then
        null;
    end;
  end if;
end $$;
