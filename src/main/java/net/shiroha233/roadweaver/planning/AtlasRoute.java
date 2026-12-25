package net.shiroha233.roadweaver.planning;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.IntBinaryOperator;

/**
 * The way one stretch of old road takes over the land: a least-effort walk on an 8 block grid where climbing is dear,
 * so steep ground is taken at a slant or in switchbacks, and water is crossed where it is narrow. No game classes.
 */
public final class AtlasRoute {
    private static final int CELL = 8, ROOM = 320;
    /** A grade walked without complaint. Effort grows with the square of the grade over this. */
    private static final double EASY = 0.12;
    private static final double STEEPEST = 0.4;
    private static final double WATER = 6;
    private static final double KEPT_CLEAR = 1000;
    private static final int[][] MOVES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1},
            {2, 1}, {2, -1}, {-2, 1}, {-2, -1}, {1, 2}, {1, -2}, {-1, 2}, {-1, -2}};

    private AtlasRoute() {}

    private record Open(int cx, int cz, double cost, double guess) {}

    /** Points {x, z} from start to end. {@code surface} is what is walked on: the ground, or the water's top. */
    public static List<int[]> find(int x0, int z0, int x1, int z1, IntBinaryOperator surface, AtlasNetwork.Footprint wet,
                                   AtlasNetwork.Footprint keepClear) {
        int gx = Math.floorDiv(x1 - x0 + CELL / 2, CELL), gz = Math.floorDiv(z1 - z0 + CELL / 2, CELL);
        int minX = Math.min(0, gx) - ROOM / CELL, maxX = Math.max(0, gx) + ROOM / CELL;
        int minZ = Math.min(0, gz) - ROOM / CELL, maxZ = Math.max(0, gz) + ROOM / CELL;
        int wide = maxX - minX + 1, cells = wide * (maxZ - minZ + 1);
        double[] best = new double[cells];
        int[] from = new int[cells];
        java.util.Arrays.fill(best, Double.MAX_VALUE);
        Map<Integer, Integer> heights = new HashMap<>();
        PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Double.compare(a.guess, b.guess));
        int start = -minX + -minZ * wide;
        best[start] = 0;
        from[start] = -1;
        open.add(new Open(0, 0, 0, 0));
        while (!open.isEmpty()) {
            Open o = open.poll();
            int here = o.cx - minX + (o.cz - minZ) * wide;
            if (o.cost > best[here]) continue;
            if (o.cx == gx && o.cz == gz) break;
            int h = heights.computeIfAbsent(here, k -> surface.applyAsInt(x0 + o.cx * CELL, z0 + o.cz * CELL));
            for (int[] m : MOVES) {
                int cx = o.cx + m[0], cz = o.cz + m[1];
                if (cx < minX || cx > maxX || cz < minZ || cz > maxZ) continue;
                int there = cx - minX + (cz - minZ) * wide;
                int x = x0 + cx * CELL, z = z0 + cz * CELL;
                int height = heights.computeIfAbsent(there, k -> surface.applyAsInt(x, z));
                double length = CELL * Math.hypot(m[0], m[1]), grade = Math.abs(height - h) / length;
                double cost = 1 + (grade / EASY) * (grade / EASY) + (grade > STEEPEST ? 40 : 0);
                if (wet.at(x, z) || wet.at(x - m[0] * CELL / 2, z - m[1] * CELL / 2)) cost += WATER;
                if (keepClear.at(x, z)) cost += KEPT_CLEAR;
                double total = o.cost + length * cost;
                if (total < best[there]) {
                    best[there] = total;
                    from[there] = here;
                    open.add(new Open(cx, cz, total, total + CELL * Math.hypot(cx - gx, cz - gz)));
                }
            }
        }
        List<int[]> path = new ArrayList<>();
        for (int c = gx - minX + (gz - minZ) * wide; c >= 0; c = from[c]) {
            path.add(new int[] {x0 + (c % wide + minX) * CELL, z0 + (c / wide + minZ) * CELL});
        }
        Collections.reverse(path);
        path.set(0, new int[] {x0, z0});
        path.set(path.size() - 1, new int[] {x1, z1});
        return path;
    }
}
