-- Skylark Tasks: Row Level Security (Least-Privilege)

create or replace function public.current_user_role()
returns text
language sql
stable
security definer
set search_path = public
as $$
  select role from public.profiles
  where id = auth.uid() and is_active = true;
$$;

create or replace function public.is_admin()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select coalesce(public.current_user_role() = 'admin', false);
$$;

create or replace function public.is_user()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select coalesce(public.current_user_role() = 'user', false);
$$;

create or replace function public.is_active_tv()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select exists (
    select 1
    from public.tv_devices d
    join public.profiles p on p.id = d.profile_id
    where d.profile_id = auth.uid()
      and d.is_active = true
      and p.is_active = true
  );
$$;

-- Trigger preventing users from mutating restricted columns on profiles
create or replace function public.enforce_profile_update_rules()
returns trigger
language plpgsql
as $$
begin
  if not public.is_admin() and current_setting('role', true) <> 'service_role' then
    if new.role <> old.role or new.is_active <> old.is_active or new.email <> old.email then
      raise exception 'Only admins can change role, active state, or email.';
    end if;
  end if;
  return new;
end;
$$;

create trigger trg_enforce_profile_update
  before update on public.profiles
  for each row execute function public.enforce_profile_update_rules();

-- Trigger preventing users from altering admin-assigned task definitions
create or replace function public.enforce_task_update_rules()
returns trigger
language plpgsql
as $$
begin
  if not public.is_admin() and current_setting('role', true) <> 'service_role' then
    if new.assignee_id <> old.assignee_id
      or new.created_by_id <> old.created_by_id
      or new.created_by_role <> old.created_by_role then
      raise exception 'Users cannot reassign tasks or change ownership metadata.';
    end if;

    if old.created_by_role = 'admin' then
      if new.title <> old.title
        or new.description <> old.description
        or new.priority <> old.priority
        or new.category_id is distinct from old.category_id
        or new.date_key <> old.date_key
        or new.due_at is distinct from old.due_at
        or new.is_archived <> old.is_archived then
        raise exception 'On admin-assigned tasks, users may only update status and completion time.';
      end if;
    end if;
  end if;
  return new;
end;
$$;

create trigger trg_enforce_task_update
  before update on public.tasks
  for each row execute function public.enforce_task_update_rules();

-- Enable RLS on all tables
alter table public.profiles enable row level security;
alter table public.categories enable row level security;
alter table public.app_config enable row level security;
alter table public.tasks enable row level security;
alter table public.tv_pairing_codes enable row level security;
alter table public.tv_devices enable row level security;

-- PROFILES policies
create policy "profiles_select_admin_or_self_or_tv"
  on public.profiles for select
  using (public.is_admin() or id = auth.uid() or public.is_active_tv());

create policy "profiles_update_self_fcm"
  on public.profiles for update
  using (id = auth.uid() and is_active = true)
  with check (id = auth.uid());

-- CATEGORIES policies
create policy "categories_select_authenticated"
  on public.categories for select
  using (public.is_admin() or public.is_user() or public.is_active_tv());

create policy "categories_admin_write"
  on public.categories for all
  using (public.is_admin())
  with check (public.is_admin());

-- APP_CONFIG policies
create policy "app_config_select_authenticated"
  on public.app_config for select
  using (public.is_admin() or public.is_user() or public.is_active_tv());

create policy "app_config_admin_write"
  on public.app_config for all
  using (public.is_admin())
  with check (public.is_admin());

-- TASKS policies
create policy "tasks_select_by_role"
  on public.tasks for select
  using (
    public.is_admin()
    or (public.is_active_tv() and is_archived = false)
    or (public.is_user() and assignee_id = auth.uid())
  );

create policy "tasks_insert_admin"
  on public.tasks for insert
  with check (public.is_admin());

create policy "tasks_insert_user_own"
  on public.tasks for insert
  with check (
    public.is_user()
    and assignee_id = auth.uid()
    and created_by_id = auth.uid()
    and created_by_role = 'user'
    and is_archived = false
  );

create policy "tasks_update_admin_or_assignee"
  on public.tasks for update
  using (public.is_admin() or (public.is_user() and assignee_id = auth.uid()))
  with check (public.is_admin() or (public.is_user() and assignee_id = auth.uid()));

create policy "tasks_delete_admin_or_own_user_task"
  on public.tasks for delete
  using (
    public.is_admin()
    or (public.is_user() and assignee_id = auth.uid() and created_by_role = 'user')
  );

-- TV_PAIRING_CODES: no direct client access (Edge Functions use service_role)

-- TV_DEVICES policies
create policy "tv_devices_select_admin_or_self"
  on public.tv_devices for select
  using (public.is_admin() or profile_id = auth.uid());

create policy "tv_devices_update_admin"
  on public.tv_devices for update
  using (public.is_admin())
  with check (public.is_admin());
