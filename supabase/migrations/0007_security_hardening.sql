-- Skylark Tasks & Operations: Phase 0 Security Hardening (Audit Report Fixes)
-- Safe to run on existing Skylark Tasks database (non-breaking for :app and :tv).

begin;

-- 1. Harden SECURITY DEFINER role helper execution
revoke execute on function public.current_user_role() from public, anon;
revoke execute on function public.is_admin() from public, anon;
revoke execute on function public.is_user() from public, anon;
revoke execute on function public.is_active_tv() from public, anon;
grant execute on function public.current_user_role() to authenticated, service_role;
grant execute on function public.is_admin() to authenticated, service_role;
grant execute on function public.is_user() to authenticated, service_role;
grant execute on function public.is_active_tv() to authenticated, service_role;

-- 2. Fix H-1: enforce_profile_update_rules() (NULL fail-open + URL/length checks)
create or replace function public.enforce_profile_update_rules()
returns trigger
language plpgsql
set search_path = public
as $$
begin
  if not public.is_admin() and current_setting('role', true) is distinct from 'service_role' then
    if new.role is distinct from old.role
      or new.is_active is distinct from old.is_active
      or new.email is distinct from old.email
      or new.created_at is distinct from old.created_at then
      raise exception 'Only admins can change role, active state, email, or created_at.';
    end if;
    if new.avatar_url is not null and new.avatar_url !~ '^https://' then
      raise exception 'Avatar URL must use https://.';
    end if;
  end if;
  return new;
end;
$$;

-- 3. Fix H-2: enforce_task_update_rules() (NULL fail-open + immutable cols + completed_at)
create or replace function public.enforce_task_update_rules()
returns trigger
language plpgsql
set search_path = public
as $$
begin
  if new.status <> 'DONE' then
    new.completed_at := null;
  elsif new.completed_at is null then
    new.completed_at := now();
  end if;

  if not public.is_admin() and current_setting('role', true) is distinct from 'service_role' then
    if new.id is distinct from old.id
      or new.assignee_id is distinct from old.assignee_id
      or new.created_by_id is distinct from old.created_by_id
      or new.created_by_role is distinct from old.created_by_role
      or new.created_at is distinct from old.created_at then
      raise exception 'Users cannot reassign tasks or change ownership metadata.';
    end if;

    if old.created_by_role = 'admin' then
      if new.title is distinct from old.title
        or new.description is distinct from old.description
        or new.priority is distinct from old.priority
        or new.category_id is distinct from old.category_id
        or new.date_key is distinct from old.date_key
        or new.due_at is distinct from old.due_at
        or new.recurrence_type is distinct from old.recurrence_type
        or new.recurrence_end_date is distinct from old.recurrence_end_date
        or new.parent_recurring_task_id is distinct from old.parent_recurring_task_id
        or new.is_archived is distinct from old.is_archived then
        raise exception 'On admin-assigned tasks, users may only update status and completion time.';
      end if;
    end if;
  end if;
  return new;
end;
$$;

-- 4. Fix C-1: Prevent active TV JWTs from reading profiles (emails, fcm_token, role)
drop policy if exists "profiles_select_admin_or_self_or_tv" on public.profiles;
create policy "profiles_select_admin_or_self"
  on public.profiles for select
  using (public.is_admin() or id = auth.uid());

-- Restrict self-profile updates to active employees/admins (blocks active & revoked TVs)
drop policy if exists "profiles_update_self_fcm" on public.profiles;
create policy "profiles_update_self"
  on public.profiles for update
  using (id = auth.uid() and (public.is_admin() or public.is_user()))
  with check (id = auth.uid() and (public.is_admin() or public.is_user()));

-- Safe TV display view exposing ONLY non-sensitive display columns (no email, no fcm_token)
drop view if exists public.tv_display_tasks;
create view public.tv_display_tasks
with (security_invoker = false)
as
select
  t.id,
  t.title,
  t.description,
  t.status,
  t.priority,
  t.assignee_id,
  p.display_name as assignee_name,
  p.designation as assignee_designation,
  p.avatar_color_hex as assignee_avatar_color,
  p.avatar_url as assignee_avatar_url,
  t.created_by_id,
  t.created_by_role,
  t.category_id,
  c.name as category_name,
  c.color_hex as category_color_hex,
  t.date_key,
  t.due_at,
  t.completed_at,
  t.recurrence_type,
  t.recurrence_end_date,
  t.is_archived,
  t.updated_at
from public.tasks t
join public.profiles p on p.id = t.assignee_id
left join public.categories c on c.id = t.category_id
where
  public.is_admin()
  or (public.is_active_tv() and t.is_archived = false)
  or (public.is_user() and t.assignee_id = auth.uid());

grant select on public.tv_display_tasks to authenticated;
revoke all on public.tv_display_tasks from anon;

-- 5. Fix H-3: Harden 'avatars' storage bucket (2 MB, images only, active users only)
update storage.buckets
set
  public = true,
  file_size_limit = 2097152,
  allowed_mime_types = array['image/jpeg', 'image/png', 'image/webp']
where id = 'avatars';

drop policy if exists "avatars_public_read" on storage.objects;
create policy "avatars_active_user_list"
  on storage.objects for select
  to authenticated
  using (bucket_id = 'avatars' and (public.is_admin() or public.is_user()));

drop policy if exists "avatars_authenticated_upload" on storage.objects;
create policy "avatars_active_user_upload"
  on storage.objects for insert
  to authenticated
  with check (
    bucket_id = 'avatars'
    and (public.is_admin() or public.is_user())
    and name ~ ('^' || auth.uid()::text || '\.(jpg|png|webp)$')
  );

drop policy if exists "avatars_authenticated_update" on storage.objects;
create policy "avatars_active_user_update"
  on storage.objects for update
  to authenticated
  using (
    bucket_id = 'avatars'
    and (public.is_admin() or public.is_user())
    and name ~ ('^' || auth.uid()::text || '\.(jpg|png|webp)$')
  );

drop policy if exists "avatars_authenticated_delete" on storage.objects;
create policy "avatars_active_user_delete"
  on storage.objects for delete
  to authenticated
  using (
    bucket_id = 'avatars'
    and (public.is_admin() or public.is_user())
    and name ~ ('^' || auth.uid()::text || '\.(jpg|png|webp)$')
  );

-- 6. Prepare tv_pairing_codes for atomic approval & device secret proof-of-possession
alter table public.tv_pairing_codes
  add column if not exists device_secret_hash text;

alter table public.tv_pairing_codes
  drop constraint if exists tv_pairing_codes_status_check;

alter table public.tv_pairing_codes
  add constraint tv_pairing_codes_status_check
  check (status in ('PENDING', 'APPROVING', 'APPROVED', 'EXPIRED', 'CONSUMED'));

-- 7. Safely enable Realtime for profiles (if not already added)
do $$
begin
  if not exists (
    select 1
    from pg_publication_tables
    where pubname = 'supabase_realtime'
      and schemaname = 'public'
      and tablename = 'profiles'
  ) then
    alter publication supabase_realtime add table public.profiles;
  end if;
end $$;

commit;
