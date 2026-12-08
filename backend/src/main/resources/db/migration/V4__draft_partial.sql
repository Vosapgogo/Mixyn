-- A piece cut out of a photo of several may be partly hidden in it (under another piece, behind an arm).
alter table import_drafts add column partial boolean not null default false;
