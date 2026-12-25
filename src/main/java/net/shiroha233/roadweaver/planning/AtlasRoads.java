package net.shiroha233.roadweaver.planning;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.shiroha233.roadweaver.config.ConfigService;
import net.shiroha233.roadweaver.core.model.StructureConnection;
import net.shiroha233.roadweaver.pathfinding.cache.AtlasHeights;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Roads between the elysium_atlas mod's ruined cities and warp stations, on top of the structure roads.
 * Off unless planning.atlasRoads is true. The atlas is read by reflection, so there is no build dependency.
 */
public final class AtlasRoads {
    private static final Logger LOG = LoggerFactory.getLogger("RoadWeaver/AtlasRoads");

    private static Object builtFor;
    private static volatile AtlasHeights land;
    private static volatile Set<Long> legKeys = Set.of();
    private static List<AtlasNetwork.Leg> legs = List.of();

    private AtlasRoads() {}

    /** Legs whose middle lies in the rectangle, as connections for the planner. */
    static List<StructureConnection> connectionsIn(ServerLevel level, int minX, int minZ, int maxX, int maxZ) {
        if (!ConfigService.get().planning().atlasRoads()) return List.of();
        List<StructureConnection> out = new ArrayList<>();
        for (AtlasNetwork.Leg leg : network(level)) {
            int x = (leg.fromX() + leg.toX()) / 2, z = (leg.fromZ() + leg.toZ()) / 2;
            if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) {
                out.add(new StructureConnection(new BlockPos(leg.fromX(), 0, leg.fromZ()), new BlockPos(leg.toX(), 0, leg.toZ())));
            }
        }
        return out;
    }

    /** Whether the planner made this connection from the atlas network, so it is routed here and not by the pathfinder. */
    static boolean isLeg(StructureConnection c) {
        return legKeys.contains(key(c.from().getX(), c.from().getZ(), c.to().getX(), c.to().getZ()));
    }

    /** The path for an atlas connection, or null for any other. Worked out afresh, so it survives a restart. */
    public static List<BlockPos> route(ServerLevel level, StructureConnection connection) {
        if (!ConfigService.get().planning().atlasRoads() || !level.dimension().equals(Level.OVERWORLD)) return null;
        network(level);
        if (!isLeg(connection)) return null;
        AtlasHeights heights = land;
        List<BlockPos> out = new ArrayList<>();
        for (int[] p : AtlasRoute.find(connection.from().getX(), connection.from().getZ(),
                connection.to().getX(), connection.to().getZ(), heights::surface, heights::wet, keptClear())) {
            out.add(new BlockPos(p[0], heights.surface(p[0], p[1]), p[1]));
        }
        return out;
    }

    private static AtlasNetwork.Footprint keptClear() {
        int[][] circles = ConfigService.get().planning().atlasKeepClear();
        return (x, z) -> {
            for (int[] c : circles) {
                long dx = x - c[0], dz = z - c[1];
                if (dx * dx + dz * dz <= (long) c[2] * c[2]) return true;
            }
            return false;
        };
    }

    /** One above the top water block of an atlas river or lake here, or Integer.MIN_VALUE where there is none. */
    public static int waterTop(int x, int z) {
        AtlasHeights heights = land();
        return heights == null ? Integer.MIN_VALUE : heights.waterTop(x, z);
    }

    /** Chunks are paved in sessions where nothing has planned yet, so this loads on first use. */
    private static AtlasHeights land() {
        AtlasHeights heights = land;
        if (heights == null) land = heights = AtlasHeights.find();
        return heights;
    }

    private static long key(int x0, int z0, int x1, int z1) {
        return AtlasNetwork.mix(AtlasNetwork.mix(x0, z0), AtlasNetwork.mix(x1, z1));
    }

    private static synchronized List<AtlasNetwork.Leg> network(ServerLevel level) {
        AtlasHeights heights = AtlasHeights.find();
        if (heights == null) return List.of();
        if (builtFor != level) {
            List<AtlasNetwork.Place> places = places(heights.atlas());
            for (int[] s : ConfigService.get().planning().atlasStops()) {
                places.add(new AtlasNetwork.Place("stop " + s[0] + " " + s[1], s[0], s[1], s[0], s[1]));
            }
            // the points a road is strung through stay off water and out of the circles alike
            AtlasNetwork.Footprint clear = keptClear();
            legs = AtlasNetwork.build(places, level.getSeed(), heights::height,
                    (x, z) -> heights.wet(x, z) || clear.at(x, z), level.getSeaLevel());
            Set<Long> keys = new HashSet<>();
            for (AtlasNetwork.Leg l : legs) keys.add(key(l.fromX(), l.fromZ(), l.toX(), l.toZ()));
            legKeys = keys;
            land = heights;
            builtFor = level;
            LOG.info("Atlas roads: {} places, {} road legs", places.size(), legs.size());
        }
        return legs;
    }

    private static List<AtlasNetwork.Place> places(Object atlas) {
        List<AtlasNetwork.Place> out = new ArrayList<>();
        try {
            for (Object city : (List<?>) atlas.getClass().getField("cities").get(atlas)) {
                Class<?> c = city.getClass();
                Method kind = c.getMethod("kind", int.class, int.class);
                out.add(new AtlasNetwork.Place((String) c.getField("name").get(city),
                        c.getField("x0").getInt(city), c.getField("z0").getInt(city),
                        c.getField("x1").getInt(city), c.getField("z1").getInt(city), built(city, kind)));
            }
            Class<?> sites = Class.forName("dev.elysium.atlas.site.Sites", true, atlas.getClass().getClassLoader());
            for (Object site : (List<?>) sites.getMethod("of", atlas.getClass()).invoke(null, atlas)) {
                if (!String.valueOf(get(site, "id")).contains("warp")) continue;
                int x = (int) get(site, "x0"), z = (int) get(site, "z0");
                out.add(new AtlasNetwork.Place((String) get(site, "id"), x, z, x + (int) get(site, "sx"), z + (int) get(site, "sz")));
            }
        } catch (ReflectiveOperationException | ClassCastException changed) {
            LOG.warn("Atlas roads: elysium_atlas places could not be read", changed);
        }
        return out;
    }

    /** A city column that holds anything: kind 0 is open country. */
    private static AtlasNetwork.Footprint built(Object city, Method kind) {
        return (x, z) -> {
            try {
                return (int) kind.invoke(city, x, z) != 0;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("city kind at " + x + ", " + z, e);
            }
        };
    }

    private static Object get(Object record, String component) throws ReflectiveOperationException {
        Method accessor = record.getClass().getMethod(component);
        return accessor.invoke(record);
    }
}
