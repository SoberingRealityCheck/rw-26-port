package net.shiroha233.roadweaver.features.path.pathlogic.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.shiroha233.roadweaver.config.ModConfig;
import net.shiroha233.roadweaver.core.model.RoadSegmentPlacement;
import net.shiroha233.roadweaver.planning.AtlasNetwork;

import java.util.List;
import java.util.Map;

/**
 * A road the land is taking back. Nothing is cut or filled: the track is laid into whatever ground is there,
 * in blocks that belong to that ground, with a ragged edge of varying width and stretches that nearly vanish.
 * Every choice comes from the world seed and the block's position.
 */
final class BlendedPaver {
    private BlendedPaver() {}

    /** What a worn track looks like on one kind of ground: loose wear, and the older hard surface under it. */
    private record Palette(Block[] worn, Block[] old, Block plant) {}

    private static final Palette SOIL = new Palette(
            new Block[]{Blocks.COARSE_DIRT, Blocks.DIRT_PATH, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT},
            new Block[]{Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE}, Blocks.SHORT_GRASS);
    private static final Palette SAND = new Palette(
            new Block[]{Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.COARSE_DIRT, Blocks.SANDSTONE},
            new Block[]{Blocks.GRAVEL, Blocks.SMOOTH_SANDSTONE, Blocks.ANDESITE}, Blocks.SHORT_DRY_GRASS);
    private static final Palette RED = new Palette(
            new Block[]{Blocks.RED_SANDSTONE, Blocks.COARSE_DIRT, Blocks.DYED_TERRACOTTA.brown(),
                    Blocks.PACKED_MUD},
            new Block[]{Blocks.GRAVEL, Blocks.GRANITE, Blocks.SMOOTH_RED_SANDSTONE}, Blocks.SHORT_DRY_GRASS);
    private static final Palette ROCK = new Palette(
            new Block[]{Blocks.GRAVEL, Blocks.ANDESITE, Blocks.COBBLESTONE},
            new Block[]{Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE}, Blocks.SHORT_GRASS);
    private static final Palette SNOW = new Palette(
            new Block[]{Blocks.GRAVEL, Blocks.COARSE_DIRT},
            new Block[]{Blocks.GRAVEL, Blocks.COBBLESTONE}, Blocks.SHORT_GRASS);

    /** Only natural ground is ever replaced, so buildings and tree trunks are left alone. */
    private static final Map<Block, Palette> GROUND = Map.ofEntries(
            Map.entry(Blocks.GRASS_BLOCK, SOIL), Map.entry(Blocks.DIRT, SOIL), Map.entry(Blocks.COARSE_DIRT, SOIL),
            Map.entry(Blocks.PODZOL, SOIL), Map.entry(Blocks.ROOTED_DIRT, SOIL), Map.entry(Blocks.MOSS_BLOCK, SOIL),
            Map.entry(Blocks.MUD, SOIL), Map.entry(Blocks.MYCELIUM, SOIL),
            Map.entry(Blocks.SAND, SAND), Map.entry(Blocks.SANDSTONE, SAND), Map.entry(Blocks.GRAVEL, ROCK),
            Map.entry(Blocks.RED_SAND, RED), Map.entry(Blocks.RED_SANDSTONE, RED), Map.entry(Blocks.TERRACOTTA, RED),
            Map.entry(Blocks.DYED_TERRACOTTA.white(), RED), Map.entry(Blocks.DYED_TERRACOTTA.orange(), RED),
            Map.entry(Blocks.DYED_TERRACOTTA.yellow(), RED), Map.entry(Blocks.DYED_TERRACOTTA.brown(), RED),
            Map.entry(Blocks.DYED_TERRACOTTA.red(), RED), Map.entry(Blocks.DYED_TERRACOTTA.lightGray(), RED),
            Map.entry(Blocks.STONE, ROCK), Map.entry(Blocks.ANDESITE, ROCK), Map.entry(Blocks.GRANITE, ROCK),
            Map.entry(Blocks.DIORITE, ROCK), Map.entry(Blocks.TUFF, ROCK), Map.entry(Blocks.CALCITE, ROCK),
            Map.entry(Blocks.SNOW_BLOCK, SNOW));

