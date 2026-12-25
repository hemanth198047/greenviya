create table attachments (
  id uuid primary key default gen_random_uuid(),
  group_id uuid unique references groups(id) on delete cascade,
  listing_id uuid unique references listings(id) on delete cascade,
  business_id uuid unique references businesses(id) on delete cascade,
  tree_id uuid unique references trees(id) on delete cascade,
  ticket_id uuid unique references support_tickets(id) on delete cascade,
  file_key text not null unique,
  created_at timestamptz not null default now(),
  check (num_nonnulls(group_id, listing_id, business_id, tree_id, ticket_id) = 1)
);
create trigger attachments_file_deletion after delete on attachments
  for each row execute function queue_file_deletion();

alter table users add column public_profile boolean not null default false;
alter table users add column bio text;

create table group_challenges (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references groups(id) on delete cascade,
  title text not null,
  metric text not null check (metric in ('CARE','JOURNAL','OBSERVATION')),
  target int not null check (target between 1 and 100000),
  starts_on date not null,
  ends_on date not null,
  created_at timestamptz not null default now(),
  check (ends_on >= starts_on)
);
create table group_challenge_members (
  challenge_id uuid not null references group_challenges(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  primary key (challenge_id, user_id)
);
create table quote_messages (
  id uuid primary key default gen_random_uuid(),
  quote_id uuid not null references quote_requests(id) on delete cascade,
  sender_id uuid not null references users(id) on delete cascade,
  body text not null,
  created_at timestamptz not null default now()
);
