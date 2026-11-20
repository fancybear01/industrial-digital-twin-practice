package practice.conveyor;

public final class LowerBoundaryRule extends BoundaryRule {
    public LowerBoundaryRule() {
        super("lower");
    }

    @Override
    protected boolean isViolated(Number value, ControlledParameter parameter) {
        return Numbers.compare(value, parameter.getLowerBound()) < 0;
    }
}
