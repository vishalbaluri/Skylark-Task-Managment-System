-- Skylark Tasks: Core PostgreSQL Schema
create extension if not exists "pgcrypto";

create or replace function public.set_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

-- 1. Profiles (extends auth.users)
create table public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  email text not null unique,
  display_name text not null check (char_length(display_name) between 1 and 60),
  role text not null check (role in ('admin', 'user', 'tv')),
  department text,
  avatar_color_hex text not null default '#0E7490',
  is_active boolean not null default true,
  fcm_token text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create trigger trg_profiles_updated_at
  before update on public.profiles
  for each row execute function public.set_updated_at();

-- 2. Categories (admin-managed task labels)
create table public.categories (
  id uuid primary key default gen_random_uuid(),
  name text not null unique check (char_length(name) between 1 and 40),
  color_hex text not null default '#2563EB',
  is_active boolean not null default true,
  sort_order int not null default 0,
  created_at timestamptz not null default now()
);

-- 3. Singleton App Config
create table public.app_config (
  id int primary key check (id = 1),
  org_timezone text not null default 'Asia/Kolkata',
  status_labels jsonb not null default '{"TODO":"To Do","IN_PROGRESS":"In Progress","DONE":"Done"}'::jsonb,
  priority_labels jsonb not null default '{"LOW":"Low","MEDIUM":"Medium","HIGH":"High","CRITICAL":"Critical"}'::jsonb,
  tv_rotation_interval_sec int not null default 15 check (tv_rotation_interval_sec between 5 and 120),
  tv_default_layout text not null default 'BY_STATUS' check (tv_default_layout in ('BY_STATUS', 'BY_EMPLOYEE')),
  updated_at timestamptz not null default now()
);

create trigger trg_app_config_updated_at
  before update on public.app_config
  for each row execute function public.set_updated_at();

-- 4. Tasks
create table public.tasks (
  id uuid primary key default gen_random_uuid(),
  title text not null check (char_length(title) between 1 and 80),
  description text not null default '' check (char_length(description) <= 200),
  status text not null default 'TODO' check (status in ('TODO', 'IN_PROGRESS', 'DONE')),
  priority text not null default 'MEDIUM' check (priority in ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
  assignee_id uuid not null references public.profiles (id),
  created_by_id uuid not null references public.profiles (id),
  created_by_role text not null check (created_by_role in ('admin', 'user')),
  category_id uuid references public.categories (id) on delete set null,
  date_key date not null,
  due_at timestamptz,
  completed_at timestamptz,
  recurrence_type text not null default 'NONE' check (recurrence_type in ('NONE', 'DAILY', 'WEEKDAYS', 'WEEKLY')),
  recurrence_end_date date,
  parent_recurring_task_id uuid references public.tasks (id) on delete set null,
  is_archived boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create trigger trg_tasks_updated_at
  before update on public.tasks
  for each row execute function public.set_updated_at();

create index idx_tasks_assignee_date on public.tasks (assignee_id, date_key desc, created_at desc);
create index idx_tasks_tv_today on public.tasks (date_key, is_archived, priority, updated_at desc);
create index idx_tasks_status_due on public.tasks (is_archived, status, due_at);
create index idx_tasks_category on public.tasks (category_id, date_key desc);

-- 5. TV Pairing Codes (Edge Functions only)
create table public.tv_pairing_codes (
  code text primary key check (code ~ '^\d{6}$'),
  device_name text not null check (char_length(device_name) between 1 and 60),
  status text not null default 'PENDING' check (status in ('PENDING', 'APPROVED', 'EXPIRED', 'CONSUMED')),
  tv_profile_id uuid references public.profiles (id) on delete set null,
  paired_email text,
  paired_password_once text,
  approved_by_id uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default (now() + interval '10 minutes')
);

-- 6. TV Devices
create table public.tv_devices (
  id uuid primary key default gen_random_uuid(),
  profile_id uuid not null unique references public.profiles (id) on delete cascade,
  name text not null check (char_length(name) between 1 and 60),
  location text not null default '',
  layout_mode text not null default 'BY_STATUS' check (layout_mode in ('BY_STATUS', 'BY_EMPLOYEE')),
  is_active boolean not null default true,
  paired_by_id uuid references public.profiles (id) on delete set null,
  last_seen_at timestamptz not null default now(),
  app_version text not null default '1.0.0',
  created_at timestamptz not null default now()
);
