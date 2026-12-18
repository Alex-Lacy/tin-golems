package io.github.alexlacy.tingolems.golem;

import java.util.List;

/** Route planning for a delivery round. A golem carries at most four stacks, so every order can simply be tried. */
public final class Routes {
    private Routes() {}

    /** A place to stand or to go. Plain numbers, so the planning can be tested without the game. */
    public record Point(double x, double y, double z) {
        double distanceTo(Point other) {
            double dx = x - other.x, dy = y - other.y, dz = z - other.z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    /** The order to visit the stops in that makes the shortest walk from the start, as indices into the list. */
    public static int[] shortest(Point start, List<Point> stops) {
        int n = stops.size();
        int[] order = new int[n], bestOrder = new int[n];
        for (int i = 0; i < n; i++) order[i] = bestOrder[i] = i;
        if (n < 2) return bestOrder;
        double[] best = {Double.MAX_VALUE};
        permute(start, stops, order, 0, best, bestOrder);
        return bestOrder;
    }

    /** The length of a walk from the start through the stops in the given order. */
    public static double length(Point start, List<Point> stops, int[] order) {
        double total = 0;
        Point at = start;
        for (int i : order) {
            total += at.distanceTo(stops.get(i));
            at = stops.get(i);
        }
        return total;
    }

    private static void permute(Point start, List<Point> stops, int[] order, int from, double[] best, int[] bestOrder) {
        if (from == order.length) {
            double length = length(start, stops, order);
            if (length < best[0]) {
                best[0] = length;
                System.arraycopy(order, 0, bestOrder, 0, order.length);
            }
            return;
        }
        for (int i = from; i < order.length; i++) {
            swap(order, from, i);
            permute(start, stops, order, from + 1, best, bestOrder);
            swap(order, from, i);
        }
    }

    private static void swap(int[] a, int i, int j) {
        int t = a[i];
        a[i] = a[j];
        a[j] = t;
    }
}
