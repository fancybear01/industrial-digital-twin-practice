package practice.conveyor;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigInteger;

public final class Reading {
    @JsonProperty("reading_id")
    private final BigInteger id;
    @JsonProperty("observation_id")
    private final BigInteger observationId;
    @JsonProperty("control_id")
    private final BigInteger controlId;
    private final Number value;

    public Reading(BigInteger id, BigInteger observationId, BigInteger controlId, Number value) {
        this.id = id;
        this.observationId = observationId;
        this.controlId = controlId;
        this.value = value;
    }

    public BigInteger getId() {
        return id;
    }

    public BigInteger getObservationId() {
        return observationId;
    }

    public BigInteger getControlId() {
        return controlId;
    }

    public Number getValue() {
        return value;
    }
}
