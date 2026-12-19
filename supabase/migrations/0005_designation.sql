-- Add optional employee designation column to profiles
alter table public.profiles
  add column if not exists designation text;
