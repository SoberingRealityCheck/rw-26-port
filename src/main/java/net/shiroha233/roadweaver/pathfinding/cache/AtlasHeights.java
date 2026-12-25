package net.shiroha233.roadweaver.pathfinding.cache;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.shiroha233.roadweaver.config.ConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Terrain height from the elysium_atlas mod, when it is installed and drives this world.
 *
 * Route planning only needs the shape of the land, and the atlas knows that from a table lookup. Asking the generator
 * instead runs the whole noise stack down every sampled column, which is what made planning around a moving player cost
 * several cores. The height here is the same sum the atlas feeds Tectonic (column height plus local hills scaled by
 * regional roughness), without Tectonic's own small noise. Road surfaces are still measured from the real generator
 * (AccurateHeightSampler), so this only steers where a road goes.
 *
 * Reached through method handles so RoadWeaver has no build dependency on the atlas mod.
 */
public final class AtlasHeights {
    private static final Logger LOG = LoggerFactory.getLogger("RoadWeaver/AtlasHeights");

    private final MethodHandle column, columnHeight, columnFluid, hills, roughness;
    /** Planner cost of water, as blocks above its surface: lakes are gone round, creeks still crossed. */
    private static final int WATER_RISE = 12;
    private final Object atlas;

    private AtlasHeights(Object atlas, MethodHandle column, MethodHandle columnHeight, MethodHandle columnFluid,
                         MethodHandle hills, MethodHandle roughness) {
        this.atlas = atlas;
        this.column = column;
        this.columnHeight = columnHeight;
        this.columnFluid = columnFluid;
        this.hills = hills;
        this.roughness = roughness;
    }

    /** Null when the atlas mod is absent, inactive for this world, or has a different shape than expected. */
    public static AtlasHeights find() {
        try {
            ClassLoader loader = AtlasHeights.class.getClassLoader();
            Class<?> atlasClass = Class.forName("dev.elysium.atlas.Atlas", true, loader);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            if (!(boolean) lookup.findStatic(atlasClass, "active", MethodType.methodType(boolean.class)).invoke()) {
                return null;
            }
            Object atlas = lookup.findStatic(atlasClass, "get", MethodType.methodType(atlasClass)).invoke();
            Class<?> columnClass = Class.forName("dev.elysium.atlas.Water$Column", true, loader);
            Class<?> terrainClass = Class.forName("dev.elysium.atlas.Terrain", true, loader);
            AtlasHeights heights = new AtlasHeights(atlas,
                    lookup.findVirtual(atlasClass, "column", MethodType.methodType(columnClass, int.class, int.class)),
                    lookup.findVirtual(columnClass, "height", MethodType.methodType(double.class)),
                    lookup.findVirtual(columnClass, "fluid", MethodType.methodType(int.class)),
                    lookup.findVirtual(atlasClass, "hills", MethodType.methodType(double.class, int.class, int.class)),
                    lookup.findStatic(terrainClass, "roughness", MethodType.methodType(double.class, atlasClass, int.class, int.class)));
            LOG.info("Road planning reads terrain height from the atlas");
            return heights;
        } catch (ClassNotFoundException absent) {
            return null;
        } catch (Throwable changed) {
            LOG.warn("elysium_atlas is present but its height methods could not be used; sampling the generator", changed);
            return null;
        }
    }

    public Object atlas() {
        return atlas;
    }

    /** A river or lake stands over this column. */
    public boolean wet(int x, int z) {
        try {
            Object c = column.invoke(atlas, x, z);
            return (int) columnFluid.invoke(c) > (double) columnHeight.invoke(c);
        } catch (Throwable t) {
            throw new IllegalStateException("atlas water at " + x + ", " + z, t);
        }
    }

    /** One above the top water block, or Integer.MIN_VALUE on dry land. */
    public int waterTop(int x, int z) {
        try {
            Object c = column.invoke(atlas, x, z);
            int fluid = (int) columnFluid.invoke(c);
            return fluid > (double) columnHeight.invoke(c) ? fluid : Integer.MIN_VALUE;
        } catch (Throwable t) {
            throw new IllegalStateException("atlas water at " + x + ", " + z, t);
        }
    }

    /** What a traveller stands on: the ground, or the water's top. */
    public int surface(int x, int z) {
        try {
            Object c = column.invoke(atlas, x, z);
            double h = (double) columnHeight.invoke(c);
            double local = (double) hills.invoke(atlas, x, z);
            if (local != 0) h += local * (double) roughness.invoke(atlas, x, z);
            return (int) Math.floor(Math.max(h, (int) columnFluid.invoke(c)));
        } catch (Throwable t) {
            throw new IllegalStateException("atlas surface at " + x + ", " + z, t);
        }
    }

    public int height(int x, int z) {
        try {
            Object c = column.invoke(atlas, x, z);
            double h = (double) columnHeight.invoke(c);
            double local = (double) hills.invoke(atlas, x, z);
            if (local != 0) h += local * (double) roughness.invoke(atlas, x, z);
            // inland water is invisible to the planner's sea-level test, so show it as a rise to go round
            if (ConfigService.get().planning().atlasRoads()) {
                int fluid = (int) columnFluid.invoke(c);
                if (fluid > h) h = fluid + WATER_RISE;
            }
            return (int) Math.floor(h);
        } catch (Throwable t) {
            throw new IllegalStateException("atlas height at " + x + ", " + z, t);
        }
    }
}
