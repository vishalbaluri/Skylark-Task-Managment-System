-- Skylark Operations: Phase 1 Inventory Core Schema & Module RBAC (NIYAM-inspired)
-- Purely additive — zero breaking changes to existing Skylark Tasks tables (:app/:tv).

begin;

-- 1. Per-module access permissions (NIYAM Slide 6: Access / No-Access + CRUD)
create table if not exists public.user_module_permissions (
  id uuid primary key default gen_random_uuid(),
  profile_id uuid not null references public.profiles (id) on delete cascade,
  module_key text not null check (
    module_key in (
      'stores',
      'purchase',
      'sales',
      'production',
      'rnd_bom',
      'analytics',
      'audit_logs',
      'tasks',
      'users'
    )
  ),
  can_view boolean not null default false,
  can_create boolean not null default false,
  can_edit boolean not null default false,
  can_delete boolean not null default false,
  updated_at timestamptz not null default now(),
  unique (profile_id, module_key)
);

create trigger trg_user_module_permissions_updated_at
  before update on public.user_module_permissions
  for each row execute function public.set_updated_at();

create or replace function public.has_module_perm(p_module text, p_action text default 'view')
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select
    case
      when public.is_admin() then true
      when not public.is_user() then false
      else coalesce((
        select case p_action
          when 'view' then can_view
          when 'create' then can_create
          when 'edit' then can_edit
          when 'delete' then can_delete
          else false
        end
        from public.user_module_permissions
        where profile_id = auth.uid()
          and module_key = p_module
      ), false)
    end;
$$;

revoke execute on function public.has_module_perm(text, text) from public, anon;
grant execute on function public.has_module_perm(text, text) to authenticated, service_role;

-- 2. Hierarchical Item Categories (NIYAM Slide 8)
create table if not exists public.item_categories (
  id uuid primary key default gen_random_uuid(),
  parent_id uuid references public.item_categories (id) on delete restrict,
  name text not null check (char_length(name) between 1 and 80),
  code text check (code is null or char_length(code) <= 24),
  description text not null default '' check (char_length(description) <= 300),
  is_active boolean not null default true,
  created_at timestamptz not null default now(),
  unique (parent_id, name)
);

-- 3. Item Units (pcs, m, kg, box, roll, ...)
create table if not exists public.item_units (
  id uuid primary key default gen_random_uuid(),
  code text not null unique check (char_length(code) between 1 and 16),
  name text not null check (char_length(name) between 1 and 40),
  created_at timestamptz not null default now()
);

-- 4. IC / Component Packages (SMD-0805, SOT-23, LQFP100, DIP-4, ...)
create table if not exists public.item_packages (
  id uuid primary key default gen_random_uuid(),
  name text not null unique check (char_length(name) between 1 and 40),
  description text not null default '',
  created_at timestamptz not null default now()
);

-- 5. Document File Types (Gerber, Schematics, PCB, Datasheet, Invoice, POD)
create table if not exists public.file_types (
  id uuid primary key default gen_random_uuid(),
  name text not null unique check (char_length(name) between 1 and 40),
  extensions text not null default '',
  created_at timestamptz not null default now()
);

