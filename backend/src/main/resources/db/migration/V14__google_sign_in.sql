-- Signing in with Google: the Google account's id, and accounts that have no password of their own.
alter table users add column google_sub varchar(40) unique;
alter table users alter column password_hash drop not null;
