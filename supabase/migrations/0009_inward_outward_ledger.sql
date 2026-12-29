-- Skylark Operations: Phase 1 Inward/Outward Transactions, Delivery Challans & Immutable Stock Ledger

begin;

create sequence if not exists public.seq_inward_no start 1;
create sequence if not exists public.seq_outward_dc_no start 1;
create sequence if not exists public.seq_adjust_no start 1;

-- 1. Stock Transaction Header (Inward / Outward / Adjustment / Wastage)
create table if not exists public.stock_transactions (
  id uuid primary key default gen_random_uuid(),
  tx_number text not null unique,
  tx_type text not null check (tx_type in ('INWARD', 'OUTWARD', 'ADJUSTMENT', 'WASTAGE')),
  source_type text not null default 'MANUAL' check (
    source_type in ('PO', 'SALES_ORDER', 'DC', 'JOB_CARD', 'INDENT', 'MANUAL', 'RETURN')
  ),
  source_ref text not null default '' check (char_length(source_ref) <= 80),
  party_id uuid references public.parties (id) on delete set null,
  invoice_no text not null default '' check (char_length(invoice_no) <= 80),
  po_number text not null default '' check (char_length(po_number) <= 80),
  shipping_address text not null default '' check (char_length(shipping_address) <= 500),
  receiver_name text not null default '' check (char_length(receiver_name) <= 100),
  notes text not null default '' check (char_length(notes) <= 500),
  document_url text check (document_url is null or document_url ~ '^https://'),
  tx_date date not null default current_date,
  created_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now()
);

create index if not exists idx_stock_tx_date_type on public.stock_transactions (tx_date desc, tx_type);
create index if not exists idx_stock_tx_party on public.stock_transactions (party_id);

-- 2. Stock Transaction Line Items
create table if not exists public.stock_tx_items (
  id uuid primary key default gen_random_uuid(),
  tx_id uuid not null references public.stock_transactions (id) on delete cascade,
  item_id uuid not null references public.items (id) on delete restrict,
  action text not null check (action in ('CREDIT', 'DEBIT')),
  qty numeric(14, 3) not null check (qty > 0),
  unit_cost numeric(12, 2) not null default 0 check (unit_cost >= 0),
  remarks text not null default '' check (char_length(remarks) <= 200)
);

create index if not exists idx_stock_tx_items_tx on public.stock_tx_items (tx_id);
create index if not exists idx_stock_tx_items_item on public.stock_tx_items (item_id);

-- 3. Immutable Append-Only Stock Ledger (NIYAM Slide 13)
create table if not exists public.stock_ledger (
  id uuid primary key default gen_random_uuid(),
  tx_id uuid not null references public.stock_transactions (id) on delete restrict,
  item_id uuid not null references public.items (id) on delete restrict,
  action text not null check (action in ('CREDIT', 'DEBIT')),
  source_type text not null,
  source_ref text not null default '',
  tx_number text not null,
  qty numeric(14, 3) not null check (qty > 0),
  balance_after numeric(14, 3) not null check (balance_after >= 0),
  created_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now()
);

create index if not exists idx_stock_ledger_item_time on public.stock_ledger (item_id, created_at desc);
create index if not exists idx_stock_ledger_time on public.stock_ledger (created_at desc);

