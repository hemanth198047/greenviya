alter table garden_designs add column background_photo_id uuid references garden_photos(id) on delete set null;
create table companion_pairs (
  id uuid primary key default gen_random_uuid(),
  plant_a uuid not null references species(id) on delete cascade,
  plant_b uuid not null references species(id) on delete cascade,
  relation text not null check (relation in ('GOOD','AVOID')),
  reason text not null,
  author_id uuid references users(id) on delete set null,
  unique (plant_a, plant_b)
);
create table garden_goals (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  title text not null,
  target int not null check (target > 0),
  progress int not null default 0 check (progress >= 0),
  due_on date
);

create table direct_messages (
  id uuid primary key default gen_random_uuid(),
  sender_id uuid not null references users(id) on delete cascade,
  recipient_id uuid not null references users(id) on delete cascade,
  body text not null,
  created_at timestamptz not null default now(),
  read_at timestamptz
);
create index direct_messages_pair on direct_messages(recipient_id, sender_id, created_at);
create table post_photos (
  post_id uuid primary key references posts(id) on delete cascade,
  file_key text not null unique
);
create trigger post_photos_file_deletion after delete on post_photos
  for each row execute function queue_file_deletion();
create table proposal_photos (
  proposal_id uuid primary key references proposals(id) on delete cascade,
  file_key text not null unique
);
create trigger proposal_photos_file_deletion after delete on proposal_photos
  for each row execute function queue_file_deletion();
create table exchange_requests (
  id uuid primary key default gen_random_uuid(),
  post_id uuid not null references posts(id) on delete cascade,
  requester_id uuid not null references users(id) on delete cascade,
  message text not null,
  status text not null default 'REQUESTED' check (status in ('REQUESTED','ACCEPTED','DECLINED','COMPLETED')),
  created_at timestamptz not null default now(),
  unique (post_id, requester_id)
);

alter table businesses add column qualification text;
alter table businesses add column qualification_verified boolean not null default false;
alter table businesses add column latitude double precision check (latitude between -90 and 90);
alter table businesses add column longitude double precision check (longitude between -180 and 180);
create table restricted_taxa (
  term text primary key,
  reason text not null
);
create table service_slots (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references businesses(id) on delete cascade,
  starts_at timestamptz not null,
  minutes int not null check (minutes between 15 and 480),
  booked_by uuid references users(id) on delete set null,
  note text
);
alter table orders add column commission_minor bigint;

alter table users drop constraint users_plan_check;
alter table users add constraint users_plan_check
  check (plan in ('FREE','PLUS','FAMILY','PROFESSIONAL','COMMUNITY','ENTERPRISE'));

alter table notification_preferences add column project_tasks boolean not null default true;
alter table notification_preferences add column learning boolean not null default true;
alter table notification_preferences add column orders boolean not null default true;
alter table notification_preferences add column appointments boolean not null default true;
alter table profiles add column analytics_consent boolean not null default false;
