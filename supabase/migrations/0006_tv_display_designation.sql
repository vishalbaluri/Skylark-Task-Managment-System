-- Expose employee designation in tv_display_tasks view for the TV dashboard table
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
left join public.categories c on c.id = t.category_id;
