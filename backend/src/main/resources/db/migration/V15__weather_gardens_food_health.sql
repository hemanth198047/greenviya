alter table gardens add column soil_type text check (soil_type in ('SANDY','LOAMY','CLAY','POTTING_MIX'));
alter table plants add column growth_stage text check (growth_stage in ('SEEDLING','YOUNG','MATURE','DORMANT'));
alter table species add column fragrant boolean not null default false;
alter table species add column privacy_screen boolean not null default false;
-- Starter flags from general horticultural knowledge. Like the rest of the catalogue these are unreviewed.
update species set fragrant = true where scientific_name ilike any (array['Jasminum%','Ocimum%','Mentha%','Rosa%','Plumeria%','Cymbopogon%','Murraya%']);
update species set privacy_screen = true where scientific_name ilike any (array['Bambusa%','Murraya%','Hibiscus%','Nerium%','Duranta%']);

alter table health_assessments add column outcome text check (outcome in ('RECOVERED','BETTER','SAME','WORSE','LOST'));
alter table health_assessments add column outcome_note text;
alter table health_assessments add column followed_up_on date;

create table expert_consultations (
  id uuid primary key default gen_random_uuid(),
  plant_id uuid not null references plants(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  question text not null,
  expert_id uuid references users(id) on delete set null,
  answer text,
  created_at timestamptz not null default now(),
  answered_at timestamptz
);

create table garden_zones (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  name text not null,
  sunlight text not null check (sunlight in ('LOW','PARTIAL','FULL')),
  sun_hours double precision check (sun_hours between 0 and 16),
  note text
);
create table garden_equipment (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  name text not null,
  quantity int not null check (quantity > 0),
  note text
);
create table garden_photos (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  file_key text not null unique,
  caption text,
  taken_on date not null,
  created_at timestamptz not null default now()
);
create trigger garden_photos_file_deletion after delete on garden_photos
  for each row execute function queue_file_deletion();

create table microgreen_batches (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  crop text not null,
  sown_on date not null,
  harvested_on date,
  yield_grams double precision check (yield_grams >= 0)
);
create table seed_lots (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  crop text not null,
  saved_on date not null,
  quantity_note text,
  germination_percent int check (germination_percent between 0 and 100)
);
create table bed_plantings (
  id uuid primary key default gen_random_uuid(),
  garden_id uuid not null references gardens(id) on delete cascade,
  bed text not null,
  crop_family text not null,
  crop text not null,
  planted_on date not null
);

insert into courses(slug,title,level,summary) values ('rainwater-and-saving-water','Saving water, step by step','BEGINNER','Catch rain and lose less of the water you give.');
insert into lessons(course_id,position,title,body) select id,1,'Step 1: find your rain','Look at where water runs off your roof or balcony when it rains. Check that you are allowed to collect it where you live.' from courses where slug='rainwater-and-saving-water';
insert into lessons(course_id,position,title,body) select id,2,'Step 2: collect safely','Use a covered container so that mosquitoes cannot breed and children and animals cannot fall in. Let the first dirty runoff drain away. Use the water on soil, not for drinking.' from courses where slug='rainwater-and-saving-water';
insert into lessons(course_id,position,title,body) select id,3,'Step 3: lose less','Water in the early morning, aim at the soil, and cover bare soil with mulch such as dry leaves.' from courses where slug='rainwater-and-saving-water';
