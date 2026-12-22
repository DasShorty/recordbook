-- Baseline of the schema that Hibernate (ddl-auto=update) used to maintain.
--
-- Written to be idempotent so the same file works on both
--   * an empty database (creates everything), and
--   * an existing production database (creates what is missing, changes no data).
-- Existing tables are never dropped or rewritten; columns that older versions of the
-- application never had are added, and columns that are no longer mapped (e.g. days.text) are left alone.

CREATE TABLE IF NOT EXISTS users
(
    id        uuid         NOT NULL PRIMARY KEY,
    enabled   boolean,
    expired   boolean,
    locked    boolean,
    authority varchar(255),
    email     varchar(255) NOT NULL UNIQUE,
    forename  varchar(255),
    password  varchar(255) NOT NULL,
    surname   varchar(255),
    user_type varchar(255)
);

CREATE TABLE IF NOT EXISTS days
(
    id                uuid NOT NULL PRIMARY KEY,
    date              date NOT NULL,
    hours             int DEFAULT 0,
    minutes           int DEFAULT 0,
    presence          varchar(255),
    presence_location varchar(255)
);

CREATE TABLE IF NOT EXISTS weeks
(
    id                    uuid    NOT NULL PRIMARY KEY,
    calendar_week         integer NOT NULL,
    year                  integer NOT NULL,
    locked                boolean NOT NULL DEFAULT false,
    text                  text,
    signed_from_trainer_id uuid CONSTRAINT fk_weeks_signed_from_trainer REFERENCES users,
    CONSTRAINT uk_week_id_calendarweek_year UNIQUE (id, calendar_week, year)
);

CREATE TABLE IF NOT EXISTS books
(
    id         uuid NOT NULL PRIMARY KEY,
    trainee_id uuid CONSTRAINT fk_books_trainee REFERENCES users,
    trainer_id uuid CONSTRAINT fk_books_trainer REFERENCES users
);

CREATE TABLE IF NOT EXISTS books_weeks
(
    book_id  uuid NOT NULL CONSTRAINT fk_books_weeks_book REFERENCES books,
    weeks_id uuid NOT NULL CONSTRAINT fk_books_weeks_week REFERENCES weeks
);

CREATE TABLE IF NOT EXISTS week_days
(
    week_id uuid NOT NULL CONSTRAINT fk_week_days_week REFERENCES weeks,
    day_id  uuid NOT NULL CONSTRAINT fk_week_days_day REFERENCES days
);

-- Columns that databases created by older application versions may still lack
-- (e.g. days.minutes and weeks.locked were added later). No-ops everywhere else.
ALTER TABLE users ADD COLUMN IF NOT EXISTS enabled boolean;
ALTER TABLE users ADD COLUMN IF NOT EXISTS expired boolean;
ALTER TABLE users ADD COLUMN IF NOT EXISTS locked boolean;
ALTER TABLE users ADD COLUMN IF NOT EXISTS authority varchar(255);
ALTER TABLE users ADD COLUMN IF NOT EXISTS forename varchar(255);
ALTER TABLE users ADD COLUMN IF NOT EXISTS surname varchar(255);
ALTER TABLE users ADD COLUMN IF NOT EXISTS user_type varchar(255);

ALTER TABLE days ADD COLUMN IF NOT EXISTS hours int DEFAULT 0;
ALTER TABLE days ADD COLUMN IF NOT EXISTS minutes int DEFAULT 0;
ALTER TABLE days ADD COLUMN IF NOT EXISTS presence varchar(255);
ALTER TABLE days ADD COLUMN IF NOT EXISTS presence_location varchar(255);

ALTER TABLE weeks ADD COLUMN IF NOT EXISTS locked boolean DEFAULT false;
ALTER TABLE weeks ADD COLUMN IF NOT EXISTS text text;
ALTER TABLE weeks ADD COLUMN IF NOT EXISTS signed_from_trainer_id uuid;

ALTER TABLE books ADD COLUMN IF NOT EXISTS trainee_id uuid;
ALTER TABLE books ADD COLUMN IF NOT EXISTS trainer_id uuid;

-- Enum value checks. Hibernate never updates these, so an old production database can carry
-- an outdated list. They are recreated with the current values as NOT VALID: new and changed rows
-- are checked, existing rows are not scanned, so a legacy value can never make this migration fail.
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_authority_check;
ALTER TABLE users ADD CONSTRAINT users_authority_check
    CHECK (authority IN ('TRAINEE', 'TRAINER', 'COMPANY', 'ADMINISTRATOR', 'NONE')) NOT VALID;
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_user_type_check;
ALTER TABLE users ADD CONSTRAINT users_user_type_check
    CHECK (user_type IN ('TRAINEE', 'TRAINER')) NOT VALID;
ALTER TABLE days DROP CONSTRAINT IF EXISTS days_presence_check;
ALTER TABLE days ADD CONSTRAINT days_presence_check
    CHECK (presence IN ('PRESENT', 'VACATION', 'COMPENSATORY_TIME', 'ABSENCE')) NOT VALID;
ALTER TABLE days DROP CONSTRAINT IF EXISTS days_presence_location_check;
ALTER TABLE days ADD CONSTRAINT days_presence_location_check
    CHECK (presence_location IN ('WORK', 'SCHOOL', 'GUIDANCE', 'SICKNESS')) NOT VALID;
