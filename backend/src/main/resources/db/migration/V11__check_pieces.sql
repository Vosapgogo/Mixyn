-- Which pieces of the wardrobe the author wears on an OutfitCHECK: found by the AI, then corrected by hand.
-- recognition: PENDING while the AI looks, DONE, PARTIAL (it saw a piece the wardrobe doesn't have) or
-- FAILED; null for photos taken before this and for those never looked at.
alter table outfit_checks add column recognition varchar(10);

create table outfit_check_pieces (
    check_id bigint not null references outfit_checks (id) on delete cascade,
    item_id bigint not null references items (id) on delete cascade,
    primary key (check_id, item_id)
);
