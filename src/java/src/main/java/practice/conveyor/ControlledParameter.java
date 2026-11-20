package practice.conveyor;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigInteger;

public final class ControlledParameter {
    @JsonProperty("control_id")
    private final BigInteger id;
    @JsonProperty("conveyor_id")
    private final BigInteger conveyorId;
    @JsonProperty("parameter_id")
    private final BigInteger parameterId;
    @JsonProperty("lower_bound")
    private final Number lowerBound;
    @JsonProperty("upper_bound")
    private final Number upperBound;

    public ControlledParameter(BigInteger id, BigInteger conveyorId, BigInteger parameterId,
                               Number lowerBound, Number upperBound) {
        this.id = id;
        this.conveyorId = conveyorId;
        this.parameterId = parameterId;
        this.lowerBound = lowerBound;
        this.upperBound = upperBound;
    }

    public BigInteger getId() {
        return id;
    }

    public BigInteger getConveyorId() {
        return conveyorId;
    }

    public BigInteger getParameterId() {
        return parameterId;
    }

    public Number getLowerBound() {
        return lowerBound;
    }

    public Number getUpperBound() {
        return upperBound;
    }
}
