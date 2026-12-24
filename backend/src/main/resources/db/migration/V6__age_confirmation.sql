-- Existing accounts stay null until the person confirms.
alter table users add column adult_confirmed_at timestamptz;
