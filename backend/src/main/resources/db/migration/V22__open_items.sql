create table login_failures (
  key text primary key,
  since timestamptz not null,
  count int not null
);
create table suspension_appeals (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references users(id) on delete cascade,
  message text not null,
  status text not null default 'OPEN' check (status in ('OPEN','UPHELD','RESTORED')),
  answer text,
  created_at timestamptz not null default now()
);
create unique index one_open_appeal on suspension_appeals(user_id) where status = 'OPEN';
alter table posts add column edited_at timestamptz;
alter table comments add column edited_at timestamptz;
alter table reviews add column seller_reply text;
create table commission_links (
  link_id text primary key,
  business_id uuid not null references businesses(id) on delete cascade,
  month date not null,
  amount_minor bigint not null check (amount_minor > 0),
  url text not null,
  paid_at timestamptz
);
