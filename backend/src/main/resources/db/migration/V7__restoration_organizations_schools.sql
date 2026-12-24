create table organizations (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  org_type text not null check (org_type in ('COMPANY','NGO','SCHOOL','COLLEGE','GOVERNMENT','COMMUNITY')),
  locality text,
  description text,
  join_code_hash text,
  created_at timestamptz not null default now()
);
create table org_members (
  org_id uuid not null references organizations(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  role text not null check (role in ('OWNER','ADMIN','MEMBER')),
  joined_at timestamptz not null default now(),
  primary key (org_id, user_id)
);

create table projects (
  id uuid primary key default gen_random_uuid(),
  org_id uuid references organizations(id) on delete set null,
  name text not null,
  goal text not null,
  description text,
  category text not null check (category in ('TREE_PLANTING','MINI_FOREST','LAKE','BIODIVERSITY','CLEANUP','SOIL','WATER','OTHER')),
  locality text,
  visibility text not null check (visibility in ('PUBLIC','PRIVATE')),
  status text not null default 'PLANNING' check (status in ('PLANNING','ACTIVE','MAINTENANCE','COMPLETED')),
  target_trees int check (target_trees >= 0),
  created_at timestamptz not null default now()
);
create table project_members (
  project_id uuid not null references projects(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  role text not null check (role in ('LEAD','MANAGER','CHECKER')),
  primary key (project_id, user_id)
);
create table project_updates (
  id uuid primary key default gen_random_uuid(),
  project_id uuid not null references projects(id) on delete cascade,
  author_id uuid references users(id) on delete set null,
  body text not null,
  created_at timestamptz not null default now()
);

-- boundary is a JSON array of [latitude, longitude] pairs. No PostGIS: area is computed by the application.
create table sites (
  id uuid primary key default gen_random_uuid(),
  project_id uuid not null references projects(id) on delete cascade,
  name text not null,
  boundary text not null,
  area_sqm double precision not null check (area_sqm > 0),
  soil_notes text,
  water_source text,
  access_notes text
);
create table forest_plans (
  id uuid primary key default gen_random_uuid(),
  site_id uuid not null references sites(id) on delete cascade,
  name text not null,
  spacing_m double precision not null check (spacing_m > 0),
  usable_percent int not null check (usable_percent between 1 and 100),
  unit_cost double precision check (unit_cost >= 0),
  currency text not null,
  total_trees int not null,
  created_at timestamptz not null default now()
);
create table forest_plan_species (
  plan_id uuid not null references forest_plans(id) on delete cascade,
  species_id uuid references species(id),
  species_name text not null,
  share_percent int not null check (share_percent between 1 and 100),
  trees int not null
);

create table trees (
  id uuid primary key default gen_random_uuid(),
  project_id uuid not null references projects(id) on delete cascade,
  site_id uuid references sites(id) on delete set null,
  species_name text not null,
  tag text not null,
  planted_on date not null,
  latitude double precision check (latitude between -90 and 90),
  longitude double precision check (longitude between -180 and 180),
  created_by uuid references users(id) on delete set null,
  unique (project_id, tag)
);
create table tree_checks (
  id uuid primary key default gen_random_uuid(),
  tree_id uuid not null references trees(id) on delete cascade,
  checked_by uuid references users(id) on delete set null,
  checked_on date not null,
  alive boolean not null,
  health text check (health in ('GOOD','FAIR','POOR')),
  height_cm double precision check (height_cm >= 0),
  notes text,
  created_at timestamptz not null default now()
);
create index tree_checks_tree on tree_checks(tree_id, checked_on desc, created_at desc);

create table activities (
  id uuid primary key default gen_random_uuid(),
  project_id uuid not null references projects(id) on delete cascade,
  title text not null,
  starts_at timestamptz not null,
  meeting_point text,
  safety_notes text,
  capacity int not null check (capacity > 0)
);
create table signups (
  activity_id uuid not null references activities(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  status text not null check (status in ('REGISTERED','WAITLISTED')),
  attended boolean not null default false,
  hours double precision check (hours > 0 and hours <= 24),
  signed_at timestamptz not null default now(),
  primary key (activity_id, user_id)
);

create table impact_claims (
  id uuid primary key default gen_random_uuid(),
  project_id uuid not null references projects(id) on delete cascade,
  claim_type text not null check (claim_type in ('TREES_PLANTED','TREES_ALIVE','AREA_RESTORED_SQM','VOLUNTEER_HOURS','WASTE_COLLECTED_KG')),
  amount double precision not null check (amount > 0),
  period_end date not null,
  method text not null,
  file_key text unique,
  submitted_by uuid references users(id) on delete set null,
  status text not null default 'SELF_REPORTED' check (status in ('SELF_REPORTED','CHECKED','DISPUTED')),
  checked_by_name text,
  checked_at timestamptz,
  check_note text,
  created_at timestamptz not null default now()
);
create trigger claims_queue_file_deletion after delete on impact_claims
  for each row when (old.file_key is not null) execute function queue_file_deletion();

-- Schools: no pupil accounts or names. Classes are tracked by team.
create table school_classes (
  id uuid primary key default gen_random_uuid(),
  org_id uuid not null references organizations(id) on delete cascade,
  name text not null,
  year_label text,
  created_at timestamptz not null default now()
);
create table class_teams (
  id uuid primary key default gen_random_uuid(),
  class_id uuid not null references school_classes(id) on delete cascade,
  name text not null,
  unique (class_id, name)
);
create table class_activities (
  id uuid primary key default gen_random_uuid(),
  class_id uuid not null references school_classes(id) on delete cascade,
  title text not null,
  instructions text,
  due_on date
);
create table team_completions (
  activity_id uuid not null references class_activities(id) on delete cascade,
  team_id uuid not null references class_teams(id) on delete cascade,
  completed_on date not null default current_date,
  primary key (activity_id, team_id)
);
