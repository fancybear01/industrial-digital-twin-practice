package practice.conveyor;

import java.util.Optional;

public abstract class BoundaryRule implements DeviationRule {
    private final String side;

    protected BoundaryRule(String side) {
        this.side = side;
    }

    protected abstract boolean isViolated(Number value, ControlledParameter parameter);

    @Override
    public Optional<Deviation> check(Reading reading, ControlledParameter parameter, long nextId) {
        if (isViolated(reading.getValue(), parameter)) {
            return Optional.of(new Deviation(nextId, reading.getId(), side));
        }
        return Optional.empty();
    }
}
