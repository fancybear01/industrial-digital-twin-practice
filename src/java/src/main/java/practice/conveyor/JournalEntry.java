package practice.conveyor;

import java.util.List;

public final class JournalEntry {
    private final Observation observation;
    private final Conveyor conveyor;
    private final List<Deviation> deviations;

    public JournalEntry(Observation observation, Conveyor conveyor, List<Deviation> deviations) {
        this.observation = observation;
        this.conveyor = conveyor;
        this.deviations = List.copyOf(deviations);
    }

    public Observation getObservation() {
        return observation;
    }

    public Conveyor getConveyor() {
        return conveyor;
    }

    public List<Deviation> getDeviations() {
        return deviations;
    }

    public String getStatus() {
        return deviations.isEmpty() ? "норма" : "отклонение";
    }
}
