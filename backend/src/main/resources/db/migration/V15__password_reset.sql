-- "Forgot password?": the one code a user was last mailed, kept only as a hash.
create table password_resets (
    user_id bigint primary key references users (id) on delete cascade,
    code_hash varchar(72) not null,
    expires_at timestamp(6) with time zone not null,
    attempts int not null
);
