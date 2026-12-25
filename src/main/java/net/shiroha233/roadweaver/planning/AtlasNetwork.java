package net.shiroha233.roadweaver.planning;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * The old road network between fixed places: which places are linked, and the points each road passes through.
 * Plain geometry with no game classes, so it can be run and drawn on its own.
 *
 * Everything follows from the places, the world seed and the land: neighbours are always linked (relative
 * neighbourhood graph, so the network is connected), some looser pairs are linked in some worlds, and each road
 * wanders sideways on seeded noise, then settles for the flattest dry ground near that line.
 */
public final class AtlasNetwork {
    /** What part of a place's box is actually built on. */
    @FunctionalInterface
    public interface Footprint {
        boolean at(int x, int z);
    }

    /** A place a road must not enter; a road to it stops where its footprint begins. */
    public record Place(String name, int minX, int minZ, int maxX, int maxZ, Footprint built) {
        public Place(String name, int minX, int minZ, int maxX, int maxZ) {
            this(name, minX, minZ, maxX, maxZ, (x, z) -> true);
        }
        double x() { return (minX + maxX) / 2.0; }
        double z() { return (minZ + maxZ) / 2.0; }
        boolean contains(double px, double pz) {
            return px >= minX && px <= maxX && pz >= minZ && pz <= maxZ && built.at((int) px, (int) pz);
        }
    }

    /** One stretch of road, short enough for the pathfinder. */
    public record Leg(int fromX, int fromZ, int toX, int toZ) {}

    private static final int LEG = 640;
    private static final int MAX_LINK = 60_000;
    /** Room kept between a road's end and the place's own blocks. */
    private static final int MARGIN = 16;
    private static final double LOOP_CHANCE = 0.35;

    private AtlasNetwork() {}

    public static List<Leg> build(List<Place> places, long seed, IntBinaryOperator height, Footprint wet, int seaLevel) {
        List<Leg> legs = new ArrayList<>();
        for (int i = 0; i < places.size(); i++) {
            for (int j = i + 1; j < places.size(); j++) {
                Place a = places.get(i), b = places.get(j);
                long pair = mix(seed, mix(a.name().hashCode(), b.name().hashCode()));
                if (distance(a, b) <= MAX_LINK && linked(places, a, b, pair)) route(legs, places, a, b, pair, height, wet, seaLevel);
            }
        }
        return legs;
    }

    private static boolean linked(List<Place> places, Place a, Place b, long pair) {
        double d = distance(a, b);
        boolean neighbours = true, gabriel = true;
        for (Place c : places) {
            if (c == a || c == b) continue;
            double ac = distance(a, c), bc = distance(b, c);
            if (Math.max(ac, bc) < d) neighbours = false;
            if (ac * ac + bc * bc < d * d) gabriel = false;
        }
        return neighbours || (gabriel && unit(mix(pair, 1)) < LOOP_CHANCE);
    }

