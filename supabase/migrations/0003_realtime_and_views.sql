-- Enable Supabase Realtime for live TV dashboard & mobile sync
alter publication supabase_realtime add table public.tasks;
alter publication supabase_realtime add table public.categories;
alter publication supabase_realtime add table public.app_config;
alter publication supabase_realtime add table public.tv_devices;

-- Convenience view joining tasks with assignee and category display metadata
create or replace view public.tv_display_tasks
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
