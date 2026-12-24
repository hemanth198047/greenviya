alter table users add column expert_field text;

-- Null ecosystem means the site has not been assessed; nothing can be planted on it until it is.
alter table sites add column ecosystem text check (ecosystem in
  ('DEGRADED','FARMLAND','URBAN','SCRUB','NATURAL_FOREST','GRASSLAND','WETLAND','OTHER'));
alter table sites add column land_history text;
alter table sites add column existing_vegetation text;
alter table sites add column threats text;
alter table sites add column annual_rainfall_mm int check (annual_rainfall_mm between 0 and 12000);
alter table sites add column permission text check (permission in ('OWNED','GRANTED','PENDING','UNKNOWN'));
alter table sites add column permission_reference text;

create table site_reviews (
  id uuid primary key default gen_random_uuid(),
  site_id uuid not null references sites(id) on delete cascade,
  requested_by uuid references users(id) on delete set null,
  justification text not null,
  status text not null default 'REQUESTED' check (status in ('REQUESTED','APPROVED','REJECTED','WITHDRAWN')),
  reviewer_id uuid references users(id) on delete set null,
  reviewer_notes text,
  created_at timestamptz not null default now(),
  decided_at timestamptz
);

alter table trees add column caretaker_id uuid references users(id) on delete set null;
alter table trees add column replaces_tree_id uuid unique references trees(id) on delete set null;

create table tree_events (
  id uuid primary key default gen_random_uuid(),
  tree_id uuid not null references trees(id) on delete cascade,
  event_type text not null check (event_type in ('WATERED','MULCHED','FERTILIZED','PROTECTED','PRUNED','PEST_TREATED','OTHER')),
  done_on date not null,
  note text,
  recorded_by uuid references users(id) on delete set null
);

create table tree_ledger (
  id uuid primary key default gen_random_uuid(),
  project_id uuid not null references projects(id) on delete cascade,
  stage text not null check (stage in ('PLEDGED','PURCHASED')),
  quantity int not null check (quantity between 1 and 1000000),
  recorded_on date not null,
  source text not null
);

create table milestones (
  id uuid primary key default gen_random_uuid(),
  project_id uuid not null references projects(id) on delete cascade,
  title text not null,
  due_on date,
  depends_on uuid references milestones(id) on delete set null,
  completed_on date
);

create table risks (
  id uuid primary key default gen_random_uuid(),
  project_id uuid not null references projects(id) on delete cascade,
  title text not null,
  likelihood text not null check (likelihood in ('LOW','MEDIUM','HIGH')),
  impact text not null check (impact in ('LOW','MEDIUM','HIGH')),
  mitigation text,
  closed boolean not null default false
);

create table volunteer_profiles (
  user_id uuid primary key references users(id) on delete cascade,
  skills text not null default '',
  availability text not null default '',
  locality text not null default ''
);

create table activity_tasks (
  id uuid primary key default gen_random_uuid(),
  activity_id uuid not null references activities(id) on delete cascade,
  title text not null,
  equipment text,
  assignee_id uuid references users(id) on delete set null,
  done boolean not null default false
);
