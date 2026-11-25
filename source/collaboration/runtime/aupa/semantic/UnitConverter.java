package collaboration.runtime.aupa.semantic;

public final class UnitConverter {

    private UnitConverter() {
    }

    public static double speedToMetersPerSecond(
            double value,
            String unit) {

        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException("Invalid speed value");
        }

        return switch (unit.toLowerCase()) {
            case "m/s", "mps" -> value;
            case "km/h", "kmh" -> value / 3.6;
            case "cm/s" -> value / 100.0;
            default -> throw new IllegalArgumentException(
                "Unsupported speed unit: " + unit
            );
        };
    }

    public static double batteryToPercent(
            double value,
            String unit) {

        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("Invalid battery value");
        }

        double result = switch (unit.toLowerCase()) {
            case "%" -> value;
            case "fraction" -> value * 100.0;
            default -> throw new IllegalArgumentException(
                "Unsupported battery unit: " + unit
            );
        };

        if (result < 0 || result > 100) {
            throw new IllegalArgumentException(
                "Battery percentage outside [0,100]"
            );
        }

        return result;
    }
}