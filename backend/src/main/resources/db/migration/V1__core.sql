create table users (
  id uuid primary key default gen_random_uuid(),
  email text not null,
  password_hash text not null,
  display_name text not null,
  created_at timestamptz not null default now()
);
create unique index users_email_uq on users (lower(email));

create table profiles (
  user_id uuid primary key references users(id) on delete cascade,
  personas text not null default '',
  language text not null default 'en',
  time_zone text not null default 'Asia/Kolkata',
  units text not null default 'METRIC' check (units in ('METRIC','IMPERIAL')),
  currency text not null default 'INR',
  location_name text,
  latitude double precision check (latitude between -90 and 90),
  longitude double precision check (longitude between -180 and 180),
  experience text check (experience in ('NONE','BEGINNER','INTERMEDIATE','EXPERT')),
  space_type text check (space_type in ('INDOOR','BALCONY','TERRACE','OUTDOOR')),
  space_area_sqm double precision check (space_area_sqm >= 0),
  sunlight text check (sunlight in ('LOW','PARTIAL','FULL')),
  soil_type text,
  water_availability text check (water_availability in ('SCARCE','MODERATE','ABUNDANT')),
  budget double precision check (budget >= 0),
  minutes_per_week int check (minutes_per_week >= 0),
  interests text not null default '',
  goals text not null default '',
  has_children boolean not null default false,
  has_pets boolean not null default false,
  onboarded boolean not null default false
);

create table refresh_tokens (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references users(id) on delete cascade,
  family_id uuid not null,
  token_hash text not null unique,
  expires_at timestamptz not null,
  used_at timestamptz,
  revoked boolean not null default false,
  created_at timestamptz not null default now()
);
create index refresh_tokens_family on refresh_tokens(family_id);

create table audit_logs (
  id bigserial primary key,
  user_id uuid,
  action text not null,
  detail text,
  created_at timestamptz not null default now()
);

create table species (
  id uuid primary key default gen_random_uuid(),
  common_name text not null,
  scientific_name text not null unique,
  family text not null,
  regional_names text not null default '',
  category text not null,
  native_range text not null,
  sunlight text not null check (sunlight in ('LOW','PARTIAL','FULL')),
  water_interval_days int not null check (water_interval_days > 0),
  fertilize_interval_days int,
  prune_interval_days int,
  difficulty text not null check (difficulty in ('EASY','MODERATE','HARD')),
  min_temp_c double precision,
  max_temp_c double precision,
  min_pot_litres double precision,
  edible boolean not null default false,
  pollinator_friendly boolean not null default false,
  toxic_to_pets boolean,
  toxic_to_humans boolean,
  toxicity_note text,
  sow_months text not null default '',
  description text not null,
  review_status text not null default 'UNREVIEWED' check (review_status in ('UNREVIEWED','EXPERT_REVIEWED'))
);

create table gardens (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  description text,
  garden_type text not null,
  location_name text,
  latitude double precision check (latitude between -90 and 90),
  longitude double precision check (longitude between -180 and 180),
  area_sqm double precision check (area_sqm >= 0),
  sunlight text not null default 'PARTIAL' check (sunlight in ('LOW','PARTIAL','FULL')),
  soil_info text,
  water_source text,
  created_at timestamptz not null default now()
);

create table garden_members (
  garden_id uuid not null references gardens(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  role text not null check (role in ('OWNER','EDITOR','VIEWER')),
  primary key (garden_id, user_id)
);
create index garden_members_user on garden_members(user_id);

create table garden_invitations (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  email text not null,
  role text not null check (role in ('EDITOR','VIEWER')),
  code_hash text not null unique,
  expires_at timestamptz not null,
  accepted_at timestamptz
);

create table plants (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  species_id uuid references species(id),
  nickname text not null,
  acquired_on date,
  planted_on date,
  purchase_cost double precision check (purchase_cost >= 0),
  source_nursery text,
  location_note text,
  container_litres double precision check (container_litres > 0),
  soil_mix text,
  notes text,
  status text not null default 'ACTIVE' check (status in ('ACTIVE','HARVESTED','LOST','GIVEN_AWAY')),
  created_at timestamptz not null default now()
);
create index plants_garden on plants(garden_id);

create table care_events (
  id uuid primary key default gen_random_uuid(),
  plant_id uuid not null references plants(id) on delete cascade,
  user_id uuid references users(id) on delete set null,
  event_type text not null,
  occurred_at timestamptz not null default now(),
  note text,
  quantity double precision,
  unit text,
  client_ref text,
  unique (plant_id, client_ref)
);
create index care_events_plant on care_events(plant_id, occurred_at desc);

create table growth_measurements (
  id uuid primary key default gen_random_uuid(),
  plant_id uuid not null references plants(id) on delete cascade,
  measured_on date not null,
  height_cm double precision check (height_cm >= 0),
  spread_cm double precision check (spread_cm >= 0),
  note text
);

create table care_schedules (
  id uuid primary key default gen_random_uuid(),
  plant_id uuid not null references plants(id) on delete cascade,
  care_type text not null,
  base_interval_days int not null check (base_interval_days > 0),
  adaptive_factor double precision not null default 1.0,
  next_due date not null,
  reason text not null,
  enabled boolean not null default true,
  unique (plant_id, care_type)
);
create index care_schedules_due on care_schedules(next_due) where enabled;

create table tasks (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references users(id) on delete cascade,
  garden_id uuid references gardens(id) on delete cascade,
  title text not null,
  due_on date not null,
  completed_at timestamptz,
  created_at timestamptz not null default now()
);
create index tasks_user_due on tasks(user_id, due_on);

create table journal_entries (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references users(id) on delete cascade,
  garden_id uuid references gardens(id) on delete set null,
  plant_id uuid references plants(id) on delete set null,
  entry_date date not null,
  title text not null,
  body text not null,
  tags text not null default '',
  created_at timestamptz not null default now()
);
create index journal_user on journal_entries(user_id, entry_date desc);

create table notifications (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references users(id) on delete cascade,
  category text not null,
  title text not null,
  body text not null,
  dedupe_key text not null,
  read_at timestamptz,
  created_at timestamptz not null default now(),
  unique (user_id, dedupe_key)
);

create table notification_preferences (
  user_id uuid primary key references users(id) on delete cascade,
  plant_care boolean not null default true,
  weather boolean not null default true,
  quiet_start int not null default 21 check (quiet_start between 0 and 23),
  quiet_end int not null default 7 check (quiet_end between 0 and 23)
);

create table weather_cache (
  location_key text primary key,
  payload text not null,
  fetched_at timestamptz not null default now()
);
