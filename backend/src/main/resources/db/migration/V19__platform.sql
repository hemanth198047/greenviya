alter table plants add column version int not null default 0;

create table staff_roles (
  user_id uuid not null references users(id) on delete cascade,
  role text not null check (role in ('SUPPORT','MODERATION','CONTENT')),
  primary key (user_id, role)
);

-- Replies to identical requests from the same person, kept for a day.
create table ai_cache (
  key text primary key,
  user_id uuid not null references users(id) on delete cascade,
  reply text not null,
  created_at timestamptz not null default now()
);
