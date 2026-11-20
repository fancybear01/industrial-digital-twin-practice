package practice.conveyor;

import java.util.Optional;

public interface DeviationRule {
    Optional<Deviation> check(Reading reading, ControlledParameter parameter, long nextId);
}
