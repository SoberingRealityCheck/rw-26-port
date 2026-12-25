package net.shiroha233.roadweaver.pathfinding.cache;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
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

    private final MethodHandle column, columnHeight, hills, roughness;
    private final Object atlas;

    private AtlasHeights(Object atlas, MethodHandle column, MethodHandle columnHeight, MethodHandle hills, MethodHandle roughness) {
        this.atlas = atlas;
        this.column = column;
        this.columnHeight = columnHeight;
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

    public int height(int x, int z) {
        try {
            double h = (double) columnHeight.invoke(column.invoke(atlas, x, z));
            double local = (double) hills.invoke(atlas, x, z);
            if (local != 0) h += local * (double) roughness.invoke(atlas, x, z);
            return (int) Math.floor(h);
        } catch (Throwable t) {
            throw new IllegalStateException("atlas height at " + x + ", " + z, t);
        }
    }
}
