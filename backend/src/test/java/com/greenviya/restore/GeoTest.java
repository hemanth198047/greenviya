package com.greenviya.restore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.greenviya.common.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;

class GeoTest {
    @Test
    void areaOfAOneHundredMetreSquare() {
        double side = 100 / 111_195.0; // degrees of latitude in 100 m
        var square = List.of(List.of(0.0, 0.0), List.of(0.0, side), List.of(side, side), List.of(side, 0.0));
        assertEquals(10_000, Geo.areaSqm(square), 20);
    }

    @Test
    void rejectsBadBoundaries() {
        assertThrows(ApiException.class, () -> Geo.areaSqm(List.of(List.of(0.0, 0.0), List.of(0.0, 1.0))));
        assertThrows(ApiException.class,
                () -> Geo.areaSqm(List.of(List.of(99.0, 0.0), List.of(0.0, 0.0), List.of(1.0, 1.0))));
    }
}
