package net.shiroha233.roadweaver.planning;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.shiroha233.roadweaver.config.ConfigService;
import net.shiroha233.roadweaver.core.model.StructureConnection;
import net.shiroha233.roadweaver.pathfinding.cache.AtlasHeights;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Roads between the elysium_atlas mod's ruined cities and warp stations, on top of the structure roads.
 * Off unless planning.atlasRoads is true. The atlas is read by reflection, so there is no build dependency.
 */
public final class AtlasRoads {
    private static final Logger LOG = LoggerFactory.getLogger("RoadWeaver/AtlasRoads");

    private static Object builtFor;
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

    private static synchronized List<AtlasNetwork.Leg> network(ServerLevel level) {
        AtlasHeights heights = AtlasHeights.find();
        if (heights == null) return List.of();
        if (builtFor != level) {
            List<AtlasNetwork.Place> places = places(heights.atlas());
            legs = AtlasNetwork.build(places, level.getSeed(), heights::height, heights::wet, level.getSeaLevel());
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
