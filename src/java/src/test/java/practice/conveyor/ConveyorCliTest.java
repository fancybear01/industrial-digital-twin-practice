package practice.conveyor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConveyorCliTest {
    @TempDir
    Path directory;

    @Test
    void findsAllDeviationsInExample() throws Exception {
        JsonNode result = runExample("example.json", 0, 0);
        assertEquals(List.of(2, 3, 1, 4), ids(result.path("journal")));
        assertEquals(List.of("upper", "upper", "lower"), sides(result.path("deviations")));
    }

    @Test
    void excludesIncompleteAndNonNumericObservations() throws Exception {
        JsonNode result = runExample("incomplete.json", 2, 2);
        assertEquals(List.of(2, 3, 1, 4), ids(result.path("journal")));
        assertEquals(List.of("upper", "upper", "lower"), sides(result.path("deviations")));
    }

    @Test
    void keepsBoundaryValuesAndSortsEqualTimestampsById() throws Exception {
        JsonNode result = runExample("boundaries.json", 0, 0);
        JsonNode journal = result.path("journal");
        assertEquals(List.of(1, 2, 3, 4), ids(journal));
        assertEquals(List.of("норма", "норма", "отклонение", "норма"),
                textValues(journal, "status"));
        assertEquals(List.of("lower", "upper", "lower"), sides(result.path("deviations")));
    }

    private JsonNode runExample(String file, int exitCode, int errorCount) throws Exception {
        Path input = Path.of("data", file);
        Path output = directory.resolve("journal.json");
        Path stdout = directory.resolve("stdout.txt");
        Path stderr = directory.resolve("stderr.txt");
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process process = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                Main.class.getName(), input.toString(), output.toString())
                .redirectOutput(stdout.toFile()).redirectError(stderr.toFile()).start();
        try {
            assertTrue(process.waitFor(15, TimeUnit.SECONDS), "Программа не завершилась: " + file);
            assertEquals(exitCode, process.exitValue(), Files.readString(stderr, StandardCharsets.UTF_8));
            String console = Files.readString(stdout, StandardCharsets.UTF_8);
            assertTrue(console.startsWith("Принято наблюдений: 4. Требуют уточнения: " + errorCount + "."));
            JsonNode result = readJson(output);
            assertEquals(errorCount, result.path("errors").size());
            return result;
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    private JsonNode readJson(Path output) throws IOException {
        return new ObjectMapper().readTree(output.toFile());
    }

    private List<Integer> ids(JsonNode journal) {
        return StreamSupport.stream(journal.spliterator(), false)
                .map(row -> row.path("observation_id").asInt()).collect(Collectors.toList());
    }

    private List<String> sides(JsonNode deviations) {
        return textValues(deviations, "bound_side");
    }

    private List<String> textValues(JsonNode array, String field) {
        return StreamSupport.stream(array.spliterator(), false)
                .map(row -> row.path(field).asText()).collect(Collectors.toList());
    }
}
