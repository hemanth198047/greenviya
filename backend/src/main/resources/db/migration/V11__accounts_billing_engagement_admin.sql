alter table users add column email_verified_at timestamptz;
alter table users add column google_sub text unique;
alter table users add column plan_expires_at timestamptz;

create table email_tokens (
  token_hash text primary key,
  user_id uuid not null references users(id) on delete cascade,
  purpose text not null check (purpose in ('VERIFY','RESET')),
  expires_at timestamptz not null,
  created_at timestamptz not null default now()
);

alter table notification_preferences add column email_digest text not null default 'NONE'
  check (email_digest in ('NONE','DAILY','WEEKLY'));
alter table notification_preferences add column last_digest_on date;

create table subscription_payments (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references users(id) on delete cascade,
  link_id text not null unique,
  url text not null,
  amount_minor bigint not null check (amount_minor > 0),
  status text not null default 'CREATED' check (status in ('CREATED','PAID')),
  created_at timestamptz not null default now(),
  paid_at timestamptz,
  period_end timestamptz
);

create table challenges (
  id uuid primary key default gen_random_uuid(),
  title text not null,
  description text not null,
  metric text not null check (metric in ('CARE','JOURNAL','OBSERVATION')),
  target int not null check (target between 1 and 1000),
  starts_on date not null,
  ends_on date not null,
  check (ends_on >= starts_on)
);
create table challenge_members (
  challenge_id uuid not null references challenges(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  primary key (challenge_id, user_id)
);
insert into challenges(title, description, metric, target, starts_on, ends_on) values
('Winter watch', 'Write three journal entries about what changes around you.', 'JOURNAL', 3, '2026-12-01', '2027-02-28'),
('Steady care', 'Record twenty acts of plant care. Any pace is fine.', 'CARE', 20, '2026-12-01', '2027-02-28'),
('Look closer', 'Record five observations of wild living things.', 'OBSERVATION', 5, '2027-01-01', '2027-03-31');

create table support_tickets (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references users(id) on delete cascade,
  subject text not null,
  status text not null default 'OPEN' check (status in ('OPEN','ANSWERED','CLOSED')),
  updated_at timestamptz not null default now()
);
create table ticket_messages (
  id uuid primary key default gen_random_uuid(),
  ticket_id uuid not null references support_tickets(id) on delete cascade,
  from_staff boolean not null,
  body text not null,
  created_at timestamptz not null default now()
);

create table feature_flags (key text primary key, enabled boolean not null default true);
insert into feature_flags(key) values ('community'),('market'),('projects'),('organizations'),('places'),('biodiversity'),('kids'),('ai');

create table articles (
  id uuid primary key default gen_random_uuid(),
  topic text not null,
  title text not null,
  body text not null,
  source text,
  published boolean not null default false,
  updated_at timestamptz not null default now()
);
