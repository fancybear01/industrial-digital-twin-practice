package practice.conveyor;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigInteger;

public final class Deviation {
    @JsonProperty("deviation_id")
    private final long id;
    @JsonProperty("reading_id")
    private final BigInteger readingId;
    @JsonProperty("bound_side")
    private final String boundSide;

    public Deviation(long id, BigInteger readingId, String boundSide) {
        this.id = id;
        this.readingId = readingId;
        this.boundSide = boundSide;
    }

    public long getId() {
        return id;
    }

    public BigInteger getReadingId() {
        return readingId;
    }

    public String getBoundSide() {
        return boundSide;
    }
}
