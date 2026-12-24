alter table businesses add column delivery_fee_minor bigint not null default 0 check (delivery_fee_minor between 0 and 10000000);
alter table orders add column delivery_fee_minor bigint not null default 0;
alter table orders add column delivery_status text check (delivery_status in ('PREPARING','DISPATCHED','DELIVERED'));
alter table orders add column tracking text;
alter table orders add column completed_at timestamptz;

create table return_requests (
  order_id uuid primary key references orders(id) on delete cascade,
  reason text not null,
  status text not null default 'REQUESTED' check (status in ('REQUESTED','APPROVED','REJECTED','RECEIVED')),
  seller_note text,
  created_at timestamptz not null default now()
);

create table quote_requests (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references businesses(id) on delete cascade,
  buyer_id uuid not null references users(id) on delete cascade,
  details text not null,
  status text not null default 'REQUESTED' check (status in ('REQUESTED','QUOTED','ACCEPTED','DECLINED')),
  price_minor bigint check (price_minor between 100 and 100000000),
  quote_note text,
  valid_until date,
  created_at timestamptz not null default now()
);

alter table iot_devices add column simulated boolean not null default false;
