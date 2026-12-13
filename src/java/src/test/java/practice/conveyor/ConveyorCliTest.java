package practice.conveyor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConveyorCliTest {
    private static final String CONVEYOR = "ЛК-01";
    private static final List<String> EXPECTED_DEVIATIONS = List.of("1 upper", "2 upper", "12 lower");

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

    @Test
    void storesTheCalculatedDeviationsAndReadsThemAfterRestart() throws Exception {
        Path database = createDatabase();
        assertTrue(savedRows(database).isEmpty());

        String report = runCli(2, "--db", database.toString(), CONVEYOR).out;
        assertTrue(report.startsWith("Принято наблюдений: 5. Требуют уточнения: 1."));
        assertTrue(report.contains("Наблюдение 6"));
        List<String> entries = report.lines().filter(line -> line.startsWith("2026-"))
                .collect(Collectors.toList());
        assertEquals(List.of(
                "2026-10-21T10:00:00 | ЛК-01 | норма",
                "2026-10-21T10:05:00 | ЛК-01 | норма",
                "2026-10-21T10:10:00 | ЛК-01 | отклонение",
                "2026-10-21T10:15:00 | ЛК-01 | отклонение",
                "2026-10-21T10:15:00 | ЛК-01 | норма"), entries);
        assertEquals(EXPECTED_DEVIATIONS, savedRows(database));

        String saved = runCli(0, "--saved", database.toString(), CONVEYOR).out;
        assertEquals(List.of("ЛК-01 | Сохранено отклонений: 3.",
                "Показание 1 | upper", "Показание 2 | upper", "Показание 12 | lower"),
                saved.lines().collect(Collectors.toList()));
        runCli(2, "--db", database.toString(), CONVEYOR);
        assertEquals(EXPECTED_DEVIATIONS, savedRows(database));
    }

    @Test
    void matchesTheJsonVersionOnTheSameObservations() throws Exception {
        Path database = createDatabase();
        executeSql(database, "DELETE FROM observation WHERE observation_id IN (5, 6)");
        String expected = runCli(0, Path.of("data", "example.json").toString()).out;
        assertEquals(expected, runCli(0, "--db", database.toString(), CONVEYOR).out);
        assertEquals(EXPECTED_DEVIATIONS, savedRows(database));
    }

    @Test
    void keepsThePreviousResultIfAWriteFails() throws Exception {
        Path database = createDatabase();
        runCli(2, "--db", database.toString(), CONVEYOR);
        executeSql(database, "UPDATE reading SET value = 70 WHERE reading_id = 1;");
        executeSql(database, "CREATE TRIGGER reject_test_write BEFORE INSERT ON deviation "
                + "WHEN NEW.reading_id = 12 BEGIN SELECT RAISE(ABORT, 'test rejection'); END;");

        CliOutput failed = runCli(1, "--db", database.toString(), CONVEYOR);
        assertTrue(failed.out.isEmpty());
        assertTrue(failed.err.contains("test rejection"));
        assertEquals(EXPECTED_DEVIATIONS, savedRows(database));

        executeSql(database, "DROP TRIGGER reject_test_write;");
        runCli(2, "--db", database.toString(), CONVEYOR);
        assertEquals(List.of("2 upper", "12 lower"), savedRows(database));
    }

    @Test
    void acceptsAnEmptyHistory() throws Exception {
        Path database = createDatabase();
        executeSql(database, "DELETE FROM observation;");
        String report = runCli(0, "--db", database.toString(), CONVEYOR).out;
        assertEquals(List.of("Принято наблюдений: 0. Требуют уточнения: 0.", "Отклонений: 0."),
                report.lines().collect(Collectors.toList()));
        assertTrue(savedRows(database).isEmpty());
    }

    @Test
    void reportsMissingDatabaseAndUnknownConveyor() throws Exception {
        Path missing = directory.resolve("missing.db");
        assertTrue(runCli(1, "--db", missing.toString(), CONVEYOR).err.contains("Файл базы данных не найден"));
        assertFalse(Files.exists(missing));

        Path database = createDatabase();
        assertTrue(runCli(1, "--db", database.toString(), "ЛК-99").err.contains("Конвейер не найден"));
        assertTrue(savedRows(database).isEmpty());
    }

    private Path createDatabase() throws IOException, SQLException {
        Path database = directory.resolve("conveyor.db");
        for (String file : List.of("schema.sql", "seed.sql")) {
            executeSql(database, Files.readString(Path.of("..", "..", "db", file)));
        }
        return database;
    }

    private void executeSql(Path database, String sql) throws SQLException {
        try (Connection connection = open(database); Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private List<String> savedRows(Path database) throws SQLException {
        List<String> result = new ArrayList<>();
        try (Connection connection = open(database);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT reading_id, bound_side FROM deviation ORDER BY reading_id")) {
            while (rows.next()) {
                result.add(rows.getLong("reading_id") + " " + rows.getString("bound_side"));
            }
        }
        return result;
    }

    private Connection open(Path database) throws SQLException {
        SQLiteConfig config = new SQLiteConfig();
        config.enforceForeignKeys(true);
        return config.createConnection("jdbc:sqlite:" + database.toUri().toASCIIString());
    }

    private JsonNode runExample(String file, int exitCode, int errorCount) throws Exception {
        Path input = Path.of("data", file);
        Path output = directory.resolve("journal.json");
        String console = runCli(exitCode, input.toString(), output.toString()).out;
        assertTrue(console.startsWith("Принято наблюдений: 4. Требуют уточнения: " + errorCount + "."));
        JsonNode result = readJson(output);
        assertEquals(errorCount, result.path("errors").size());
        return result;
    }

    private CliOutput runCli(int exitCode, String... args) throws Exception {
        Path stdout = directory.resolve("stdout.txt");
        Path stderr = directory.resolve("stderr.txt");
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        List<String> command = new ArrayList<>(List.of(java, "-cp", System.getProperty("java.class.path"),
                Main.class.getName()));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .redirectOutput(stdout.toFile()).redirectError(stderr.toFile()).start();
        try {
            assertTrue(process.waitFor(15, TimeUnit.SECONDS), "Программа не завершилась: " + List.of(args));
            String errors = Files.readString(stderr, StandardCharsets.UTF_8);
            assertEquals(exitCode, process.exitValue(), errors);
            return new CliOutput(Files.readString(stdout, StandardCharsets.UTF_8), errors);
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

    private static final class CliOutput {
        final String out;
        final String err;

        CliOutput(String out, String err) {
            this.out = out;
            this.err = err;
        }
    }
}
