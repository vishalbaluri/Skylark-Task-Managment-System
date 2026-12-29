-- Skylark Operations: Phase 3 Full NIYAM ERP Tables
-- Multi-Level BOM, Purchase Indents -> POs, Sales Orders, Production Job Cards
-- Purely additive — zero breaking changes to Phase 1-2 or Android (:app / :tv).

begin;

create sequence if not exists public.seq_indent_no start 1;
create sequence if not exists public.seq_po_no start 1;
create sequence if not exists public.seq_so_no start 1;
create sequence if not exists public.seq_jc_no start 1;

-- 1. Multi-Level BOMs (NIYAM Slides 4, 8, 9)
create table if not exists public.boms (
  id uuid primary key default gen_random_uuid(),
  assembly_item_id uuid not null unique references public.items (id) on delete cascade,
  version_label text not null default 'v1.0',
  stage_level int not null default 1 check (stage_level between 1 and 5),
  notes text not null default '',
  is_active boolean not null default true,
  created_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create trigger trg_boms_updated_at
  before update on public.boms
  for each row execute function public.set_updated_at();

create table if not exists public.bom_items (
  id uuid primary key default gen_random_uuid(),
  bom_id uuid not null references public.boms (id) on delete cascade,
  component_item_id uuid not null references public.items (id) on delete restrict,
  qty_per_unit numeric(14, 4) not null check (qty_per_unit > 0),
  legend text not null default '' check (char_length(legend) <= 300),
  alternate_note text not null default '' check (char_length(alternate_note) <= 200),
  created_at timestamptz not null default now(),
  unique (bom_id, component_item_id)
);

-- 2. Purchase Indents (NIYAM Slides 10, 12)
create table if not exists public.purchase_indents (
  id uuid primary key default gen_random_uuid(),
  indent_number text not null unique,
  item_id uuid not null references public.items (id) on delete restrict,
  qty numeric(14, 3) not null check (qty > 0),
  purpose text not null default '' check (char_length(purpose) <= 160),
  status text not null default 'PENDING' check (status in ('PENDING', 'APPROVED', 'ORDERED', 'REJECTED')),
  requested_by uuid references public.profiles (id) on delete set null,
  approved_by uuid references public.profiles (id) on delete set null,
  job_card_id uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create trigger trg_purchase_indents_updated_at
  before update on public.purchase_indents
  for each row execute function public.set_updated_at();

-- 3. Purchase Orders (Partial Receivable)
create table if not exists public.purchase_orders (
  id uuid primary key default gen_random_uuid(),
  po_number text not null unique,
  supplier_id uuid not null references public.parties (id) on delete restrict,
  po_date date not null default current_date,
  expected_date date,
  status text not null default 'ORDERED' check (status in ('ORDERED', 'PARTIAL_RECEIVED', 'COMPLETED', 'CANCELLED')),
  notes text not null default '',
  created_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create trigger trg_purchase_orders_updated_at
  before update on public.purchase_orders
  for each row execute function public.set_updated_at();

create table if not exists public.purchase_order_items (
  id uuid primary key default gen_random_uuid(),
  po_id uuid not null references public.purchase_orders (id) on delete cascade,
  item_id uuid not null references public.items (id) on delete restrict,
  indent_id uuid references public.purchase_indents (id) on delete set null,
  ordered_qty numeric(14, 3) not null check (ordered_qty > 0),
  received_qty numeric(14, 3) not null default 0 check (received_qty >= 0),
  unit_cost numeric(12, 2) not null default 0 check (unit_cost >= 0)
);

-- 4. Sales / Supply Orders (Partial Delivery, NIYAM Slide 11)
create table if not exists public.sales_orders (
  id uuid primary key default gen_random_uuid(),
  so_number text not null unique,
  customer_po_no text not null default '',
  customer_id uuid not null references public.parties (id) on delete restrict,
  order_date date not null default current_date,
  delivery_date date,
  status text not null default 'ACCEPTED' check (status in ('ACCEPTED', 'PARTIAL_DELIVERED', 'COMPLETED', 'CANCELLED')),
  shipping_address text not null default '',
  notes text not null default '',
  created_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create trigger trg_sales_orders_updated_at
  before update on public.sales_orders
  for each row execute function public.set_updated_at();

create table if not exists public.sales_order_items (
  id uuid primary key default gen_random_uuid(),
  so_id uuid not null references public.sales_orders (id) on delete cascade,
  item_id uuid not null references public.items (id) on delete restrict,
  ordered_qty numeric(14, 3) not null check (ordered_qty > 0),
  delivered_qty numeric(14, 3) not null default 0 check (delivered_qty >= 0),
  unit_price numeric(12, 2) not null default 0 check (unit_price >= 0)
);

-- 5. Production Job Cards (In-house & Outsourced, NIYAM Slide 10)
create table if not exists public.job_cards (
  id uuid primary key default gen_random_uuid(),
  jc_number text not null unique,
  bom_id uuid not null references public.boms (id) on delete restrict,
  assembly_item_id uuid not null references public.items (id) on delete restrict,
  target_qty numeric(14, 3) not null check (target_qty > 0),
  completed_qty numeric(14, 3) not null default 0 check (completed_qty >= 0),
  wastage_qty numeric(14, 3) not null default 0 check (wastage_qty >= 0),
  execution_type text not null default 'IN_HOUSE' check (execution_type in ('IN_HOUSE', 'OUTSOURCED')),
  vendor_id uuid references public.parties (id) on delete set null,
  target_date date,
  status text not null default 'PLANNED' check (status in ('PLANNED', 'IN_PROGRESS', 'COMPLETED', 'TERMINATED')),
  notes text not null default '',
  created_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create trigger trg_job_cards_updated_at
  before update on public.job_cards
  for each row execute function public.set_updated_at();

create index if not exists idx_indents_status on public.purchase_indents (status, created_at desc);
create index if not exists idx_pos_status on public.purchase_orders (status, po_date desc);
create index if not exists idx_sos_status on public.sales_orders (status, order_date desc);
create index if not exists idx_jcs_status on public.job_cards (status, created_at desc);

-- Enable RLS
alter table public.boms enable row level security;
alter table public.bom_items enable row level security;
alter table public.purchase_indents enable row level security;
alter table public.purchase_orders enable row level security;
alter table public.purchase_order_items enable row level security;
alter table public.sales_orders enable row level security;
alter table public.sales_order_items enable row level security;
alter table public.job_cards enable row level security;

-- BOM policies
create policy "boms_select" on public.boms for select
  using (public.is_admin() or public.has_module_perm('rnd_bom', 'view') or public.has_module_perm('production', 'view') or public.has_module_perm('stores', 'view'));
create policy "boms_write" on public.boms for all
  using (public.is_admin() or public.has_module_perm('rnd_bom', 'edit'))
  with check (public.is_admin() or public.has_module_perm('rnd_bom', 'edit'));

create policy "bom_items_select" on public.bom_items for select
  using (public.is_admin() or public.has_module_perm('rnd_bom', 'view') or public.has_module_perm('production', 'view') or public.has_module_perm('stores', 'view'));
create policy "bom_items_write" on public.bom_items for all
  using (public.is_admin() or public.has_module_perm('rnd_bom', 'edit'))
  with check (public.is_admin() or public.has_module_perm('rnd_bom', 'edit'));

-- Purchase policies
create policy "indents_select" on public.purchase_indents for select
  using (public.is_admin() or public.has_module_perm('purchase', 'view') or public.has_module_perm('production', 'view') or public.has_module_perm('stores', 'view'));
create policy "indents_insert" on public.purchase_indents for insert
  with check (public.is_admin() or public.has_module_perm('purchase', 'create') or public.has_module_perm('production', 'create') or public.has_module_perm('stores', 'create'));
create policy "indents_update" on public.purchase_indents for update
  using (public.is_admin() or public.has_module_perm('purchase', 'edit'))
  with check (public.is_admin() or public.has_module_perm('purchase', 'edit'));

create policy "pos_select" on public.purchase_orders for select
  using (public.is_admin() or public.has_module_perm('purchase', 'view') or public.has_module_perm('stores', 'view'));
create policy "pos_write" on public.purchase_orders for all
  using (public.is_admin() or public.has_module_perm('purchase', 'edit'))
  with check (public.is_admin() or public.has_module_perm('purchase', 'edit'));

create policy "po_items_select" on public.purchase_order_items for select
  using (public.is_admin() or public.has_module_perm('purchase', 'view') or public.has_module_perm('stores', 'view'));
create policy "po_items_write" on public.purchase_order_items for all
  using (public.is_admin() or public.has_module_perm('purchase', 'edit') or public.has_module_perm('stores', 'edit'))
  with check (public.is_admin() or public.has_module_perm('purchase', 'edit') or public.has_module_perm('stores', 'edit'));

-- Sales Order policies
create policy "sos_select" on public.sales_orders for select
  using (public.is_admin() or public.has_module_perm('sales', 'view') or public.has_module_perm('stores', 'view') or public.has_module_perm('production', 'view'));
create policy "sos_write" on public.sales_orders for all
  using (public.is_admin() or public.has_module_perm('sales', 'edit'))
  with check (public.is_admin() or public.has_module_perm('sales', 'edit'));

create policy "so_items_select" on public.sales_order_items for select
  using (public.is_admin() or public.has_module_perm('sales', 'view') or public.has_module_perm('stores', 'view') or public.has_module_perm('production', 'view'));
create policy "so_items_write" on public.sales_order_items for all
  using (public.is_admin() or public.has_module_perm('sales', 'edit') or public.has_module_perm('stores', 'edit'))
  with check (public.is_admin() or public.has_module_perm('sales', 'edit') or public.has_module_perm('stores', 'edit'));

-- Job Card policies
create policy "jcs_select" on public.job_cards for select
  using (public.is_admin() or public.has_module_perm('production', 'view') or public.has_module_perm('stores', 'view'));
create policy "jcs_write" on public.job_cards for all
  using (public.is_admin() or public.has_module_perm('production', 'edit') or public.has_module_perm('stores', 'edit'))
  with check (public.is_admin() or public.has_module_perm('production', 'edit') or public.has_module_perm('stores', 'edit'));

-- Attach Audit Log triggers to all Phase 3 tables
do $$
declare
  t text;
  tables text[] := array['boms', 'bom_items', 'purchase_indents', 'purchase_orders', 'sales_orders', 'job_cards'];
begin
  foreach t in array tables loop
    execute format('drop trigger if exists trg_audit_%I on public.%I', t, t);
    execute format(
      'create trigger trg_audit_%I after insert or update or delete on public.%I for each row execute function public.log_audit_event()',
      t, t
    );
  end loop;
end $$;

-- Helpful document number helper for web client
create or replace function public.next_doc_number(p_prefix text)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  v_year text := to_char(current_date, 'YYYY');
begin
  if auth.uid() is null then
    raise exception 'Authentication required';
  end if;
  if p_prefix = 'IND' then
    return 'IND-' || v_year || '-' || lpad(nextval('public.seq_indent_no')::text, 4, '0');
  elsif p_prefix = 'PO' then
    return 'PO-' || v_year || '-' || lpad(nextval('public.seq_po_no')::text, 4, '0');
  elsif p_prefix = 'SO' then
    return 'SO-' || v_year || '-' || lpad(nextval('public.seq_so_no')::text, 4, '0');
  elsif p_prefix = 'JC' then
    return 'JC-' || v_year || '-' || lpad(nextval('public.seq_jc_no')::text, 4, '0');
  else
    raise exception 'Unknown prefix: %', p_prefix;
  end if;
end;
$$;

revoke execute on function public.next_doc_number(text) from public, anon;
grant execute on function public.next_doc_number(text) to authenticated, service_role;

commit;
