# Тестирование КТ4

## Проверка базы данных

Проверки выполнены в SQLite 3.44.2. Команды запускаются из корня проекта.
Для повторения проверки нужен новый файл БД. Если `kt4_check.db` уже существует,
можно указать другое имя в командах.

```text
sqlite3 -bail kt4_check.db ".read db/schema.sql"
sqlite3 -bail kt4_check.db ".read db/seed.sql"
sqlite3 -bail -header -column kt4_check.db ".read db/queries.sql"
```

| № | Сценарий | Ожидаемый результат | Фактический результат | Итог |
|---|---|---|---|---|
| БД-01 | Развернуть схему и загрузить пример | В БД 6 наблюдений, 17 показаний и 0 сохранённых отклонений. `foreign_key_check` не возвращает строк, `integrity_check` возвращает `ok` | Получены значения `6`, `17`, `0`. Нарушений внешних ключей нет, результат `integrity_check` — `ok` | Пройден |
| БД-02 | Проверить порядок и полноту наблюдений | Порядок идентификаторов `2, 3, 1, 4, 5, 6`. У 4 и 5 совпадает время, поэтому они идут по возрастанию идентификатора. У 6 только 2 показания из 3 | Получен порядок `2, 3, 1, 4, 5, 6`. Наблюдения 1–5 содержат по 3 показания, наблюдение 6 — 2 | Пройден |
| БД-03 | Определить ожидаемые отклонения в полных наблюдениях | Показания на точных границах в наблюдениях 3 и 5 допустимы. В расчёт входят только `1 upper`, `2 upper` и `12 lower` | Запрос вернул ровно эти три строки. Показание 16 из неполного наблюдения 6 пропущено | Пройден |
| БД-04 | Вставить повторное показание для пары «наблюдение 1, настройка 1», затем показание для отсутствующего наблюдения | Обе вставки отклоняются | Получены ошибки `UNIQUE` и `FOREIGN KEY` соответственно | Пройден |
| БД-05 | Записать показание с настройкой другого конвейера или перенести существующее показание на такую настройку | Триггер отклоняет вставку и изменение | В обоих случаях получено `reading and observation belong to different conveyors` | Пройден |
| БД-06 | Поменять конвейер у наблюдения или настройки с уже сохранёнными показаниями | Перенос отклоняется | Оба изменения остановлены триггерами | Пройден |
| БД-07 | Ввести перепутанные пределы, неконечное или текстовое показание, недопустимое время либо неверный признак отклонения | Все изменения отклоняются | Для текста в `value` сработала проверка типа, для остальных значений — `CHECK` | Пройден |
| БД-08 | Вставить два отклонения для показания 1, удалить используемую настройку | Дубликат отклоняется, удаление блокируется | Получены ошибки `UNIQUE` и `FOREIGN KEY` соответственно | Пройден |
| БД-09 | Сохранить отклонение для показания 1 и удалить наблюдение 1 внутри транзакции | Удаляются показания наблюдения 1 и связанное отклонение. После отката восстанавливается исходное состояние | После удаления обе выборки дают `0`. Откат восстанавливает три показания, таблица `deviation` снова пуста | Пройден |

Для БД-01 также нужны приведённые ниже запросы.

```sql
PRAGMA foreign_key_check;
PRAGMA integrity_check;
SELECT (SELECT COUNT(*) FROM observation) AS observations,
       (SELECT COUNT(*) FROM reading) AS readings,
       (SELECT COUNT(*) FROM deviation) AS deviations;
```

Для БД-04–БД-08 выполнить каждую проверяемую команду отдельно с включённым
`PRAGMA foreign_keys = ON`, например `sqlite3 -bail -cmd "PRAGMA foreign_keys = ON;" kt4_check.db "INSERT INTO reading VALUES (20, 1, 1, 20);"`.
Для БД-05 и БД-06 сначала выполнить подготовительные вставки на отдельной копии БД.

```sql
-- БД-04
INSERT INTO reading VALUES (20, 1, 1, 20);
INSERT INTO reading VALUES (20, 98, 1, 20);

-- Подготовка к БД-05 и БД-06
INSERT INTO conveyor VALUES (2, 'LK-02');
INSERT INTO controlled_parameter VALUES (4, 2, 1, 0, 80);

-- БД-05
INSERT INTO reading VALUES (20, 1, 4, 30);
UPDATE reading SET control_id = 4 WHERE reading_id = 1;

-- БД-06
UPDATE observation SET conveyor_id = 2 WHERE observation_id = 1;
UPDATE controlled_parameter SET conveyor_id = 2 WHERE control_id = 2;

-- БД-07
UPDATE controlled_parameter SET lower_bound = 100 WHERE control_id = 1;
UPDATE reading SET value = 1e999 WHERE reading_id = 1;
UPDATE reading SET value = 'invalid' WHERE reading_id = 1;
UPDATE observation SET observed_at = '2026-02-29T10:00:00' WHERE observation_id = 1;
UPDATE observation SET observed_at = '2026-10-21T24:00:00' WHERE observation_id = 1;
INSERT INTO deviation (reading_id, bound_side) VALUES (1, 'high');

-- БД-08
INSERT INTO deviation (reading_id, bound_side) VALUES (1, 'upper'), (1, 'upper');
DELETE FROM controlled_parameter WHERE control_id = 1;
```

Для БД-09 выполнить весь блок в одном соединении на БД после загрузки `seed.sql`.

```sql
PRAGMA foreign_keys = ON;
BEGIN;
INSERT INTO deviation (reading_id, bound_side) VALUES (1, 'upper');
DELETE FROM observation WHERE observation_id = 1;
SELECT COUNT(*) FROM reading WHERE observation_id = 1;
SELECT COUNT(*) FROM deviation;
ROLLBACK;
SELECT COUNT(*) FROM reading WHERE observation_id = 1;
SELECT COUNT(*) FROM deviation;
```
