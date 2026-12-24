alter table courses add column author_id uuid references users(id) on delete set null;
alter table courses add column published boolean not null default true;
alter table lessons add column video_url text;

create table learning_paths (
  id uuid primary key default gen_random_uuid(),
  title text not null,
  summary text not null,
  author_id uuid references users(id) on delete set null
);
create table learning_path_courses (
  path_id uuid not null references learning_paths(id) on delete cascade,
  course_id uuid not null references courses(id) on delete cascade,
  position int not null,
  primary key (path_id, course_id)
);
create table assignments (
  id uuid primary key default gen_random_uuid(),
  course_id uuid not null references courses(id) on delete cascade,
  title text not null,
  instructions text not null
);
create table assignment_submissions (
  assignment_id uuid not null references assignments(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  body text not null,
  feedback text,
  submitted_at timestamptz not null default now(),
  primary key (assignment_id, user_id)
);

alter table kid_profiles add column activities_allowed text not null default 'MEMORY,QUIZ,HUNT,SEED';

alter table profiles add column climate text check (climate in ('TROPICAL','DRY','TEMPERATE','CONTINENTAL','HIGHLAND'));
alter table profiles add column existing_plants text;
create table space_photos (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references users(id) on delete cascade,
  file_key text not null,
  created_at timestamptz not null default now()
);
-- Stored files are removed by the same clean-up queue that plant photos use.
create function queue_space_photo_delete() returns trigger language plpgsql as $$
begin
  insert into file_deletions(file_key) values (old.file_key) on conflict do nothing;
  return old;
end $$;
create trigger space_photos_file after delete on space_photos for each row execute function queue_space_photo_delete();

alter table iot_devices add column accepts_commands boolean not null default false;
alter table iot_devices add column quiet_alert_hours int check (quiet_alert_hours between 1 and 168);
create table sensor_rules (
  id uuid primary key default gen_random_uuid(),
  device_id uuid not null references iot_devices(id) on delete cascade,
  metric text not null check (metric in ('SOIL_MOISTURE','TEMPERATURE','LIGHT')),
  comparison text not null check (comparison in ('ABOVE','BELOW')),
  threshold double precision not null,
  message text not null
);
create table device_commands (
  id uuid primary key default gen_random_uuid(),
  device_id uuid not null references iot_devices(id) on delete cascade,
  seconds int not null check (seconds between 1 and 300),
  created_by uuid references users(id) on delete set null,
  created_at timestamptz not null default now(),
  delivered_at timestamptz,
  done_at timestamptz
);
