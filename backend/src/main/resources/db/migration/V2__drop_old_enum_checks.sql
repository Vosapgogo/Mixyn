-- Older databases got checks listing the enum values that existed then, which would refuse newer
-- ones (bags, accessories). The lists live in the Java enums.
alter table items drop constraint if exists items_category_check;
alter table items drop constraint if exists items_type_check;
alter table outfit_pieces drop constraint if exists outfit_pieces_slot_check;
