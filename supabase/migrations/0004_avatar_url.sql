-- 1. Add avatar_url to profiles
alter table public.profiles
  add column if not exists avatar_url text;

-- 2. Recreate tv_display_tasks view to expose assignee_avatar_url
drop view if exists public.tv_display_tasks;
create view public.tv_display_tasks
with (security_invoker = true)
as
select
  t.id,
  t.title,
  t.description,
  t.status,
  t.priority,
  t.assignee_id,
  p.display_name as assignee_name,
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
left join public.categories c on c.id = t.category_id;

-- 3. Create public 'avatars' storage bucket & policies
insert into storage.buckets (id, name, public)
values ('avatars', 'avatars', true)
on conflict (id) do nothing;

create policy "avatars_public_read"
  on storage.objects for select
  using (bucket_id = 'avatars');

create policy "avatars_authenticated_upload"
  on storage.objects for insert
  to authenticated
  with check (
    bucket_id = 'avatars'
    and name like (auth.uid()::text || '.%')
  );

create policy "avatars_authenticated_update"
  on storage.objects for update
  to authenticated
  using (
    bucket_id = 'avatars'
    and name like (auth.uid()::text || '.%')
  );

create policy "avatars_authenticated_delete"
  on storage.objects for delete
  to authenticated
  using (
    bucket_id = 'avatars'
    and name like (auth.uid()::text || '.%')
  );
