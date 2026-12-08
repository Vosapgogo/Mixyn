-- Friends see the photo as it was taken; only the calendar shows the cut-out. So both are kept:
-- photo_file is the photo with its background, image_file the person cut out of it.
alter table outfit_checks add column photo_file varchar(60);
update outfit_checks set photo_file = image_file;
alter table outfit_checks alter column photo_file set not null;
