package practice.conveyor;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Locale;

final class Numbers {
    private static final MathContext DISPLAY_PRECISION = new MathContext(6, RoundingMode.HALF_EVEN);

    private Numbers() {
    }

    static boolean isFinite(Number value) {
        return value != null && Double.isFinite(value.doubleValue());
    }

    static int compare(Number left, Number right) {
        return decimal(left).compareTo(decimal(right));
    }

    private static BigDecimal decimal(Number value) {
        if (value instanceof BigInteger) {
            return new BigDecimal((BigInteger) value);
        }
        return new BigDecimal(value.doubleValue());
    }

    static String display(Number value) {
        double number = value.doubleValue();
        if (number == 0) {
            return Double.doubleToRawLongBits(number) < 0 ? "-0" : "0";
        }
        BigDecimal rounded = new BigDecimal(number).round(DISPLAY_PRECISION).stripTrailingZeros();
        int exponent = rounded.precision() - rounded.scale() - 1;
        if (exponent >= -4 && exponent < 6) {
            return rounded.toPlainString();
        }
        return rounded.scaleByPowerOfTen(-exponent).toPlainString()
                + String.format(Locale.ROOT, "e%+03d", exponent);
    }
}