    static void pave(WorldGenLevel world, RoadSegmentPlacement seg, int index, List<BlockPos> centers, ModConfig cfg) {
        BlockPos middle = centers.get(index);
        double half = 1;
        for (BlockPos p : seg.positions()) {
            half = Math.max(half, Math.hypot(p.getX() - middle.getX(), p.getZ() - middle.getZ()));
        }
        half = Math.min(half, 4);
        int reach = (int) Math.ceil(half) + 3;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                column(world, middle.getX() + dx, middle.getZ() + dz, index, centers, half, cfg);
            }
        }
    }

    private static void column(WorldGenLevel world, int x, int z, int index, List<BlockPos> centers,
                               double half, ModConfig cfg) {
        double nearest = Double.MAX_VALUE;
        int closest = index;
        for (int i = Math.max(0, index - 8); i < Math.min(centers.size(), index + 9); i++) {
            BlockPos c = centers.get(i);
            double d = Math.hypot(x - c.getX(), z - c.getZ());
            if (d < nearest) {
                nearest = d;
                closest = i;
            }
        }
        if (nearest > half + 3) return;

        long seed = world.getSeed();
        double wear = cfg.planning().roadWear();
        // a river crossing has its own wear, so it comes before the fraying of the track
        if (cfg.planning().atlasRoads() && nearest <= half + 0.5
                && OldCrossing.place(world, x, z, closest, centers, wear)) return;
        // the width swells and pinches along the road; the edge itself is ragged
        double width = half * (0.85 + 0.45 * field(seed, 21, x, z, 29)) + 0.9 * field(seed, 22, x, z, 5);
        double fade = 1.6 + 1.2 * field(seed, 23, x, z, 41);
        double cover = Math.min(1, Math.max(0, (width + fade / 2 - nearest) / fade));
        if (cover == 0) return;
        // long stretches the land has all but taken back
        double kept = Math.min(0.97, Math.max(0.06, 0.95 - wear + 0.75 * field(seed, 24, x, z, 67)));
        double roll = AtlasNetwork.unit(AtlasNetwork.mix(seed, ((long) x << 32) ^ (z & 0xffffffffL)));
        if (0.55 * roll + 0.225 * (field(seed, 25, x, z, 3.5) + 1) >= cover * kept) return;

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(
                x, world.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
        // step down through plants, snow layers, trunks and leaves to the ground itself
        Palette palette = null;
        for (int down = 0; down < 12 && palette == null; down++, pos.move(0, -1, 0)) {
            BlockState state = world.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) return;
            palette = GROUND.get(state.getBlock());
            if (palette != null) break;
        }
        if (palette == null || StructureAvoidanceService.shouldAvoid(world, pos)) return;
        // a lone lump standing proud of the ground is a boulder, not somewhere a track was laid
        int open = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (world.getBlockState(pos.relative(side)).canBeReplaced()) open++;
        }
        if (open >= 3) return;

        boolean oldSurface = nearest < half * 0.7 && field(seed, 26, x, z, 53) > 0.3;
        Block[] blocks = oldSurface ? palette.old() : palette.worn();
        double pick = (field(seed, 27, x, z, 4) + 1) / 2 * 0.7 + roll * 0.3;
        world.setBlock(pos, blocks[Math.min(blocks.length - 1, (int) (pick * blocks.length))].defaultBlockState(), 2);

        // clear what was growing in the worn middle, and let a little grow back toward the edges
        BlockPos above = pos.above();
        BlockState plant = world.getBlockState(above);
        if (!plant.getFluidState().isEmpty()) return;
        if (!plant.isAir() && plant.canBeReplaced() && cover > 0.8) {
            world.setBlock(above, Blocks.AIR.defaultBlockState(), 2);
            if (world.getBlockState(above.above()).is(plant.getBlock())) {
                world.setBlock(above.above(), Blocks.AIR.defaultBlockState(), 2);
            }
            plant = Blocks.AIR.defaultBlockState();
        }
        double regrow = AtlasNetwork.unit(AtlasNetwork.mix(seed + 1, ((long) x << 32) ^ (z & 0xffffffffL)));
        BlockState sprout = palette.plant().defaultBlockState();
        if (plant.isAir() && regrow < 0.04 + 0.2 * (1 - cover) && sprout.canSurvive(world, above)) {
            world.setBlock(above, sprout, 2);
        }
    }

    /** Smooth noise over the map, about -1 to 1, with features roughly {@code size} blocks across. */
    private static double field(long seed, int salt, int x, int z, double size) {
        long s = AtlasNetwork.mix(seed, salt);
        return (AtlasNetwork.noise(s, (x + 0.4 * z) / size) + AtlasNetwork.noise(s + 1, (z - 0.4 * x) / size)) / 2;
    }
}
