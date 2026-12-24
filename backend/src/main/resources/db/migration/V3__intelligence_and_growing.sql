alter table profiles add column ai_consent boolean not null default false;

create table photos (
  id uuid primary key default gen_random_uuid(),
  plant_id uuid not null references plants(id) on delete cascade,
  user_id uuid references users(id) on delete set null,
  file_key text not null unique,
  caption text,
  taken_on date not null,
  created_at timestamptz not null default now()
);
create index photos_plant on photos(plant_id, taken_on);

-- Files are removed by a background job, including rows removed by cascading deletes.
create table file_deletions (file_key text primary key);
create function queue_file_deletion() returns trigger language plpgsql as $$
begin
  insert into file_deletions(file_key) values (old.file_key) on conflict do nothing;
  return old;
end $$;
create trigger photos_queue_file_deletion after delete on photos for each row execute function queue_file_deletion();

create table ai_usage (
  id bigserial primary key,
  user_id uuid not null references users(id) on delete cascade,
  feature text not null,
  provider text not null,
  model text not null,
  input_tokens int,
  output_tokens int,
  succeeded boolean not null default false,
  created_at timestamptz not null default now()
);
create index ai_usage_user on ai_usage(user_id, created_at);

create table ai_messages (
  id bigserial primary key,
  user_id uuid not null references users(id) on delete cascade,
  role text not null check (role in ('user','assistant')),
  content text not null,
  created_at timestamptz not null default now()
);
create index ai_messages_user on ai_messages(user_id, id);

create table health_assessments (
  id uuid primary key default gen_random_uuid(),
  plant_id uuid not null references plants(id) on delete cascade,
  symptoms text not null,
  soil text,
  result text not null,
  created_at timestamptz not null default now()
);

create table harvests (
  id uuid primary key default gen_random_uuid(),
  plant_id uuid not null references plants(id) on delete cascade,
  harvested_on date not null,
  weight_grams double precision not null check (weight_grams > 0),
  estimated_value double precision check (estimated_value >= 0),
  currency text not null
);

create table expenses (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  spent_on date not null,
  category text not null,
  amount double precision not null check (amount > 0),
  currency text not null,
  note text
);

create table soil_tests (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  tested_on date not null,
  ph double precision check (ph between 0 and 14),
  nitrogen double precision check (nitrogen >= 0),
  phosphorus double precision check (phosphorus >= 0),
  potassium double precision check (potassium >= 0),
  note text
);

create table compost_batches (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  method text not null,
  started_on date not null,
  input_kg double precision not null check (input_kg > 0),
  output_kg double precision check (output_kg >= 0),
  completed_on date
);
