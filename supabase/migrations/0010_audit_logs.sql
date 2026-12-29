-- Skylark Operations: Phase 1 Immutable Audit Logs (NIYAM Slide 14)

begin;

create table if not exists public.audit_logs (
  id uuid primary key default gen_random_uuid(),
  actor_id uuid references auth.users (id) on delete set null,
  actor_name text not null default 'System',
  action text not null check (action in ('CREATE', 'UPDATE', 'DELETE')),
  entity_table text not null,
  entity_id text not null,
  old_data jsonb,
  new_data jsonb,
  created_at timestamptz not null default now()
);

create index if not exists idx_audit_logs_created_at on public.audit_logs (created_at desc);
create index if not exists idx_audit_logs_entity on public.audit_logs (entity_table, created_at desc);
create index if not exists idx_audit_logs_actor on public.audit_logs (actor_id, created_at desc);

alter table public.audit_logs enable row level security;

-- Read-only for admins or users granted audit_logs.view; immutable for all clients.
create policy "audit_logs_select"
  on public.audit_logs for select
  using (public.is_admin() or public.has_module_perm('audit_logs', 'view'));

create or replace function public.log_audit_event()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor_id uuid := auth.uid();
  v_actor_name text := 'System';
  v_action text;
  v_old jsonb := null;
  v_new jsonb := null;
  v_entity_id text;
begin
  if v_actor_id is not null then
    select coalesce(display_name, email, 'User')
    into v_actor_name
    from public.profiles
    where id = v_actor_id;
    v_actor_name := coalesce(v_actor_name, 'User');
  end if;

  if tg_op = 'INSERT' then
    v_action := 'CREATE';
    v_new := to_jsonb(new) - 'fcm_token' - 'paired_password_once';
    v_entity_id := coalesce(v_new->>'id', v_new->>'code', '');
  elsif tg_op = 'UPDATE' then
    v_action := 'UPDATE';
    v_old := to_jsonb(old) - 'fcm_token' - 'paired_password_once';
    v_new := to_jsonb(new) - 'fcm_token' - 'paired_password_once';
    v_entity_id := coalesce(v_new->>'id', v_new->>'code', '');
  elsif tg_op = 'DELETE' then
    v_action := 'DELETE';
    v_old := to_jsonb(old) - 'fcm_token' - 'paired_password_once';
    v_entity_id := coalesce(v_old->>'id', v_old->>'code', '');
  end if;

  insert into public.audit_logs (actor_id, actor_name, action, entity_table, entity_id, old_data, new_data)
  values (v_actor_id, v_actor_name, v_action, tg_table_name, v_entity_id, v_old, v_new);

  return coalesce(new, old);
end;
$$;

-- Attach triggers across inventory + existing task/admin tables
do $$
declare
  t text;
  tables text[] := array[
    'items',
    'item_categories',
    'parties',
    'stock_transactions',
    'delivery_challans',
    'user_module_permissions',
    'tasks',
    'categories',
    'profiles',
    'tv_devices'
  ];
begin
  foreach t in array tables loop
    execute format('drop trigger if exists trg_audit_%I on public.%I', t, t);
    execute format(
      'create trigger trg_audit_%I after insert or update or delete on public.%I for each row execute function public.log_audit_event()',
      t, t
    );
  end loop;
end $$;

commit;