-- 6. Parties: Customers & Suppliers (NIYAM Slides 11-12)
create table if not exists public.parties (
  id uuid primary key default gen_random_uuid(),
  party_type text not null check (party_type in ('customer', 'supplier', 'both')),
  company_name text not null check (char_length(company_name) between 1 and 120),
  contact_name text not null default '' check (char_length(contact_name) <= 80),
  phone text not null default '' check (char_length(phone) <= 30),
  email text not null default '' check (char_length(email) <= 120),
  gst_number text not null default '' check (char_length(gst_number) <= 20),
  billing_address text not null default '' check (char_length(billing_address) <= 500),
  shipping_address text not null default '' check (char_length(shipping_address) <= 500),
  is_active boolean not null default true,
  created_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create trigger trg_parties_updated_at
  before update on public.parties
  for each row execute function public.set_updated_at();

create index if not exists idx_parties_type_name on public.parties (party_type, company_name);

-- 7. Item Master (Stock Items & Finished Products)
create table if not exists public.items (
  id uuid primary key default gen_random_uuid(),
  part_number text not null unique check (char_length(part_number) between 1 and 80),
  name text not null check (char_length(name) between 1 and 120),
  description text not null default '' check (char_length(description) <= 500),
  item_type text not null default 'component' check (item_type in ('component', 'sub_assembly', 'finished_product', 'consumable')),
  manufacturer text not null default '' check (char_length(manufacturer) <= 80),
  category_id uuid references public.item_categories (id) on delete set null,
  unit_id uuid references public.item_units (id) on delete set null,
  package_id uuid references public.item_packages (id) on delete set null,
  store_location text not null default '' check (char_length(store_location) <= 60),
  hsn_code text not null default '' check (char_length(hsn_code) <= 20),
  current_stock numeric(14, 3) not null default 0 check (current_stock >= 0),
  min_stock_alert numeric(14, 3) not null default 0 check (min_stock_alert >= 0),
  unit_cost numeric(12, 2) not null default 0 check (unit_cost >= 0),
  image_url text check (image_url is null or image_url ~ '^https://'),
  is_active boolean not null default true,
  created_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create trigger trg_items_updated_at
  before update on public.items
  for each row execute function public.set_updated_at();

create index if not exists idx_items_category on public.items (category_id);
create index if not exists idx_items_low_stock on public.items (is_active, current_stock, min_stock_alert);

-- 8. Item Documents (Cloudflare R2 backed design/vendor/datasheet files)
create table if not exists public.item_documents (
  id uuid primary key default gen_random_uuid(),
  item_id uuid not null references public.items (id) on delete cascade,
  file_type_id uuid references public.file_types (id) on delete set null,
  file_name text not null check (char_length(file_name) between 1 and 180),
  file_url text not null check (file_url ~ '^https://'),
  file_size_bytes bigint,
  version_label text not null default 'v1',
  uploaded_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now()
);

-- Enable RLS
alter table public.user_module_permissions enable row level security;
alter table public.item_categories enable row level security;
alter table public.item_units enable row level security;
alter table public.item_packages enable row level security;
alter table public.file_types enable row level security;
alter table public.parties enable row level security;
alter table public.items enable row level security;
alter table public.item_documents enable row level security;

-- user_module_permissions policies
create policy "perms_select_admin_or_self"
  on public.user_module_permissions for select
  using (public.is_admin() or profile_id = auth.uid());

create policy "perms_admin_write"
  on public.user_module_permissions for all
  using (public.is_admin())
  with check (public.is_admin());

-- Reference metadata policies (readable by any active admin/user)
create policy "item_cats_select" on public.item_categories for select using (public.is_admin() or public.is_user());
create policy "item_cats_write" on public.item_categories for all using (public.has_module_perm('rnd_bom', 'edit') or public.has_module_perm('stores', 'edit')) with check (public.has_module_perm('rnd_bom', 'edit') or public.has_module_perm('stores', 'edit'));

create policy "item_units_select" on public.item_units for select using (public.is_admin() or public.is_user());
create policy "item_units_write" on public.item_units for all using (public.is_admin() or public.has_module_perm('rnd_bom', 'edit')) with check (public.is_admin() or public.has_module_perm('rnd_bom', 'edit'));

create policy "item_pkgs_select" on public.item_packages for select using (public.is_admin() or public.is_user());
create policy "item_pkgs_write" on public.item_packages for all using (public.is_admin() or public.has_module_perm('rnd_bom', 'edit')) with check (public.is_admin() or public.has_module_perm('rnd_bom', 'edit'));

create policy "file_types_select" on public.file_types for select using (public.is_admin() or public.is_user());
create policy "file_types_write" on public.file_types for all using (public.is_admin() or public.has_module_perm('rnd_bom', 'edit')) with check (public.is_admin() or public.has_module_perm('rnd_bom', 'edit'));

-- parties policies
create policy "parties_select" on public.parties for select
  using (public.is_admin() or public.has_module_perm('stores', 'view') or public.has_module_perm('purchase', 'view') or public.has_module_perm('sales', 'view'));
create policy "parties_insert" on public.parties for insert
  with check (public.is_admin() or public.has_module_perm('stores', 'create') or public.has_module_perm('purchase', 'create') or public.has_module_perm('sales', 'create'));
create policy "parties_update" on public.parties for update
  using (public.is_admin() or public.has_module_perm('stores', 'edit') or public.has_module_perm('purchase', 'edit') or public.has_module_perm('sales', 'edit'))
  with check (public.is_admin() or public.has_module_perm('stores', 'edit') or public.has_module_perm('purchase', 'edit') or public.has_module_perm('sales', 'edit'));
create policy "parties_delete" on public.parties for delete
  using (public.is_admin());

-- items policies (stock changes MUST go through record_stock_movement RPC)
create policy "items_select" on public.items for select
  using (public.is_admin() or public.has_module_perm('stores', 'view') or public.has_module_perm('rnd_bom', 'view') or public.has_module_perm('purchase', 'view') or public.has_module_perm('sales', 'view') or public.has_module_perm('production', 'view'));
create policy "items_insert" on public.items for insert
  with check (public.is_admin() or public.has_module_perm('stores', 'create') or public.has_module_perm('rnd_bom', 'create'));
create policy "items_update" on public.items for update
  using (public.is_admin() or public.has_module_perm('stores', 'edit') or public.has_module_perm('rnd_bom', 'edit'))
  with check (public.is_admin() or public.has_module_perm('stores', 'edit') or public.has_module_perm('rnd_bom', 'edit'));
create policy "items_delete" on public.items for delete
  using (public.is_admin());

-- item_documents policies
create policy "item_docs_select" on public.item_documents for select
  using (public.is_admin() or public.has_module_perm('rnd_bom', 'view') or public.has_module_perm('stores', 'view'));
create policy "item_docs_write" on public.item_documents for insert
  with check (public.is_admin() or public.has_module_perm('rnd_bom', 'create') or public.has_module_perm('stores', 'create'));
create policy "item_docs_delete" on public.item_documents for delete
  using (public.is_admin() or public.has_module_perm('rnd_bom', 'delete'));

-- Prevent direct current_stock tampering outside SECURITY DEFINER RPC
create or replace function public.protect_item_stock_column()
returns trigger
language plpgsql
set search_path = public
as $$
begin
  if current_setting('skylark.stock_rpc', true) is distinct from 'on'
    and current_setting('role', true) is distinct from 'service_role' then
    if tg_op = 'INSERT' and new.current_stock <> 0 then
      raise exception 'Initial stock must be recorded via an Inward transaction.';
    elsif tg_op = 'UPDATE' and new.current_stock is distinct from old.current_stock then
      raise exception 'Stock balance can only be modified via Inward/Outward transactions.';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists trg_protect_item_stock on public.items;
create trigger trg_protect_item_stock
  before insert or update on public.items
  for each row execute function public.protect_item_stock_column();

-- Seed electronics manufacturing metadata (matching NIYAM Slide 8)
insert into public.item_units (code, name) values
  ('PCS', 'Pieces'),
  ('SET', 'Set'),
  ('MTR', 'Meter'),
  ('KG', 'Kilogram'),
  ('BOX', 'Box'),
  ('ROLL', 'Roll')
on conflict (code) do nothing;

insert into public.item_packages (name, description) values
  ('SMD-0603', 'Surface Mount 0603'),
  ('SMD-0805', 'Surface Mount 0805'),
  ('SOT-23', 'Small Outline Transistor'),
  ('SOIC-8', 'Small Outline IC 8-Pin'),
  ('LQFP-100', 'Low-profile Quad Flat Pack 100'),
  ('DIP-4', 'Dual Inline Package 4-Pin'),
  ('Through-Hole', 'Through-Hole Component'),
  ('Panel Mount', 'Panel / Enclosure Mount'),
  ('SQFN-24', 'Square Quad Flat No-lead 24')
on conflict (name) do nothing;

insert into public.file_types (name, extensions) values
  ('Gerber', '.zip,.rar,.gbr'),
  ('Schematics', '.pdf,.dsn,.sch'),
  ('PCB Layout', '.pcb,.kicad_pcb'),
  ('Datasheet', '.pdf'),
  ('Invoice', '.pdf,.jpg,.png'),
  ('POD', '.pdf,.jpg,.png')
on conflict (name) do nothing;

insert into public.item_categories (name, code, description)
select v.name, v.code, v.descr
from (values
  ('Bare PCBs', 'PCB', 'Bare printed circuit boards'),
  ('Connectors & Cables', 'CON', 'Headers, DB-9, USB cables, terminals'),
  ('Enclosures & Mechanical', 'MEC', 'Enclosures, screws, plates, standoffs'),
  ('Semiconductors', 'SEM', 'ICs, MCUs, diodes, transistors, LEDs'),
  ('Passives', 'PAS', 'Resistors, capacitors, inductors'),
  ('Soldering & Consumables', 'SOL', 'Solder paste, flux, IPA, solvents'),
  ('Stickers & Packaging', 'PKG', 'Product labels, boxes, antistatic bags'),
  ('Finished Products', 'FIN', 'Ready-to-dispatch assembled products')
) as v(name, code, descr)
where not exists (
  select 1 from public.item_categories c
  where c.parent_id is null and c.name = v.name
);

commit;
