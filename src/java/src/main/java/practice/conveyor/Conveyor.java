package practice.conveyor;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigInteger;

public final class Conveyor {
    @JsonProperty("conveyor_id")
    private final BigInteger id;
    private final String designation;

    public Conveyor(BigInteger id, String designation) {
        this.id = id;
        this.designation = designation;
    }

    public BigInteger getId() {
        return id;
    }

    public String getDesignation() {
        return designation;
    }
}
