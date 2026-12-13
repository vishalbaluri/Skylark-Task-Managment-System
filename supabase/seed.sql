-- Initial singleton configuration
insert into public.app_config (id, org_timezone, tv_rotation_interval_sec, tv_default_layout)
values (1, 'Asia/Kolkata', 15, 'BY_STATUS')
on conflict (id) do nothing;

-- Starter Skylark Embedded Systems categories
insert into public.categories (name, color_hex, sort_order) values
  ('Firmware', '#2563EB', 1),
  ('Hardware', '#7C3AED', 2),
  ('Railways', '#0E7490', 3),
  ('Healthcare', '#16A34A', 4),
  ('Banking', '#D97706', 5),
  ('QA & Testing', '#DC2626', 6)
on conflict (name) do nothing;