    private static void route(List<Leg> legs, List<Place> places, Place a, Place b, long pair,
                              IntBinaryOperator height, Footprint wet, int seaLevel) {
        double[] start = edge(a, b.x(), b.z()), end = edge(b, a.x(), a.z());
        double dx = end[0] - start[0], dz = end[1] - start[1], length = Math.hypot(dx, dz);
        if (length < 64) return;
        double nx = -dz / length, nz = dx / length;
        int count = (int) Math.max(1, Math.round(length / LEG));
        double sway = Math.min(length * 0.08, 600);
        int fromX = snap(start[0]), fromZ = snap(start[1]);
        for (int k = 1; k <= count; k++) {
            int toX = snap(end[0]), toZ = snap(end[1]);
            if (k < count) {
                double t = (double) k / count;
                // two octaves of wander, pinned to nothing at both ends
                double wander = sway * Math.sin(Math.PI * t) * (noise(pair, t * length / 2400) + 0.5 * noise(mix(pair, 2), t * length / 900));
                int last = height.applyAsInt(fromX, fromZ);
                double best = Double.MAX_VALUE;
                for (int off = -512; off <= 512; off += 128) {
                    double px = start[0] + dx * t + nx * (wander + off), pz = start[1] + dz * t + nz * (wander + off);
                    int x = snap(px), z = snap(pz);
                    if (places.stream().anyMatch(p -> p.contains(x, z))) continue;
                    int h = height.applyAsInt(x, z);
                    double cost = 4 * Math.abs(h - last) + Math.abs(off) / 32.0 + (h <= seaLevel || wet.at(x, z) ? 10_000 : 0);
                    if (cost < best) {
                        best = cost;
                        toX = x;
                        toZ = z;
                    }
                }
                if (best == Double.MAX_VALUE) continue;
            }
            // a leg that would cross a place is left out: the place has its own streets.
            // So is one over a lake: the road ends at one shore and picks up at the other, but creeks are crossed.
            // Its own two ends are expected to touch it: that is where it meets the streets.
            if (!crosses(places, a, b, fromX, fromZ, toX, toZ) && !overLake(wet, fromX, fromZ, toX, toZ)) legs.add(new Leg(fromX, fromZ, toX, toZ));
            fromX = toX;
            fromZ = toZ;
        }
    }

    private static boolean crosses(List<Place> places, Place a, Place b, int x0, int z0, int x1, int z1) {
        for (int i = 0; i <= 16; i++) {
            double x = x0 + (x1 - x0) * i / 16.0, z = z0 + (z1 - z0) * i / 16.0;
            for (Place p : places) if (p != a && p != b && p.contains(x, z)) return true;
        }
        return false;
    }

    private static boolean overLake(Footprint wet, int x0, int z0, int x1, int z1) {
        int samples = (int) Math.max(8, Math.hypot(x1 - x0, z1 - z0) / 16), hits = 0;
        for (int i = 0; i <= samples; i++) {
            if (wet.at((int) (x0 + (double) (x1 - x0) * i / samples), (int) (z0 + (double) (z1 - z0) * i / samples))) hits++;
        }
        return hits > samples / 5;
    }

    /** Where the line from a place's centre towards (tx, tz) leaves its box, plus the margin. */
    private static double[] edge(Place p, double tx, double tz) {
        double dx = tx - p.x(), dz = tz - p.z(), d = Math.hypot(dx, dz);
        if (d == 0) return new double[] {p.x(), p.z()};
        double sx = dx == 0 ? Double.MAX_VALUE : ((p.maxX() - p.minX()) / 2.0 + MARGIN) / Math.abs(dx);
        double sz = dz == 0 ? Double.MAX_VALUE : ((p.maxZ() - p.minZ()) / 2.0 + MARGIN) / Math.abs(dz);
        double s = Math.min(1, Math.min(sx, sz));
        // A city's box has open country around its streets: carry the road in until it meets them.
        for (double t = s; t > 0; t -= 16 / d) {
            if (p.built().at((int) (p.x() + dx * t), (int) (p.z() + dz * t))) {
                return new double[] {p.x() + dx * t, p.z() + dz * t};
            }
        }
        return new double[] {p.x() + dx * s, p.z() + dz * s};
    }

    private static double distance(Place a, Place b) {
        return Math.hypot(a.x() - b.x(), a.z() - b.z());
    }

    private static int snap(double v) {
        return (int) Math.floor(v / 4) * 4;
    }

    /** Smooth value noise in -1..1. */
    public static double noise(long seed, double t) {
        long i = (long) Math.floor(t);
        double f = t - i, s = f * f * (3 - 2 * f);
        double a = unit(mix(seed, i)), b = unit(mix(seed, i + 1));
        return 2 * (a + (b - a) * s) - 1;
    }

    public static long mix(long a, long b) {
        long z = a * 0x9E3779B97F4A7C15L + b;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** 0..1 from a hash. */
    public static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }
}
