alter table users add column suspended_at timestamptz;

-- Nurseries and professional service providers. Listed publicly only after an administrator approves them.
create table businesses (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references users(id) on delete cascade,
  kind text not null check (kind in ('NURSERY','SERVICE')),
  name text not null,
  description text not null,
  locality text,
  contact_phone text,
  status text not null default 'PENDING' check (status in ('PENDING','APPROVED','REJECTED','SUSPENDED')),
  review_note text,
  created_at timestamptz not null default now()
);

-- Money is stored in paise.
create table listings (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references businesses(id) on delete cascade,
  kind text not null check (kind in ('PLANT','SEED','SOIL','POT','TOOL','OTHER','SERVICE')),
  title text not null,
  description text not null,
  price_minor bigint not null check (price_minor between 100 and 100000000),
  stock int check (stock >= 0),
  active boolean not null default true,
  hidden boolean not null default false,
  created_at timestamptz not null default now()
);
create index listings_business on listings(business_id);

create table orders (
  id uuid primary key default gen_random_uuid(),
  business_id uuid references businesses(id) on delete set null,
  business_name text not null,
  buyer_id uuid references users(id) on delete set null,
  status text not null default 'PLACED' check (status in ('PLACED','ACCEPTED','COMPLETED','CANCELLED')),
  payment_status text not null default 'UNPAID'
    check (payment_status in ('UNPAID','PAID_DIRECT','PAID_ONLINE','REFUND_DUE','REFUNDED')),
  total_minor bigint not null check (total_minor > 0),
  fulfilment text not null check (fulfilment in ('PICKUP','DELIVERY','SERVICE')),
  address text,
  phone text,
  preferred_date date,
  note text,
  created_at timestamptz not null default now()
);
create index orders_buyer on orders(buyer_id, created_at desc);
create index orders_business on orders(business_id, created_at desc);
create table order_items (
  order_id uuid not null references orders(id) on delete cascade,
  listing_id uuid references listings(id) on delete set null,
  title text not null,
  unit_price_minor bigint not null,
  quantity int not null check (quantity > 0)
);
create table reviews (
  id uuid primary key default gen_random_uuid(),
  order_id uuid not null unique references orders(id) on delete cascade,
  business_id uuid not null references businesses(id) on delete cascade,
  author_id uuid references users(id) on delete set null,
  rating int not null check (rating between 1 and 5),
  body text,
  hidden boolean not null default false,
  created_at timestamptz not null default now()
);
create table payments (
  id uuid primary key default gen_random_uuid(),
  order_id uuid not null references orders(id) on delete cascade,
  provider text not null,
  link_id text not null unique,
  url text not null,
  amount_minor bigint not null,
  status text not null default 'CREATED' check (status in ('CREATED','PAID')),
  created_at timestamptz not null default now(),
  paid_at timestamptz
);

alter table reports drop constraint reports_target_type_check;
alter table reports add constraint reports_target_type_check
  check (target_type in ('POST','COMMENT','PLACE','OBSERVATION','LISTING','REVIEW'));

-- CSR allocations are records only; no money moves through Greenviya.
create table csr_programmes (
  id uuid primary key default gen_random_uuid(),
  org_id uuid not null references organizations(id) on delete cascade,
  name text not null,
  objective text not null,
  budget_minor bigint check (budget_minor >= 0),
  starts_on date not null,
  ends_on date not null check (ends_on >= starts_on),
  created_at timestamptz not null default now()
);
create table csr_projects (
  programme_id uuid not null references csr_programmes(id) on delete cascade,
  project_id uuid not null references projects(id) on delete cascade,
  status text not null default 'REQUESTED' check (status in ('REQUESTED','ACCEPTED','DECLINED')),
  allocated_minor bigint check (allocated_minor >= 0),
  primary key (programme_id, project_id)
);
