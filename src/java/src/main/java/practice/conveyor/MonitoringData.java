package practice.conveyor;

import java.math.BigInteger;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class MonitoringData {
    private final Conveyor conveyor;
    private final Map<BigInteger, ParameterType> parameters;
    private final Map<BigInteger, ControlledParameter> controls;
    private final List<Observation> observations;

    public MonitoringData(Conveyor conveyor, Map<BigInteger, ParameterType> parameters,
                          Map<BigInteger, ControlledParameter> controls, List<Observation> observations) {
        this.conveyor = conveyor;
        this.parameters = Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
        this.controls = Collections.unmodifiableMap(new LinkedHashMap<>(controls));
        this.observations = List.copyOf(observations);
    }

    public Conveyor getConveyor() {
        return conveyor;
    }

    public Collection<ParameterType> getParameters() {
        return parameters.values();
    }

    public Collection<ControlledParameter> getControls() {
        return controls.values();
    }

    public List<Observation> getObservations() {
        return observations;
    }

    public ParameterType findParameter(BigInteger id) {
        return parameters.get(id);
    }

    public ControlledParameter findControl(BigInteger id) {
        return controls.get(id);
    }
}
