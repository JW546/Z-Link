package collaboration.runtime.aupa.semantic;

public final class CoordinateConverter {

    private static final double EARTH_RADIUS_M = 6378137.0;

    private CoordinateConverter() {
    }

    public static double[] wgs84ToEnu(
            double latitude,
            double longitude,
            double altitude,
            double originLatitude,
            double originLongitude,
            double originAltitude) {

        if (!Double.isFinite(latitude)
                || !Double.isFinite(longitude)
                || !Double.isFinite(altitude)) {
            throw new IllegalArgumentException(
                "Non-finite geographic coordinate"
            );
        }

        if (Math.abs(latitude) > 90
                || Math.abs(longitude) > 180) {
            throw new IllegalArgumentException(
                "Invalid WGS84 coordinate"
            );
        }

        if (Math.abs(originLatitude) > 90
                || Math.abs(originLongitude) > 180) {
            throw new IllegalArgumentException(
                "Invalid ENU origin"
            );
        }

        double lat0 = Math.toRadians(originLatitude);
        double deltaLat = Math.toRadians(latitude - originLatitude);
        double deltaLon = Math.toRadians(longitude - originLongitude);

        double east = EARTH_RADIUS_M * deltaLon * Math.cos(lat0);
        double north = EARTH_RADIUS_M * deltaLat;
        double up = altitude - originAltitude;

        return new double[] { east, north, up };
    }
}