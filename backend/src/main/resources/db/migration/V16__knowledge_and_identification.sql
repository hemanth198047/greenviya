alter table species add column lifespan text;
alter table species add column propagation text;
alter table species add column flowering text;
alter table species add column soil_preference text;
alter table species add column invasive_note text;
alter table species add column reviewed_by uuid references users(id) on delete set null;
alter table species add column reviewed_at timestamptz;
create table species_revisions (
  id uuid primary key default gen_random_uuid(),
  species_id uuid not null references species(id) on delete cascade,
  expert_id uuid references users(id) on delete set null,
  summary text not null,
  created_at timestamptz not null default now()
);

create table topics (
  id uuid primary key default gen_random_uuid(),
  kind text not null check (kind in ('BIRD','BUTTERFLY','INSECT','FUNGUS','MAMMAL','REPTILE','AMPHIBIAN','ECOSYSTEM','SOIL','WATER')),
  title text not null,
  reading_level text not null check (reading_level in ('CHILD','GENERAL','ADVANCED')),
  body text not null,
  references_text text not null,
  author_id uuid references users(id) on delete set null,
  file_key text,
  created_at timestamptz not null default now()
);
create trigger topics_file_deletion after delete on topics
  for each row when (old.file_key is not null) execute function queue_file_deletion();

create table place_photos (
  id uuid primary key default gen_random_uuid(),
  place_id uuid not null references places(id) on delete cascade,
  user_id uuid references users(id) on delete cascade,
  file_key text not null unique,
  created_at timestamptz not null default now()
);
create trigger place_photos_file_deletion after delete on place_photos
  for each row execute function queue_file_deletion();

alter table observations add column verified_name text;
alter table observations add column verified_by uuid references users(id) on delete set null;
