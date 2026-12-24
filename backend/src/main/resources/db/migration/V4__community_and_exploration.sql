create table groups (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  description text,
  group_type text not null,
  locality text,
  visibility text not null check (visibility in ('PUBLIC','PRIVATE')),
  join_code_hash text,
  created_at timestamptz not null default now()
);

create table group_members (
  group_id uuid not null references groups(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  role text not null check (role in ('OWNER','MODERATOR','MEMBER')),
  joined_at timestamptz not null default now(),
  primary key (group_id, user_id)
);
create index group_members_user on group_members(user_id);

create table group_bans (
  group_id uuid not null references groups(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  primary key (group_id, user_id)
);

create table posts (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references groups(id) on delete cascade,
  author_id uuid not null references users(id) on delete cascade,
  kind text not null check (kind in ('UPDATE','QUESTION','ANNOUNCEMENT','EXCHANGE')),
  body text not null,
  hidden boolean not null default false,
  created_at timestamptz not null default now()
);
create index posts_group on posts(group_id, created_at desc);

create table comments (
  id uuid primary key default gen_random_uuid(),
  post_id uuid not null references posts(id) on delete cascade,
  author_id uuid not null references users(id) on delete cascade,
  body text not null,
  hidden boolean not null default false,
  created_at timestamptz not null default now()
);
create index comments_post on comments(post_id, created_at);

create table post_likes (
  post_id uuid not null references posts(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  primary key (post_id, user_id)
);

create table follows (
  follower_id uuid not null references users(id) on delete cascade,
  followed_id uuid not null references users(id) on delete cascade,
  primary key (follower_id, followed_id),
  check (follower_id <> followed_id)
);

create table blocks (
  blocker_id uuid not null references users(id) on delete cascade,
  blocked_id uuid not null references users(id) on delete cascade,
  primary key (blocker_id, blocked_id),
  check (blocker_id <> blocked_id)
);

create table reports (
  id uuid primary key default gen_random_uuid(),
  reporter_id uuid not null references users(id) on delete cascade,
  target_type text not null check (target_type in ('POST','COMMENT','PLACE','OBSERVATION')),
  target_id uuid not null,
  reason text not null,
  resolved boolean not null default false,
  created_at timestamptz not null default now(),
  unique (reporter_id, target_type, target_id)
);

create table proposals (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references groups(id) on delete cascade,
  author_id uuid references users(id) on delete set null,
  title text not null,
  details text not null,
  space_description text,
  estimated_budget double precision check (estimated_budget >= 0),
  currency text not null,
  status text not null default 'OPEN' check (status in ('OPEN','APPROVED','DECLINED')),
  approved_by_name text,
  approved_on date,
  approval_reference text,
  created_at timestamptz not null default now()
);

create table proposal_votes (
  proposal_id uuid not null references proposals(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  in_favour boolean not null,
  primary key (proposal_id, user_id)
);

create table group_tasks (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references groups(id) on delete cascade,
  title text not null,
  due_on date,
  assignee_id uuid references users(id) on delete set null,
  status text not null default 'TODO' check (status in ('TODO','DOING','DONE'))
);

create table group_events (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references groups(id) on delete cascade,
  title text not null,
  starts_at timestamptz not null,
  meeting_point text,
  safety_notes text
);

create table event_rsvps (
  event_id uuid not null references group_events(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  primary key (event_id, user_id)
);

create table group_expenses (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references groups(id) on delete cascade,
  paid_by uuid references users(id) on delete set null,
  spent_on date not null,
  description text not null,
  amount double precision not null check (amount > 0),
  currency text not null
);

create table shared_items (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references groups(id) on delete cascade,
  owner_id uuid not null references users(id) on delete cascade,
  name text not null,
  category text not null check (category in ('TOOL','SEED','PLANT','COMPOST','OTHER')),
  borrower_id uuid references users(id) on delete set null
);

create table places (
  id uuid primary key default gen_random_uuid(),
  created_by uuid references users(id) on delete set null,
  name text not null,
  category text not null,
  description text not null,
  locality text,
  latitude double precision not null check (latitude between -90 and 90),
  longitude double precision not null check (longitude between -180 and 180),
  accessibility text,
  visiting_info text,
  hidden boolean not null default false,
  created_at timestamptz not null default now()
);

create table place_favourites (
  place_id uuid not null references places(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  primary key (place_id, user_id)
);

create table place_visits (
  id uuid primary key default gen_random_uuid(),
  place_id uuid not null references places(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  visited_on date not null,
  note text
);

create table observations (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references users(id) on delete cascade,
  taxon_group text not null,
  name text,
  observed_at timestamptz not null,
  latitude double precision check (latitude between -90 and 90),
  longitude double precision check (longitude between -180 and 180),
  habitat text,
  notes text,
  file_key text unique,
  shared boolean not null default false,
  sensitive boolean not null default false,
  hidden boolean not null default false,
  created_at timestamptz not null default now()
);
create index observations_user on observations(user_id, observed_at desc);
create trigger observations_queue_file_deletion after delete on observations
  for each row when (old.file_key is not null) execute function queue_file_deletion();

create table identifications (
  observation_id uuid not null references observations(id) on delete cascade,
  user_id uuid not null references users(id) on delete cascade,
  name text not null,
  created_at timestamptz not null default now(),
  primary key (observation_id, user_id)
);

-- A short starter list. Public locations are coarse for every species; these are hidden completely.
create table sensitive_taxa (term text primary key);
insert into sensitive_taxa(term) values
  ('gyps indicus'),('indian vulture'),('ardeotis nigriceps'),('great indian bustard'),('panthera tigris'),('tiger'),
  ('elephas maximus'),('asian elephant'),('manis crassicaudata'),('indian pangolin'),('pangolin'),
  ('rhinoceros unicornis'),('indian rhinoceros'),('pterocarpus santalinus'),('red sanders'),
  ('santalum album'),('sandalwood'),('geochelone elegans'),('indian star tortoise');

create table courses (
  id uuid primary key default gen_random_uuid(),
  slug text not null unique,
  title text not null,
  level text not null check (level in ('BEGINNER','INTERMEDIATE','ADVANCED')),
  summary text not null,
  review_status text not null default 'UNREVIEWED' check (review_status in ('UNREVIEWED','EXPERT_REVIEWED'))
);
create table lessons (
  id uuid primary key default gen_random_uuid(),
  course_id uuid not null references courses(id) on delete cascade,
  position int not null,
  title text not null,
  body text not null,
  unique (course_id, position)
);
create table quiz_questions (
  id uuid primary key default gen_random_uuid(),
  course_id uuid not null references courses(id) on delete cascade,
  position int not null,
  question text not null,
  options text not null,
  correct_index int not null,
  unique (course_id, position)
);
create table lesson_progress (
  user_id uuid not null references users(id) on delete cascade,
  lesson_id uuid not null references lessons(id) on delete cascade,
  completed_at timestamptz not null default now(),
  primary key (user_id, lesson_id)
);
create table quiz_attempts (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references users(id) on delete cascade,
  course_id uuid not null references courses(id) on delete cascade,
  score int not null,
  total int not null,
  created_at timestamptz not null default now()
);
