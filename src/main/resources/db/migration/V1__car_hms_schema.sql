CREATE TABLE hikers (
    email text PRIMARY KEY,
    name text NOT NULL,
    phone_number text NOT NULL,
    home_address text NOT NULL,
    date_of_birth date NOT NULL,
    emergency_name text NOT NULL,
    emergency_phone text NOT NULL,
    skill_level text NOT NULL,
    membership_status text NOT NULL,
    legal_guardian_name text,
    certificate_number text,
    certificate_issued_on date,
    certificate_expires_on date,
    organizer_level text,
    CHECK (
        (certificate_number IS NULL AND certificate_issued_on IS NULL
            AND certificate_expires_on IS NULL AND organizer_level IS NULL)
        OR (certificate_number IS NOT NULL AND certificate_issued_on IS NOT NULL
            AND certificate_expires_on IS NOT NULL AND organizer_level IS NOT NULL
            AND certificate_expires_on >= certificate_issued_on)
    )
);

CREATE TABLE credentials (
    email text PRIMARY KEY REFERENCES hikers(email),
    password_hash text NOT NULL
        CHECK (password_hash ~ '^[{]bcrypt[}][$]2[aby][$][0-9]{2}[$][./A-Za-z0-9]{53}$')
);

CREATE TABLE invitations (
    code text PRIMARY KEY,
    consumed_by text REFERENCES hikers(email)
);

CREATE TABLE trails (
    id text PRIMARY KEY,
    name text NOT NULL,
    difficulty text NOT NULL,
    start_location text NOT NULL,
    in_capital_region boolean NOT NULL,
    allows_hiking boolean NOT NULL,
    season_opens date NOT NULL,
    season_closes date NOT NULL,
    source text NOT NULL CHECK (length(btrim(source)) > 0),
    source_updated_at timestamptz,
    replicated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (season_opens <= season_closes)
);
CREATE INDEX trails_name_idx ON trails (upper(name), id);

CREATE TABLE hikes (
    id uuid PRIMARY KEY,
    title text NOT NULL,
    description text NOT NULL,
    trail_id text NOT NULL REFERENCES trails(id),
    organizer_email text NOT NULL REFERENCES hikers(email),
    starts_at timestamptz NOT NULL,
    starts_offset_seconds integer NOT NULL,
    duration_seconds bigint NOT NULL,
    duration_nanos integer NOT NULL CHECK (duration_nanos BETWEEN 0 AND 999999999),
    registration_deadline timestamptz NOT NULL,
    deadline_offset_seconds integer NOT NULL,
    capacity integer NOT NULL CHECK (capacity > 0),
    state text NOT NULL CHECK (state IN ('OPEN', 'FULL', 'CLOSED', 'CANCELLED')),
    cancellation_reason text,
    changed_by text,
    CHECK (duration_seconds >= 0 AND (duration_seconds > 0 OR duration_nanos > 0))
);

CREATE SEQUENCE registration_queue_order;

CREATE TABLE hike_registrations (
    hike_id uuid NOT NULL REFERENCES hikes(id),
    hiker_email text NOT NULL REFERENCES hikers(email),
    registered_at timestamptz NOT NULL,
    registered_offset_seconds integer NOT NULL,
    queue_order bigint NOT NULL DEFAULT nextval('registration_queue_order'),
    status text NOT NULL CHECK (status IN ('CONFIRMED', 'WAITLISTED', 'CANCELLED')),
    changed_by text,
    PRIMARY KEY (hike_id, hiker_email)
);
CREATE INDEX registration_hike_queue_idx ON hike_registrations (hike_id, registered_at, queue_order);
CREATE INDEX registration_hiker_idx ON hike_registrations (hiker_email, registered_at, queue_order);

CREATE TABLE hike_transitions (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    hike_id uuid NOT NULL REFERENCES hikes(id),
    previous_state text,
    new_state text NOT NULL,
    actor_email text,
    reason text,
    changed_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX hike_transitions_history_idx ON hike_transitions (hike_id, id);

CREATE FUNCTION record_hike_transition() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        INSERT INTO hike_transitions (hike_id, new_state, actor_email, reason)
        VALUES (NEW.id, NEW.state, NEW.changed_by, NEW.cancellation_reason);
    ELSIF OLD.state IS DISTINCT FROM NEW.state THEN
        INSERT INTO hike_transitions (hike_id, previous_state, new_state, actor_email, reason)
        VALUES (NEW.id, OLD.state, NEW.state, NEW.changed_by, NEW.cancellation_reason);
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER hikes_record_transition
AFTER INSERT OR UPDATE OF state ON hikes
FOR EACH ROW EXECUTE FUNCTION record_hike_transition();
