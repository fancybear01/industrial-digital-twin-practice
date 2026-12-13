package practice.conveyor;

import java.io.IOException;
import java.io.PrintStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
        System.exit(run(args, out, err));
    }

    private static int run(String[] args, PrintStream out, PrintStream err) {
        try {
            if (args.length > 0 && ("--db".equals(args[0]) || "--saved".equals(args[0]))) {
                if (args.length == 3) {
                    Path database = Path.of(args[1]);
                    String designation = args[2];
                    if ("--saved".equals(args[0])) {
                        return printSaved(out, database, designation);
                    }
                    return runDatabase(out, database, designation);
                }
            } else if (args.length == 1 || args.length == 2) {
                return runJson(out, args);
            }
            err.println("Запуск: java -jar target/conveyor-monitor.jar файл_данных.json [файл_результата.json]");
            err.println("       java -jar target/conveyor-monitor.jar --db файл.db обозначение_конвейера");
            err.println("       java -jar target/conveyor-monitor.jar --saved файл.db обозначение_конвейера");
            return 1;
        } catch (IOException | SQLException | IllegalArgumentException e) {
            err.println("Ошибка: " + e.getMessage());
            return 1;
        }
    }

    private static int runJson(PrintStream out, String[] args) throws IOException {
        JsonFiles files = new JsonFiles();
        MonitoringResult result = new MonitoringResult(files.read(Path.of(args[0])));
        printJournal(out, result.journal, result.validation.getErrors(), result.data);
        if (args.length == 2) {
            files.write(Path.of(args[1]), result.data, result.validation, result.journal);
        }
        return result.validation.getErrors().isEmpty() ? 0 : 2;
    }

    private static int runDatabase(PrintStream out, Path database, String designation) throws SQLException {
        MonitoringResult result = ConveyorRepository.inTransaction(database, false, repository -> {
            MonitoringResult calculation = new MonitoringResult(repository.read(designation));
            repository.replaceDeviations(calculation.data.getConveyor(), calculation.journal);
            return calculation;
        });
        printJournal(out, result.journal, result.validation.getErrors(), result.data);
        return result.validation.getErrors().isEmpty() ? 0 : 2;
    }

    private static int printSaved(PrintStream out, Path database, String designation) throws SQLException {
        List<Deviation> deviations = ConveyorRepository.inTransaction(database, true,
                repository -> repository.readDeviations(designation));
        out.println(designation + " | Сохранено отклонений: " + deviations.size() + ".");
        for (Deviation deviation : deviations) {
            out.println("Показание " + deviation.getReadingId() + " | " + deviation.getBoundSide());
        }
        return 0;
    }

    private static void printJournal(PrintStream out, List<JournalEntry> journal, List<String> errors,
                                     MonitoringData data) {
        out.println("Принято наблюдений: " + journal.size() + ". Требуют уточнения: " + errors.size() + ".");
        long count = 0;
        for (JournalEntry entry : journal) {
            Observation observation = entry.getObservation();
            out.println(observation.getObservedAt() + " | " + entry.getConveyor().getDesignation()
                    + " | " + entry.getStatus());
            Map<BigInteger, Reading> readings = observation.getReadings().stream()
                    .collect(Collectors.toMap(Reading::getId, Function.identity()));
            for (Deviation deviation : entry.getDeviations()) {
                Reading reading = readings.get(deviation.getReadingId());
                ControlledParameter control = data.findControl(reading.getControlId());
                ParameterType parameter = data.findParameter(control.getParameterId());
                boolean lower = "lower".equals(deviation.getBoundSide());
                String side = lower ? "ниже нижней границы" : "выше верхней границы";
                Number bound = lower ? control.getLowerBound() : control.getUpperBound();
                out.println("  " + parameter.getName() + ": " + Numbers.display(reading.getValue()) + " "
                        + parameter.getUnit() + " – " + side + " " + Numbers.display(bound) + ".");
                count++;
            }
        }
        out.println("Отклонений: " + count + ".");
        errors.forEach(out::println);
    }

    private static final class MonitoringResult {
        private final MonitoringData data;
        private final ObservationValidator.Result validation;
        private final List<JournalEntry> journal;

        private MonitoringResult(MonitoringData data) {
            this.data = data;
            this.validation = new ObservationValidator().validate(data);
            JournalBuilder builder = new JournalBuilder(List.of(new LowerBoundaryRule(), new UpperBoundaryRule()));
            this.journal = builder.build(validation.getAccepted(), data);
        }
    }
}
