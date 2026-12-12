PRAGMA foreign_keys = ON;

BEGIN;

INSERT INTO conveyor (conveyor_id, designation) VALUES (1, 'ЛК-01');

INSERT INTO parameter_type (parameter_id, code, name, unit) VALUES
    (1, 'temperature', 'Температура двигателя', '°C'),
    (2, 'load', 'Нагрузка электропривода', '%'),
    (3, 'speed', 'Скорость ленты', 'м/с');

INSERT INTO controlled_parameter (control_id, conveyor_id, parameter_id, lower_bound, upper_bound) VALUES
    (1, 1, 1, 0.0, 80.0),
    (2, 1, 2, 0.0, 90.0),
    (3, 1, 3, 0.5, 2.0);

-- Наблюдения 1–4 взяты из примера КТ2. У 4 и 5 совпадает время, у 6 нет нагрузки.
INSERT INTO observation (observation_id, conveyor_id, observed_at) VALUES
    (1, 1, '2026-10-21T10:10:00'),
    (2, 1, '2026-10-21T10:00:00'),
    (3, 1, '2026-10-21T10:05:00'),
    (4, 1, '2026-10-21T10:15:00'),
    (5, 1, '2026-10-21T10:15:00'),
    (6, 1, '2026-10-21T10:20:00');

INSERT INTO reading (reading_id, observation_id, control_id, value) VALUES
    (1, 1, 1, 86.0), (2, 1, 2, 95.0), (3, 1, 3, 1.2),
    (4, 2, 1, 60.0), (5, 2, 2, 65.0), (6, 2, 3, 1.5),
    (7, 3, 1, 80.0), (8, 3, 2, 90.0), (9, 3, 3, 2.0),
    (10, 4, 1, 67.0), (11, 4, 2, 75.0), (12, 4, 3, 0.3),
    (13, 5, 1, 0.0), (14, 5, 2, 0.0), (15, 5, 3, 0.5),
    (16, 6, 1, 86.0), (17, 6, 3, 1.3);

-- Таблицу deviation заполняет программа по результатам проверки наблюдений.

COMMIT;
