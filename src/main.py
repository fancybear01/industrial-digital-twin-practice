import json
import math
import sys
from datetime import datetime


def finite_number(value):
    if type(value) not in (int, float):
        return False
    try:
        return math.isfinite(value)
    except OverflowError:
        return False


def find_record(records, key, value):
    return next((record for record in records if record[key] == value), None)


def check_ids(records, key):
    ids = [record[key] for record in records]
    if any(type(value) is not int or value <= 0 for value in ids):
        raise ValueError(f"Поле {key} должно содержать положительные целые числа.")
    ordered = sorted(ids)
    if any(left == right for left, right in zip(ordered, ordered[1:])):
        raise ValueError(f"Повторяется ключ {key}.")


def read_data(path):
    with open(path, encoding="utf-8") as file:
        data = json.load(file)
    if not isinstance(data, dict):
        raise ValueError("В корне файла должен быть объект JSON.")
    for name in ("conveyor", "parameters", "controlled_parameters", "observations"):
        if name not in data:
            raise ValueError(f"В файле отсутствует раздел {name}.")
    if not isinstance(data["conveyor"], dict):
        raise ValueError("Раздел conveyor должен быть объектом.")
    for name in ("parameters", "controlled_parameters", "observations"):
        if not isinstance(data[name], list):
            raise ValueError(f"Раздел {name} должен быть списком.")
    if not all(key in data["conveyor"] for key in ("conveyor_id", "designation")):
        raise ValueError("Не заполнена карточка конвейера.")
    check_ids([data["conveyor"]], "conveyor_id")
    if not isinstance(data["conveyor"]["designation"], str) or not data["conveyor"]["designation"].strip():
        raise ValueError("Не задано обозначение конвейера.")
    layouts = (
        ("parameters", ("parameter_id", "code", "name", "unit")),
        ("controlled_parameters", ("control_id", "conveyor_id", "parameter_id", "lower_bound", "upper_bound")),
        ("observations", ("observation_id", "conveyor_id", "observed_at", "readings")),
    )
    for collection, fields in layouts:
        for record in data[collection]:
            if not isinstance(record, dict) or not all(key in record for key in fields):
                raise ValueError(f"Нарушена структура записи в разделе {collection}.")
    all_readings = []
    for observation in data["observations"]:
        if not isinstance(observation["readings"], list):
            raise ValueError("Показания наблюдения должны быть списком.")
        for reading in observation["readings"]:
            if not isinstance(reading, dict) or not all(
                key in reading for key in ("reading_id", "observation_id", "control_id", "value")
            ):
                raise ValueError("Нарушена структура записи показания.")
            all_readings.append(reading)
    for records, key in (
        (data["parameters"], "parameter_id"),
        (data["controlled_parameters"], "control_id"),
        (data["observations"], "observation_id"),
        (all_readings, "reading_id"),
    ):
        check_ids(records, key)
    return data


def catalog_error(data):
    parameters = data["parameters"]
    controls = data["controlled_parameters"]
    expected = (("temperature", "°C"), ("load", "%"), ("speed", "м/с"))
    if len(parameters) != 3 or len(controls) != 3:
        return "Нужно задать три типа параметров и три контролируемых параметра."
    for code, unit in expected:
        matches = [parameter for parameter in parameters if parameter["code"] == code]
        if (len(matches) != 1 or matches[0]["unit"] != unit
                or not isinstance(matches[0]["name"], str) or not matches[0]["name"].strip()):
            return f"Проверьте описание параметра {code} и единицу {unit}."
    used_parameters = []
    for control in controls:
        parameter = find_record(parameters, "parameter_id", control["parameter_id"])
        if (type(control["parameter_id"]) is not int or parameter is None
                or control["parameter_id"] in used_parameters):
            return "Контролируемые параметры должны ссылаться на разные типы параметров."
        used_parameters.append(control["parameter_id"])
        if type(control["conveyor_id"]) is not int or control["conveyor_id"] != data["conveyor"]["conveyor_id"]:
            return "Настройка параметра относится к другому конвейеру."
        if not finite_number(control["lower_bound"]) or not finite_number(control["upper_bound"]):
            return "Границы должны быть конечными числами."
        if control["lower_bound"] > control["upper_bound"]:
            return "Нижняя граница не может быть больше верхней."
    return ""


