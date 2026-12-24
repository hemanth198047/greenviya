-- A client reference lets a phone send a record again after a lost reply without creating it twice.
alter table journal_entries add column client_ref text;
create unique index journal_client_ref on journal_entries(user_id, client_ref);
alter table observations add column client_ref text;
create unique index observations_client_ref on observations(user_id, client_ref);
alter table photos add column client_ref text;
create unique index photos_client_ref on photos(plant_id, client_ref);
alter table tree_checks add column client_ref text;
create unique index tree_checks_client_ref on tree_checks(tree_id, client_ref);
