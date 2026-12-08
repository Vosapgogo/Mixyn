-- A session left unused for months stops working. Existing ones start counting from now.
alter table sessions add column last_used_at timestamp(6) with time zone not null default now();
