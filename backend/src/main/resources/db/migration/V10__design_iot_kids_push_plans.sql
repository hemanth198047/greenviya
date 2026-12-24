alter table users add column plan text not null default 'FREE' check (plan in ('FREE','PLUS'));

create table garden_designs (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  name text not null,
  width_m double precision not null check (width_m between 0.5 and 200),
  depth_m double precision not null check (depth_m between 0.5 and 200),
  items text not null,
  updated_at timestamptz not null default now()
);

create table push_tokens (
  token text primary key,
  user_id uuid not null references users(id) on delete cascade
);

create table iot_devices (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  name text not null,
  key_hash text not null unique,
  min_soil_moisture double precision check (min_soil_moisture between 0 and 100),
  last_seen_at timestamptz
);
create table sensor_readings (
  id bigserial primary key,
  device_id uuid not null references iot_devices(id) on delete cascade,
  metric text not null check (metric in ('SOIL_MOISTURE','TEMPERATURE','LIGHT')),
  value double precision not null,
  recorded_at timestamptz not null default now()
);
create index sensor_readings_device on sensor_readings(device_id, metric, recorded_at desc);

-- Child profiles belong to an adult's account. Children have no sign-in; only a nickname and age band are kept.
create table kid_profiles (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references users(id) on delete cascade,
  nickname text not null,
  age_band text not null check (age_band in ('UNDER_6','6_TO_9','10_TO_12'))
);
create table kid_activities (
  kid_id uuid not null references kid_profiles(id) on delete cascade,
  activity text not null check (activity in ('MEMORY','QUIZ','HUNT','SEED')),
  completed_on date not null default current_date,
  primary key (kid_id, activity, completed_on)
);
