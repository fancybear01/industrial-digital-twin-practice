PRAGMA foreign_keys = ON;

BEGIN;

CREATE TABLE conveyor (
    conveyor_id INTEGER PRIMARY KEY CHECK (conveyor_id > 0),
    designation TEXT NOT NULL UNIQUE CHECK (trim(designation) <> '')
) STRICT;

CREATE TABLE parameter_type (
    parameter_id INTEGER PRIMARY KEY CHECK (parameter_id > 0),
    code TEXT NOT NULL UNIQUE CHECK (trim(code) <> ''),
    name TEXT NOT NULL CHECK (trim(name) <> ''),
    unit TEXT NOT NULL CHECK (trim(unit) <> '')
) STRICT;

CREATE TABLE controlled_parameter (
    control_id INTEGER PRIMARY KEY CHECK (control_id > 0),
    conveyor_id INTEGER NOT NULL REFERENCES conveyor (conveyor_id) ON DELETE RESTRICT,
    parameter_id INTEGER NOT NULL REFERENCES parameter_type (parameter_id) ON DELETE RESTRICT,
    lower_bound REAL NOT NULL CHECK (lower_bound >= -1.7976931348623157e308),
    upper_bound REAL NOT NULL CHECK (upper_bound <= 1.7976931348623157e308),
    UNIQUE (conveyor_id, parameter_id),
    CHECK (lower_bound <= upper_bound)
) STRICT;

CREATE TABLE observation (
    observation_id INTEGER PRIMARY KEY CHECK (observation_id > 0),
    conveyor_id INTEGER NOT NULL REFERENCES conveyor (conveyor_id) ON DELETE RESTRICT,
    observed_at TEXT NOT NULL CHECK (
        substr(observed_at, 1, 4) <> '0000'
        AND strftime('%Y-%m-%dT%H:%M:%S', observed_at, '+0 seconds') IS observed_at
    )
) STRICT;

CREATE TABLE reading (
    reading_id INTEGER PRIMARY KEY CHECK (reading_id > 0),
    observation_id INTEGER NOT NULL REFERENCES observation (observation_id) ON DELETE CASCADE,
    control_id INTEGER NOT NULL REFERENCES controlled_parameter (control_id) ON DELETE RESTRICT,
    value REAL NOT NULL CHECK (value BETWEEN -1.7976931348623157e308 AND 1.7976931348623157e308),
    UNIQUE (observation_id, control_id)
) STRICT;

CREATE TABLE deviation (
    deviation_id INTEGER PRIMARY KEY CHECK (deviation_id > 0),
    reading_id INTEGER NOT NULL UNIQUE REFERENCES reading (reading_id) ON DELETE CASCADE,
    bound_side TEXT NOT NULL CHECK (bound_side IN ('lower', 'upper'))
) STRICT;

CREATE INDEX idx_controlled_parameter_type ON controlled_parameter (parameter_id);
CREATE INDEX idx_observation_conveyor_time ON observation (conveyor_id, observed_at, observation_id);
CREATE INDEX idx_reading_control ON reading (control_id);

-- Наблюдение и настройка параметра должны относиться к одному конвейеру.
CREATE TRIGGER reading_check_conveyor_insert
BEFORE INSERT ON reading
WHEN (SELECT conveyor_id FROM observation WHERE observation_id = NEW.observation_id)
    <> (SELECT conveyor_id FROM controlled_parameter WHERE control_id = NEW.control_id)
BEGIN
    SELECT RAISE(ABORT, 'reading and observation belong to different conveyors');
END;

CREATE TRIGGER reading_check_conveyor_update
BEFORE UPDATE OF observation_id, control_id ON reading
WHEN (SELECT conveyor_id FROM observation WHERE observation_id = NEW.observation_id)
    <> (SELECT conveyor_id FROM controlled_parameter WHERE control_id = NEW.control_id)
BEGIN
    SELECT RAISE(ABORT, 'reading and observation belong to different conveyors');
END;

CREATE TRIGGER observation_keep_conveyor
BEFORE UPDATE OF conveyor_id ON observation
WHEN OLD.conveyor_id <> NEW.conveyor_id
    AND EXISTS (SELECT 1 FROM reading WHERE observation_id = OLD.observation_id)
BEGIN
    SELECT RAISE(ABORT, 'cannot move an observation with readings to another conveyor');
END;

CREATE TRIGGER controlled_parameter_keep_conveyor
BEFORE UPDATE OF conveyor_id ON controlled_parameter
WHEN OLD.conveyor_id <> NEW.conveyor_id
    AND EXISTS (SELECT 1 FROM reading WHERE control_id = OLD.control_id)
BEGIN
    SELECT RAISE(ABORT, 'cannot move a control with readings to another conveyor');
END;

COMMIT;
