-- A group's own picture, chosen by its owner; the file name under /images, like a profile photo.
alter table friend_groups add column avatar_file varchar(255);