def valid_time(value):
    if not isinstance(value, str) or len(value) != 19:
        return False
    try:
        parsed = datetime.strptime(value, "%Y-%m-%dT%H:%M:%S")
    except ValueError:
        return False
    return parsed.strftime("%Y-%m-%dT%H:%M:%S") == value


def validate_observations(data):
    error = catalog_error(data)
    if error:
        raise ValueError(error)
    accepted = []
    errors = []
    controls = data["controlled_parameters"]
    for observation in data["observations"]:
        number = observation["observation_id"]
        if (type(observation["conveyor_id"]) is not int
                or observation["conveyor_id"] != data["conveyor"]["conveyor_id"]
                or not valid_time(observation["observed_at"])
                or len(observation["readings"]) != len(controls)):
            errors.append(f"Наблюдение {number}: проверьте конвейер, время и наличие трёх показаний.")
            continue
        row_errors = []
        seen = []
        for reading in observation["readings"]:
            control = find_record(controls, "control_id", reading["control_id"])
            if (type(reading["control_id"]) is not int or control is None
                    or type(reading["observation_id"]) is not int
                    or reading["observation_id"] != number or reading["control_id"] in seen):
                row_errors.append(f"Показание {reading['reading_id']}: неверная связь или повтор параметра.")
                continue
            seen.append(reading["control_id"])
            if not finite_number(reading["value"]):
                row_errors.append(f"Показание {reading['reading_id']}: значение должно быть конечным числом.")
        if row_errors:
            errors.append(f"Наблюдение {number}: " + " ".join(row_errors))
        else:
            accepted.append(observation)
    return accepted, errors


def detect_deviations(observation, controls, first_id):
    found = []
    for reading in observation["readings"]:
        control = find_record(controls, "control_id", reading["control_id"])
        if reading["value"] < control["lower_bound"]:
            side = "lower"
        elif reading["value"] > control["upper_bound"]:
            side = "upper"
        else:
            continue
        found.append({"deviation_id": first_id + len(found),
                      "reading_id": reading["reading_id"], "bound_side": side})
    return found


def build_journal(observations, controls, conveyor):
    ordered = sorted(observations, key=lambda item: (item["observed_at"], item["observation_id"]))
    journal = []
    deviations = []
    for observation in ordered:
        found = detect_deviations(observation, controls, len(deviations) + 1)
        deviations.extend(found)
        journal.append({"observation_id": observation["observation_id"],
                        "observed_at": observation["observed_at"],
                        "conveyor": conveyor["designation"],
                        "status": "отклонение" if found else "норма",
                        "readings": observation["readings"],
                        "deviations": found})
    return journal, deviations


def print_journal(journal, errors, data):
    print(f"Принято наблюдений: {len(journal)}. Требуют уточнения: {len(errors)}.")
    for row in journal:
        print(f"{row['observed_at']} | {row['conveyor']} | {row['status']}")
        for deviation in row["deviations"]:
            reading = find_record(row["readings"], "reading_id", deviation["reading_id"])
            control = find_record(data["controlled_parameters"], "control_id", reading["control_id"])
            parameter = find_record(data["parameters"], "parameter_id", control["parameter_id"])
            side = "ниже нижней границы" if deviation["bound_side"] == "lower" else "выше верхней границы"
            bound = control["lower_bound"] if deviation["bound_side"] == "lower" else control["upper_bound"]
            print(f"  {parameter['name']}: {reading['value']:g} {parameter['unit']} – {side} {bound:g}.")
    print(f"Отклонений: {sum(len(row['deviations']) for row in journal)}.")
    for error in errors:
        print(error)


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    if len(sys.argv) not in (2, 3):
        print("Запуск: python main.py файл_данных.json [файл_результата.json]", file=sys.stderr)
        return 1
    try:
        data = read_data(sys.argv[1])
        accepted, errors = validate_observations(data)
        journal, deviations = build_journal(accepted, data["controlled_parameters"], data["conveyor"])
        print_journal(journal, errors, data)
        if len(sys.argv) == 3:
            result = {"conveyor": data["conveyor"], "parameters": data["parameters"],
                      "controlled_parameters": data["controlled_parameters"],
                      "observations": accepted, "deviations": deviations,
                      "journal": journal, "errors": errors}
            with open(sys.argv[2], "w", encoding="utf-8") as file:
                json.dump(result, file, ensure_ascii=False, indent=2, allow_nan=False)
    except (OSError, ValueError) as error:
        print(f"Ошибка: {error}", file=sys.stderr)
        return 1
    return 2 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
