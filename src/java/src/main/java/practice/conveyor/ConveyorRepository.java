package practice.conveyor;

import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteOpenMode;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ConveyorRepository {
    private final Connection connection;

    private ConveyorRepository(Connection connection) {
        this.connection = connection;
    }

    static <T> T inTransaction(Path database, boolean readOnly, Work<T> work) throws SQLException {
        if (!Files.isRegularFile(database)) {
            throw new IllegalArgumentException("Файл базы данных не найден: " + database);
        }
        SQLiteConfig config = new SQLiteConfig();
        config.setReadOnly(readOnly);
        config.resetOpenMode(SQLiteOpenMode.CREATE);
        config.enforceForeignKeys(true);
        config.setBusyTimeout(5000);

        String url = "jdbc:sqlite:" + database.toAbsolutePath().normalize().toUri().toASCIIString();
        try (Connection connection = config.createConnection(url);
             Statement transaction = connection.createStatement()) {
            // При расчёте резервируем запись до чтения показаний.
            transaction.execute(readOnly ? "BEGIN" : "BEGIN IMMEDIATE");
            try {
                T result = work.run(new ConveyorRepository(connection));
                transaction.execute("COMMIT");
                return result;
            } catch (SQLException | RuntimeException error) {
                try {
                    transaction.execute("ROLLBACK");
                } catch (SQLException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
                throw error;
            }
        }
    }

    MonitoringData read(String designation) throws SQLException {
        Conveyor conveyor = findConveyor(designation);
        Map<BigInteger, ParameterType> parameters = new LinkedHashMap<>();
        Map<BigInteger, ControlledParameter> controls = new LinkedHashMap<>();
        String sql = "SELECT c.control_id, p.parameter_id, p.code, p.name, p.unit, "
                + "c.lower_bound, c.upper_bound "
                + "FROM controlled_parameter AS c JOIN parameter_type AS p USING (parameter_id) "
                + "WHERE c.conveyor_id = ? ORDER BY c.control_id";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, conveyor.getId().longValueExact());
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    BigInteger parameterId = BigInteger.valueOf(rows.getLong("parameter_id"));
                    ParameterType parameter = new ParameterType(parameterId, rows.getString("code"),
                            rows.getString("name"), rows.getString("unit"));
                    parameters.put(parameterId, parameter);
                    BigInteger controlId = BigInteger.valueOf(rows.getLong("control_id"));
                    ControlledParameter control = new ControlledParameter(controlId, conveyor.getId(), parameterId,
                            rows.getDouble("lower_bound"), rows.getDouble("upper_bound"));
                    controls.put(controlId, control);
                }
            }
        }
        return new MonitoringData(conveyor, parameters, controls, readObservations(conveyor));
    }

    private Conveyor findConveyor(String designation) throws SQLException {
        String sql = "SELECT conveyor_id, designation FROM conveyor WHERE designation = ?";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setString(1, designation);
            try (ResultSet row = query.executeQuery()) {
                if (!row.next()) {
                    throw new IllegalArgumentException("Конвейер не найден: " + designation);
                }
                return new Conveyor(BigInteger.valueOf(row.getLong("conveyor_id")), row.getString("designation"));
            }
        }
    }

    private List<Observation> readObservations(Conveyor conveyor) throws SQLException {
        Map<BigInteger, List<Reading>> readings = readReadings(conveyor);
        List<Observation> observations = new ArrayList<>();
        String sql = "SELECT observation_id, observed_at FROM observation WHERE conveyor_id = ? "
                + "ORDER BY observation_id";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, conveyor.getId().longValueExact());
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    BigInteger id = BigInteger.valueOf(rows.getLong("observation_id"));
                    observations.add(new Observation(id, conveyor.getId(), rows.getString("observed_at"),
                            readings.getOrDefault(id, List.of())));
                }
            }
        }
        return observations;
    }

    private Map<BigInteger, List<Reading>> readReadings(Conveyor conveyor) throws SQLException {
        Map<BigInteger, List<Reading>> readings = new HashMap<>();
        String sql = "SELECT r.reading_id, r.observation_id, r.control_id, r.value "
                + "FROM reading AS r JOIN observation AS o USING (observation_id) "
                + "WHERE o.conveyor_id = ? ORDER BY r.reading_id";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, conveyor.getId().longValueExact());
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    BigInteger observationId = BigInteger.valueOf(rows.getLong("observation_id"));
                    Reading reading = new Reading(BigInteger.valueOf(rows.getLong("reading_id")), observationId,
                            BigInteger.valueOf(rows.getLong("control_id")), rows.getDouble("value"));
                    readings.computeIfAbsent(observationId, id -> new ArrayList<>()).add(reading);
                }
            }
        }
        return readings;
    }

    void replaceDeviations(Conveyor conveyor, List<JournalEntry> journal) throws SQLException {
        String delete = "DELETE FROM deviation WHERE reading_id IN ("
                + "SELECT r.reading_id FROM reading AS r JOIN observation AS o USING (observation_id) "
                + "WHERE o.conveyor_id = ?)";
        try (PreparedStatement query = connection.prepareStatement(delete)) {
            query.setLong(1, conveyor.getId().longValueExact());
            query.executeUpdate();
        }
        String insert = "INSERT INTO deviation (reading_id, bound_side) VALUES (?, ?)";
        try (PreparedStatement query = connection.prepareStatement(insert)) {
            for (JournalEntry entry : journal) {
                for (Deviation deviation : entry.getDeviations()) {
                    query.setLong(1, deviation.getReadingId().longValueExact());
                    query.setString(2, deviation.getBoundSide());
                    query.addBatch();
                }
            }
            query.executeBatch();
        }
    }

    List<Deviation> readDeviations(String designation) throws SQLException {
        Conveyor conveyor = findConveyor(designation);
        List<Deviation> deviations = new ArrayList<>();
        String sql = "SELECT d.deviation_id, d.reading_id, d.bound_side "
                + "FROM deviation AS d JOIN reading AS r USING (reading_id) "
                + "JOIN observation AS o USING (observation_id) "
                + "WHERE o.conveyor_id = ? ORDER BY o.observed_at, o.observation_id, r.reading_id";
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setLong(1, conveyor.getId().longValueExact());
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    deviations.add(new Deviation(rows.getLong("deviation_id"),
                            BigInteger.valueOf(rows.getLong("reading_id")), rows.getString("bound_side")));
                }
            }
        }
        return deviations;
    }

    @FunctionalInterface
    interface Work<T> {
        T run(ConveyorRepository repository) throws SQLException;
    }
}
