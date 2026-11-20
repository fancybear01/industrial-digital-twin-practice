package practice.conveyor;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.core.json.JsonReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class JsonFiles {
    private final ObjectMapper mapper = JsonMapper.builder(JsonFactory.builder()
                    .streamReadConstraints(StreamReadConstraints.builder().maxNumberLength(4300).build())
                    .enable(JsonReadFeature.ALLOW_NON_NUMERIC_NUMBERS)
                    .build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(SerializationFeature.INDENT_OUTPUT)
            .visibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE)
            .visibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY)
            .build();

    public MonitoringData read(Path path) throws IOException {
        JsonNode document;
        try (Reader reader = Files.newBufferedReader(path)) {
            document = mapper.readTree(reader);
        }
        JsonNode root = object(document, "В корне файла должен быть объект JSON.");
        for (String key : List.of("conveyor", "parameters", "controlled_parameters", "observations")) {
            if (!root.has(key)) {
                throw new IllegalArgumentException("В файле отсутствует раздел " + key + ".");
            }
        }
        JsonNode card = object(root.get("conveyor"), "Раздел conveyor должен быть объектом.");
        JsonNode parameterRows = array(root.get("parameters"), "Раздел parameters должен быть списком.");
        JsonNode controlRows = array(root.get("controlled_parameters"), "Раздел controlled_parameters должен быть списком.");
        JsonNode observationRows = array(root.get("observations"), "Раздел observations должен быть списком.");
        String designation = string(card.get("designation"));
        if (!card.has("conveyor_id") || !card.has("designation")) {
            throw new IllegalArgumentException("Не заполнена карточка конвейера.");
        }
        Conveyor conveyor = new Conveyor(id(card, "conveyor_id"), designation);
        if (designation == null || designation.isBlank()) {
            throw new IllegalArgumentException("Не задано обозначение конвейера.");
        }

        Map<BigInteger, ParameterType> parameters = new LinkedHashMap<>();
        for (JsonNode item : parameterRows) {
            JsonNode row = fields(item, "Нарушена структура записи в разделе parameters.",
                    "parameter_id", "code", "name", "unit");
            BigInteger id = id(row, "parameter_id");
            ParameterType parameter = new ParameterType(id, string(row.get("code")),
                    string(row.get("name")), string(row.get("unit")));
            if (parameters.putIfAbsent(id, parameter) != null) {
                throw duplicateKey("parameter_id");
            }
        }

        Map<BigInteger, ControlledParameter> controls = new LinkedHashMap<>();
        for (JsonNode item : controlRows) {
            JsonNode row = fields(item, "Нарушена структура записи в разделе controlled_parameters.",
                    "control_id", "conveyor_id", "parameter_id", "lower_bound", "upper_bound");
            BigInteger id = id(row, "control_id");
            ControlledParameter control = new ControlledParameter(id, integer(row.get("conveyor_id")),
                    integer(row.get("parameter_id")), number(row.get("lower_bound")), number(row.get("upper_bound")));
            if (controls.putIfAbsent(id, control) != null) {
                throw duplicateKey("control_id");
            }
        }

        List<Observation> observations = new ArrayList<>();
        Set<BigInteger> observationIds = new HashSet<>();
        Set<BigInteger> readingIds = new HashSet<>();
        for (JsonNode item : observationRows) {
            JsonNode row = fields(item, "Нарушена структура записи в разделе observations.",
                    "observation_id", "conveyor_id", "observed_at", "readings");
            BigInteger id = id(row, "observation_id");
            if (!observationIds.add(id)) {
                throw duplicateKey("observation_id");
            }
            List<Reading> readings = readReadings(row, readingIds);
            observations.add(new Observation(id, integer(row.get("conveyor_id")),
                    string(row.get("observed_at")), readings));
        }
        return new MonitoringData(conveyor, parameters, controls, observations);
    }

    private List<Reading> readReadings(JsonNode observation, Set<BigInteger> readingIds) {
        List<Reading> readings = new ArrayList<>();
        for (JsonNode item : array(observation.get("readings"), "Показания наблюдения должны быть списком.")) {
            JsonNode row = fields(item, "Нарушена структура записи показания.",
                    "reading_id", "observation_id", "control_id", "value");
            BigInteger id = id(row, "reading_id");
            if (!readingIds.add(id)) {
                throw duplicateKey("reading_id");
            }
            readings.add(new Reading(id, integer(row.get("observation_id")), integer(row.get("control_id")),
                    number(row.get("value"))));
        }
        return readings;
    }

    public void write(Path path, MonitoringData data, ObservationValidator.Result validation,
                      List<JournalEntry> journal) throws IOException {
        List<Deviation> deviations = new ArrayList<>();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (JournalEntry entry : journal) {
            Observation observation = entry.getObservation();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("observation_id", observation.getId());
            row.put("observed_at", observation.getObservedAt());
            row.put("conveyor", entry.getConveyor().getDesignation());
            row.put("status", entry.getStatus());
            row.put("readings", observation.getReadings());
            row.put("deviations", entry.getDeviations());
            rows.add(row);
            deviations.addAll(entry.getDeviations());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("conveyor", data.getConveyor());
        result.put("parameters", data.getParameters());
        result.put("controlled_parameters", data.getControls());
        result.put("observations", validation.getAccepted());
        result.put("deviations", deviations);
        result.put("journal", rows);
        result.put("errors", validation.getErrors());
        try (Writer writer = Files.newBufferedWriter(path)) {
            mapper.writeValue(writer, result);
        }
    }

    private static JsonNode object(JsonNode value, String error) {
        if (value == null || !value.isObject()) {
            throw new IllegalArgumentException(error);
        }
        return value;
    }

    private static JsonNode array(JsonNode value, String error) {
        if (value == null || !value.isArray()) {
            throw new IllegalArgumentException(error);
        }
        return value;
    }

    private static JsonNode fields(JsonNode item, String error, String... keys) {
        JsonNode row = object(item, error);
        for (String key : keys) {
            if (!row.has(key)) {
                throw new IllegalArgumentException(error);
            }
        }
        return row;
    }

    private static BigInteger id(JsonNode row, String key) {
        BigInteger id = integer(row.get(key));
        if (id == null || id.signum() <= 0) {
            throw new IllegalArgumentException("Поле " + key + " должно содержать положительные целые числа.");
        }
        return id;
    }

    private static IllegalArgumentException duplicateKey(String key) {
        return new IllegalArgumentException("Повторяется ключ " + key + ".");
    }

    private static BigInteger integer(JsonNode value) {
        return value != null && value.isIntegralNumber() ? value.bigIntegerValue() : null;
    }

    private static Number number(JsonNode value) {
        if (value == null || !value.isNumber()) {
            return null;
        }
        if (value.isIntegralNumber()) {
            return value.bigIntegerValue();
        }
        return value.doubleValue();
    }

    private static String string(JsonNode value) {
        return value != null && value.isTextual() ? value.textValue() : null;
    }
}
