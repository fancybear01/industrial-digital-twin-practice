package practice.conveyor;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigInteger;
import java.util.List;

public final class Observation {
    @JsonProperty("observation_id")
    private final BigInteger id;
    @JsonProperty("conveyor_id")
    private final BigInteger conveyorId;
    @JsonProperty("observed_at")
    private final String observedAt;
    private final List<Reading> readings;

    public Observation(BigInteger id, BigInteger conveyorId, String observedAt, List<Reading> readings) {
        this.id = id;
        this.conveyorId = conveyorId;
        this.observedAt = observedAt;
        this.readings = List.copyOf(readings);
    }

    public BigInteger getId() {
        return id;
    }

    public BigInteger getConveyorId() {
        return conveyorId;
    }

    public String getObservedAt() {
        return observedAt;
    }

    public List<Reading> getReadings() {
        return readings;
    }
}
