package com.greenviya.restore;

import com.greenviya.common.ApiException;
import java.util.List;

/** Small-site geometry. Points are [latitude, longitude]. */
final class Geo {
    private static final double EARTH_RADIUS_M = 6_371_008.8;

    private Geo() {}

    /**
     * Area of a simple polygon using a local flat projection, adequate for sites a few kilometres across.
     * It is an estimate, not a survey.
     */
    static double areaSqm(List<List<Double>> points) {
        if (points == null || points.size() < 3 || points.size() > 200) {
            throw ApiException.bad("A boundary needs between 3 and 200 points");
        }
        for (List<Double> p : points) {
            if (p == null || p.size() != 2 || p.get(0) == null || p.get(1) == null
                    || Math.abs(p.get(0)) > 85 || Math.abs(p.get(1)) > 180) {
                throw ApiException.bad("Each point needs a valid latitude and longitude");
            }
        }
        if (crosses(points)) throw ApiException.bad("The boundary crosses itself. Enter the corners in order.");
        double lat0 = points.get(0).get(0), lon0 = points.get(0).get(1);
        double cos = Math.cos(Math.toRadians(lat0));
        double sum = 0;
        for (int i = 0; i < points.size(); i++) {
            List<Double> a = points.get(i), b = points.get((i + 1) % points.size());
            double ax = Math.toRadians(a.get(1) - lon0) * cos, ay = Math.toRadians(a.get(0) - lat0);
            double bx = Math.toRadians(b.get(1) - lon0) * cos, by = Math.toRadians(b.get(0) - lat0);
            sum += ax * by - bx * ay;
        }
        double area = Math.abs(sum) / 2 * EARTH_RADIUS_M * EARTH_RADIUS_M;
        if (area < 1 || area > 25_000_000) throw ApiException.bad("The site must be between 1 m2 and 25 km2");
        return Math.round(area * 10) / 10.0;
    }

    /** Whether any two edges that are not neighbours cross. */
    private static boolean crosses(List<List<Double>> p) {
        int n = p.size();
        for (int i = 0; i < n; i++) {
            for (int j = i + 2; j < n; j++) {
                if (i == 0 && j == n - 1) continue;
                List<Double> a = p.get(i), b = p.get(i + 1), c = p.get(j), d = p.get((j + 1) % n);
                if (side(a, b, c) * side(a, b, d) < 0 && side(c, d, a) * side(c, d, b) < 0) return true;
            }
        }
        return false;
    }

    private static double side(List<Double> a, List<Double> b, List<Double> c) {
        return Math.signum((b.get(1) - a.get(1)) * (c.get(0) - a.get(0)) - (b.get(0) - a.get(0)) * (c.get(1) - a.get(1)));
    }
}
