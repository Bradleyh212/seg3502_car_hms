ALTER TABLE trails
    ALTER COLUMN difficulty DROP NOT NULL,
    ALTER COLUMN season_opens DROP NOT NULL,
    ALTER COLUMN season_closes DROP NOT NULL,
    ADD COLUMN surface text,
    ADD COLUMN published_season text,
    ADD COLUMN sector text,
    ADD COLUMN zone text,
    ADD COLUMN parking_available boolean,
    ADD COLUMN geometry jsonb;

CREATE TABLE trail_replication (
    source text PRIMARY KEY,
    snapshot_started_at timestamptz NOT NULL,
    last_success_at timestamptz NOT NULL,
    feature_count integer NOT NULL CHECK (feature_count > 0)
);
