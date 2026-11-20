package practice.conveyor;

public final class UpperBoundaryRule extends BoundaryRule {
    public UpperBoundaryRule() {
        super("upper");
    }

    @Override
    protected boolean isViolated(Number value, ControlledParameter parameter) {
        return Numbers.compare(value, parameter.getUpperBound()) > 0;
    }
}
