package practice.conveyor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class JournalBuilder {
    private final List<DeviationRule> rules;

    public JournalBuilder(List<DeviationRule> rules) {
        this.rules = List.copyOf(rules);
    }

    public List<JournalEntry> build(List<Observation> accepted, MonitoringData data) {
        List<Observation> ordered = new ArrayList<>(accepted);
        ordered.sort(Comparator.comparing(Observation::getObservedAt).thenComparing(Observation::getId));

        List<JournalEntry> entries = new ArrayList<>();
        long nextId = 1;
        for (Observation observation : ordered) {
            List<Deviation> found = detectDeviations(observation, data, nextId);
            entries.add(new JournalEntry(observation, data.getConveyor(), found));
            nextId += found.size();
        }
        return List.copyOf(entries);
    }

    private List<Deviation> detectDeviations(Observation observation, MonitoringData data, long nextId) {
        List<Deviation> found = new ArrayList<>();
        for (Reading reading : observation.getReadings()) {
            ControlledParameter control = data.findControl(reading.getControlId());
            for (DeviationRule rule : rules) {
                Optional<Deviation> deviation = rule.check(reading, control, nextId + found.size());
                if (deviation.isPresent()) {
                    found.add(deviation.get());
                    break;
                }
            }
        }
        return found;
    }
}
