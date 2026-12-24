alter table users add column mfa_secret text;
alter table users add column mfa_enabled boolean not null default false;
alter table users add column mfa_last_step bigint;
create table mfa_recovery_codes (
  user_id uuid not null references users(id) on delete cascade,
  code_hash text not null,
  primary key (user_id, code_hash)
);

alter table subscription_payments add column plan text not null default 'PLUS'
  check (plan in ('PLUS','FAMILY','PROFESSIONAL','COMMUNITY','ENTERPRISE'));

-- What a seller has paid the platform, recorded by an administrator. Greenviya does not move this money.
create table commission_settlements (
  business_id uuid not null references businesses(id) on delete cascade,
  month date not null,
  amount_minor bigint not null check (amount_minor >= 0),
  reference text,
  settled_at timestamptz not null default now(),
  primary key (business_id, month)
);
