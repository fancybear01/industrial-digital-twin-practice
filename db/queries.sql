PRAGMA foreign_keys = ON;

-- При выполнении проверки внешних ключей ожидается пустой результат.
PRAGMA foreign_key_check;

-- Пороговые значения каждого конвейера.
SELECT c.designation, p.code, p.unit, cp.lower_bound, cp.upper_bound
FROM controlled_parameter AS cp
JOIN conveyor AS c ON c.conveyor_id = cp.conveyor_id
JOIN parameter_type AS p ON p.parameter_id = cp.parameter_id
ORDER BY c.conveyor_id, cp.control_id;

-- Хронология и полнота наблюдений, включая пустые наблюдения.
SELECT c.designation, o.observation_id, o.observed_at,
       COUNT(r.reading_id) AS reading_count,
       (SELECT COUNT(*) FROM controlled_parameter AS cp
        WHERE cp.conveyor_id = o.conveyor_id) AS required_count
FROM observation AS o
JOIN conveyor AS c ON c.conveyor_id = o.conveyor_id
LEFT JOIN reading AS r ON r.observation_id = o.observation_id
GROUP BY o.observation_id
ORDER BY c.conveyor_id, o.observed_at, o.observation_id;

-- Ожидаемые отклонения в полных наблюдениях для сверки с расчётом программы.
WITH complete_observation AS (
    SELECT o.observation_id
    FROM observation AS o
    JOIN controlled_parameter AS cp ON cp.conveyor_id = o.conveyor_id
    LEFT JOIN reading AS r
        ON r.observation_id = o.observation_id AND r.control_id = cp.control_id
    GROUP BY o.observation_id
    HAVING COUNT(*) = COUNT(r.reading_id)
)
SELECT r.reading_id, r.observation_id,
       CASE WHEN r.value < cp.lower_bound THEN 'lower' ELSE 'upper' END AS expected_bound_side
FROM complete_observation AS o
JOIN reading AS r ON r.observation_id = o.observation_id
JOIN controlled_parameter AS cp ON cp.control_id = r.control_id
WHERE r.value < cp.lower_bound OR r.value > cp.upper_bound
ORDER BY r.reading_id;

-- Фактически сохранённые отклонения. Сразу после seed.sql выборка пуста.
SELECT r.reading_id, r.observation_id, d.bound_side
FROM deviation AS d
JOIN reading AS r ON r.reading_id = d.reading_id
ORDER BY r.reading_id;
