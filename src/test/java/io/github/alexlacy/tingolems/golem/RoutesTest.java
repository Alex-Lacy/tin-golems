package io.github.alexlacy.tingolems.golem;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.alexlacy.tingolems.golem.Routes.Point;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoutesTest {
    private static final Point START = new Point(0, 0, 0);

    @Test
    void noStopsAndOneStop() {
        assertEquals(0, Routes.shortest(START, List.of()).length);
        assertArrayEquals(new int[] {0}, Routes.shortest(START, List.of(new Point(5, 0, 0))));
    }

    @Test
    void visitsStopsInALineNearestFirst() {
        List<Point> stops = List.of(new Point(30, 0, 0), new Point(10, 0, 0), new Point(20, 0, 0));
        assertArrayEquals(new int[] {1, 2, 0}, Routes.shortest(START, stops));
    }

    @Test
    void goesRoundRatherThanBackAndForth() {
        // Nearest-first would go east, back west past the start, then east again.
        List<Point> stops = List.of(new Point(4, 0, 0), new Point(-5, 0, 0), new Point(40, 0, 0));
        int[] order = Routes.shortest(START, stops);
        assertArrayEquals(new int[] {1, 0, 2}, order);
        assertEquals(5 + 9 + 36, Routes.length(START, stops, order), 1e-9);
    }

    @Test
    void neverLongerThanAnyOtherOrder() {
        List<Point> stops = List.of(new Point(3, 1, -7), new Point(-12, 0, 4), new Point(8, 2, 9), new Point(-2, -3, -15));
        double best = Routes.length(START, stops, Routes.shortest(START, stops));
        int[][] others = {{0, 1, 2, 3}, {3, 2, 1, 0}, {1, 3, 0, 2}, {2, 0, 3, 1}, {0, 3, 1, 2}};
        for (int[] other : others) assertTrue(best <= Routes.length(START, stops, other) + 1e-9);
    }
}
