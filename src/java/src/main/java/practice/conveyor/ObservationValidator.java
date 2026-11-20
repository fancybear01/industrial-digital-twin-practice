package practice.conveyor;

import java.math.BigInteger;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ObservationValidator {
    public Result validate(MonitoringData data) {
        validateCatalog(data);
        List<Observation> accepted = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (Observation observation : data.getObservations()) {
            String prefix = "Наблюдение " + observation.getId() + ": ";
            if (!data.getConveyor().getId().equals(observation.getConveyorId())
                    || !validTime(observation.getObservedAt())
                    || observation.getReadings().size() != data.getControls().size()) {
                errors.add(prefix + "проверьте конвейер, время и наличие трёх показаний.");
                continue;
            }
            List<String> rowErrors = validateReadings(observation, data);
            if (rowErrors.isEmpty()) {
                accepted.add(observation);
            } else {
                errors.add(prefix + String.join(" ", rowErrors));
            }
        }
        return new Result(accepted, errors);
    }

    private void validateCatalog(MonitoringData data) {
        if (data.getParameters().size() != 3 || data.getControls().size() != 3) {
            throw new IllegalArgumentException("Нужно задать три типа параметров и три контролируемых параметра.");
        }
        Map<String, String> units = Map.of("temperature", "°C", "load", "%", "speed", "м/с");
        for (String code : List.of("temperature", "load", "speed")) {
            String unit = units.get(code);
            List<ParameterType> matches = new ArrayList<>();
            for (ParameterType parameter : data.getParameters()) {
                if (code.equals(parameter.getCode())) {
                    matches.add(parameter);
                }
            }
            if (matches.size() != 1 || !unit.equals(matches.get(0).getUnit())
                    || matches.get(0).getName() == null || matches.get(0).getName().isBlank()) {
                throw new IllegalArgumentException("Проверьте описание параметра " + code + " и единицу " + unit + ".");
            }
        }
        Set<BigInteger> used = new HashSet<>();
        for (ControlledParameter control : data.getControls()) {
            if (data.findParameter(control.getParameterId()) == null || !used.add(control.getParameterId())) {
                throw new IllegalArgumentException("Контролируемые параметры должны ссылаться на разные типы параметров.");
            }
            if (!data.getConveyor().getId().equals(control.getConveyorId())) {
                throw new IllegalArgumentException("Настройка параметра относится к другому конвейеру.");
            }
            if (!Numbers.isFinite(control.getLowerBound()) || !Numbers.isFinite(control.getUpperBound())) {
                throw new IllegalArgumentException("Границы должны быть конечными числами.");
            }
            if (Numbers.compare(control.getLowerBound(), control.getUpperBound()) > 0) {
                throw new IllegalArgumentException("Нижняя граница не может быть больше верхней.");
            }
        }
    }

    private List<String> validateReadings(Observation observation, MonitoringData data) {
        List<String> errors = new ArrayList<>();
        Set<BigInteger> seen = new HashSet<>();
        for (Reading reading : observation.getReadings()) {
            String prefix = "Показание " + reading.getId() + ": ";
            if (data.findControl(reading.getControlId()) == null
                    || !observation.getId().equals(reading.getObservationId())
                    || !seen.add(reading.getControlId())) {
                errors.add(prefix + "неверная связь или повтор параметра.");
            } else if (!Numbers.isFinite(reading.getValue())) {
                errors.add(prefix + "значение должно быть конечным числом.");
            }
        }
        return errors;
    }

    private boolean validTime(String value) {
        if (value == null || !value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}")) {
            return false;
        }
        try {
            return LocalDateTime.parse(value).getYear() > 0;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    public static final class Result {
        private final List<Observation> accepted;
        private final List<String> errors;

        private Result(List<Observation> accepted, List<String> errors) {
            this.accepted = List.copyOf(accepted);
            this.errors = List.copyOf(errors);
        }

        public List<Observation> getAccepted() {
            return accepted;
        }

        public List<String> getErrors() {
            return errors;
        }
    }
}
