package practice.conveyor;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigInteger;

public final class ParameterType {
    @JsonProperty("parameter_id")
    private final BigInteger id;
    private final String code;
    private final String name;
    private final String unit;

    public ParameterType(BigInteger id, String code, String name, String unit) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.unit = unit;
    }

    public BigInteger getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getUnit() {
        return unit;
    }
}
