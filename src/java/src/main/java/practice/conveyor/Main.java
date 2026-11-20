package practice.conveyor;

import java.io.IOException;
import java.io.PrintStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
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
        if (args.length != 1 && args.length != 2) {
            err.println("Запуск: java -jar target/conveyor-monitor.jar файл_данных.json [файл_результата.json]");
            return 1;
        }
        try {
            JsonFiles files = new JsonFiles();
            MonitoringData data = files.read(Path.of(args[0]));
            ObservationValidator.Result validation = new ObservationValidator().validate(data);
            JournalBuilder builder = new JournalBuilder(List.of(new LowerBoundaryRule(), new UpperBoundaryRule()));
            List<JournalEntry> journal = builder.build(validation.getAccepted(), data);
            printJournal(out, journal, validation.getErrors(), data);
            if (args.length == 2) {
                files.write(Path.of(args[1]), data, validation, journal);
            }
            return validation.getErrors().isEmpty() ? 0 : 2;
        } catch (IOException | IllegalArgumentException e) {
            err.println("Ошибка: " + e.getMessage());
            return 1;
        }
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
}
