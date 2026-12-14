-- What a piece looks and feels like: its pattern and material, from fixed lists, so the stylist can mix
-- them. An import's drafts keep them, and the season, until the piece is accepted.
alter table items add column pattern varchar(20);
alter table items add column material varchar(20);
alter table import_drafts add column pattern varchar(20);
alter table import_drafts add column material varchar(20);
alter table import_drafts add column season varchar(30);
