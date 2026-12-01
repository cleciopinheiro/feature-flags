-- Environments are where flags are evaluated. Each one has its own SDK key, so a
-- leaked development key can never read (or influence) production configuration.
create table environments (
    id         bigserial primary key,
    key        varchar(50)  not null unique,
    name       varchar(100) not null,
    api_key    varchar(80)  not null unique,
    sort_order int          not null default 0
);

create table flags (
    id          bigserial primary key,
    key         varchar(100) not null unique,
    name        varchar(200) not null,
    description text,
    archived    boolean      not null default false,
    version     bigint       not null default 0,
    created_at  timestamptz  not null default now(),
    updated_at  timestamptz  not null default now()
);

-- One row per (flag, environment). Rules are stored as JSONB: they are always read and
-- written together with the configuration, so a separate table would only add joins.
create table flag_environment_configs (
    id                 bigserial primary key,
    flag_id            bigint      not null references flags (id) on delete cascade,
    environment_id     bigint      not null references environments (id) on delete cascade,
    enabled            boolean     not null default false,
    rollout_percentage int         not null default 100
        check (rollout_percentage between 0 and 100),
    rules              jsonb       not null default '[]'::jsonb,
    version            bigint      not null default 0,
    updated_at         timestamptz not null default now(),
    unique (flag_id, environment_id)
);

-- Append-only audit trail: who changed what, where, and the before/after state.
create table audit_events (
    id              bigserial primary key,
    occurred_at     timestamptz  not null default now(),
    actor           varchar(100) not null,
    action          varchar(50)  not null,
    flag_key        varchar(100),
    environment_key varchar(50),
    details         jsonb
);

create index idx_audit_events_occurred_at on audit_events (occurred_at desc);
create index idx_audit_events_flag_key on audit_events (flag_key, occurred_at desc);

insert into environments (key, name, api_key, sort_order)
values ('development', 'Development', 'sdk-dev-' || replace(gen_random_uuid()::text, '-', ''), 1),
       ('staging', 'Staging', 'sdk-stg-' || replace(gen_random_uuid()::text, '-', ''), 2),
       ('production', 'Production', 'sdk-prd-' || replace(gen_random_uuid()::text, '-', ''), 3);