-- 4. Delivery Challans (NIYAM Slide 11 — linked to OUTWARD stock_transactions)
create table if not exists public.delivery_challans (
  id uuid primary key default gen_random_uuid(),
  dc_number text not null unique,
  tx_id uuid not null unique references public.stock_transactions (id) on delete restrict,
  party_id uuid references public.parties (id) on delete set null,
  po_number text not null default '',
  shipping_address text not null default '',
  receiver_name text not null default '',
  pod_url text check (pod_url is null or pod_url ~ '^https://'),
  status text not null default 'ISSUED' check (status in ('ISSUED', 'DELIVERED', 'CANCELLED')),
  issued_date date not null default current_date,
  issued_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create trigger trg_delivery_challans_updated_at
  before update on public.delivery_challans
  for each row execute function public.set_updated_at();

-- Enable RLS
alter table public.stock_transactions enable row level security;
alter table public.stock_tx_items enable row level security;
alter table public.stock_ledger enable row level security;
alter table public.delivery_challans enable row level security;

-- Read policies (writes happen via record_stock_movement RPC)
create policy "stock_tx_select" on public.stock_transactions for select
  using (public.is_admin() or public.has_module_perm('stores', 'view') or public.has_module_perm('analytics', 'view') or public.has_module_perm('purchase', 'view') or public.has_module_perm('sales', 'view'));

create policy "stock_tx_items_select" on public.stock_tx_items for select
  using (public.is_admin() or public.has_module_perm('stores', 'view') or public.has_module_perm('analytics', 'view') or public.has_module_perm('purchase', 'view') or public.has_module_perm('sales', 'view'));

create policy "stock_ledger_select" on public.stock_ledger for select
  using (public.is_admin() or public.has_module_perm('stores', 'view') or public.has_module_perm('analytics', 'view'));

create policy "dc_select" on public.delivery_challans for select
  using (public.is_admin() or public.has_module_perm('stores', 'view') or public.has_module_perm('sales', 'view'));

create policy "dc_update_pod" on public.delivery_challans for update
  using (public.is_admin() or public.has_module_perm('sales', 'edit') or public.has_module_perm('stores', 'edit'))
  with check (public.is_admin() or public.has_module_perm('sales', 'edit') or public.has_module_perm('stores', 'edit'));

-- 5. Atomic RPC: record_stock_movement()
-- Prevents negative stock and guarantees stock_ledger + items.current_stock stay in 100% sync.
create or replace function public.record_stock_movement(
  p_tx_type text,
  p_source_type text,
  p_source_ref text,
  p_party_id uuid,
  p_invoice_no text,
  p_po_number text,
  p_shipping_address text,
  p_receiver_name text,
  p_notes text,
  p_document_url text,
  p_tx_date date,
  p_lines jsonb,
  p_create_dc boolean default false
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_allowed boolean := false;
  v_year text := to_char(coalesce(p_tx_date, current_date), 'YYYY');
  v_tx_number text;
  v_dc_number text;
  v_tx_id uuid;
  v_dc_id uuid := null;
  v_line jsonb;
  v_item_id uuid;
  v_qty numeric(14, 3);
  v_unit_cost numeric(12, 2);
  v_action text;
  v_remarks text;
  v_item record;
  v_new_balance numeric(14, 3);
begin
  if v_uid is null then
    raise exception 'Authentication required.';
  end if;

  v_allowed := public.is_admin()
    or public.has_module_perm('stores', 'create')
    or (p_tx_type = 'INWARD' and public.has_module_perm('purchase', 'create'))
    or (p_tx_type = 'OUTWARD' and public.has_module_perm('sales', 'create'));

  if not v_allowed then
    raise exception 'You do not have permission to record % stock movements.', p_tx_type;
  end if;

  if p_tx_type not in ('INWARD', 'OUTWARD', 'ADJUSTMENT', 'WASTAGE') then
    raise exception 'Invalid transaction type: %', p_tx_type;
  end if;

  if p_document_url is not null and p_document_url <> '' and p_document_url !~ '^https://' then
    raise exception 'Document URL must use https://.';
  end if;

  if p_lines is null or jsonb_typeof(p_lines) <> 'array' or jsonb_array_length(p_lines) = 0 then
    raise exception 'At least one item line is required.';
  end if;

  -- Generate sequential human-readable document number
  if p_tx_type = 'INWARD' then
    v_tx_number := 'INW-' || v_year || '-' || lpad(nextval('public.seq_inward_no')::text, 4, '0');
  elsif p_tx_type = 'OUTWARD' then
    v_tx_number := 'DC-' || v_year || '-' || lpad(nextval('public.seq_outward_dc_no')::text, 4, '0');
  else
    v_tx_number := 'ADJ-' || v_year || '-' || lpad(nextval('public.seq_adjust_no')::text, 4, '0');
  end if;

  insert into public.stock_transactions (
    tx_number, tx_type, source_type, source_ref, party_id,
    invoice_no, po_number, shipping_address, receiver_name,
    notes, document_url, tx_date, created_by
  )
  values (
    v_tx_number,
    p_tx_type,
    coalesce(nullif(p_source_type, ''), 'MANUAL'),
    coalesce(p_source_ref, ''),
    p_party_id,
    coalesce(p_invoice_no, ''),
    coalesce(p_po_number, ''),
    coalesce(p_shipping_address, ''),
    coalesce(p_receiver_name, ''),
    coalesce(p_notes, ''),
    nullif(p_document_url, ''),
    coalesce(p_tx_date, current_date),
    v_uid
  )
  returning id into v_tx_id;

  -- Allow stock mutation strictly inside this RPC transaction
  perform set_config('skylark.stock_rpc', 'on', true);

  for v_line in select * from jsonb_array_elements(p_lines)
  loop
    v_item_id := (v_line->>'item_id')::uuid;
    v_qty := (v_line->>'qty')::numeric(14, 3);
    v_unit_cost := coalesce((v_line->>'unit_cost')::numeric(12, 2), 0);
    v_remarks := coalesce(v_line->>'remarks', '');

    if v_qty is null or v_qty <= 0 then
      raise exception 'Quantity must be greater than zero.';
    end if;

    if p_tx_type = 'INWARD' then
      v_action := 'CREDIT';
    elsif p_tx_type in ('OUTWARD', 'WASTAGE') then
      v_action := 'DEBIT';
    else
      v_action := upper(coalesce(v_line->>'action', 'CREDIT'));
      if v_action not in ('CREDIT', 'DEBIT') then
        raise exception 'Adjustment line action must be CREDIT or DEBIT.';
      end if;
    end if;

    -- Lock row to prevent concurrent stock race conditions
    select id, part_number, current_stock
    into v_item
    from public.items
    where id = v_item_id
    for update;

    if not found then
      raise exception 'Item not found: %', v_item_id;
    end if;

    if v_action = 'CREDIT' then
      v_new_balance := v_item.current_stock + v_qty;
    else
      v_new_balance := v_item.current_stock - v_qty;
      if v_new_balance < 0 then
        raise exception 'Insufficient stock for % (available: %, requested: %).',
          v_item.part_number, v_item.current_stock, v_qty;
      end if;
    end if;

    update public.items
    set current_stock = v_new_balance
    where id = v_item_id;

    insert into public.stock_tx_items (tx_id, item_id, action, qty, unit_cost, remarks)
    values (v_tx_id, v_item_id, v_action, v_qty, v_unit_cost, v_remarks);

    insert into public.stock_ledger (
      tx_id, item_id, action, source_type, source_ref, tx_number, qty, balance_after, created_by
    )
    values (
      v_tx_id, v_item_id, v_action, coalesce(nullif(p_source_type, ''), p_tx_type),
      coalesce(p_source_ref, ''), v_tx_number, v_qty, v_new_balance, v_uid
    );
  end loop;

  if p_tx_type = 'OUTWARD' and p_create_dc then
    v_dc_number := v_tx_number;
    insert into public.delivery_challans (
      dc_number, tx_id, party_id, po_number, shipping_address, receiver_name, issued_date, issued_by
    )
    values (
      v_dc_number, v_tx_id, p_party_id, coalesce(p_po_number, ''),
      coalesce(p_shipping_address, ''), coalesce(p_receiver_name, ''),
      coalesce(p_tx_date, current_date), v_uid
    )
    returning id into v_dc_id;
  end if;

  return jsonb_build_object(
    'tx_id', v_tx_id,
    'tx_number', v_tx_number,
    'dc_id', v_dc_id,
    'dc_number', v_dc_number
  );
end;
$$;

revoke execute on function public.record_stock_movement(text, text, text, uuid, text, text, text, text, text, text, date, jsonb, boolean) from public, anon;
grant execute on function public.record_stock_movement(text, text, text, uuid, text, text, text, text, text, text, date, jsonb, boolean) to authenticated, service_role;

commit;
