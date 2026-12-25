package net.shiroha233.roadweaver.features.path.pathlogic.core;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.shiroha233.roadweaver.planning.AtlasNetwork;
import net.shiroha233.roadweaver.planning.AtlasRoads;

import java.util.List;

/**
 * What is left where an old road met a river or lake of the atlas: stepping stones or a short span over a creek, a
 * broken bridge over anything wider. Which one, and where it has fallen, follow from the world seed and the crossing,
 * so every chunk of it agrees.
 */
final class OldCrossing {
    /** Water no wider than this along the road is a creek. */
    private static final int CREEK = 10;
    /** Past this only the two ends and the piers still stand. */
    private static final int HOPELESS = 100;
    private static final int STUB = 12;
    private static final Block[] STONE = {Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS,
            Blocks.CRACKED_STONE_BRICKS, Blocks.COBBLESTONE};

    private OldCrossing() {}

    /** True when the column is atlas water, whether or not anything was laid in it. */
    static boolean place(WorldGenLevel world, int x, int z, int index, List<BlockPos> centers, double wear) {
        int top = AtlasRoads.waterTop(x, z);
        if (top == Integer.MIN_VALUE) return false;
        BlockPos surface = new BlockPos(x, top - 1, z);
        if (!world.getFluidState(surface).is(FluidTags.WATER)) return false;

        int first = index, last = index;
        while (first > 0 && index - first < 160 && wet(centers.get(first - 1))) first--;
        while (last < centers.size() - 1 && last - index < 160 && wet(centers.get(last + 1))) last++;
        int width = wet(centers.get(index)) ? last - first + 1 : 1;
        long seed = world.getSeed();
        BlockPos anchor = centers.get(first);
        long crossing = AtlasNetwork.mix(seed, ((long) anchor.getX() << 32) ^ (anchor.getZ() & 0xffffffffL));
        long column = AtlasNetwork.mix(seed, ((long) x << 32) ^ (z & 0xffffffffL));
        double roll = AtlasNetwork.unit(column);

        if (width <= CREEK) {
            if (AtlasNetwork.unit(crossing) < 0.55) {
                // ford: stones set level with the water, some washed away
                if (roll < 0.7) world.setBlock(surface, (roll < 0.35 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState(), 3);
            } else if (roll >= wear * 0.6) {
                world.setBlock(surface.above(), slab(Blocks.STONE_BRICK_SLAB), 3);
            }
            return true;
        }

        BlockPos center = centers.get(index);
        boolean middle = center.getX() == x && center.getZ() == z;
        int fromBank = Math.min(index - first, last - index);
        int span = 8 + (int) (AtlasNetwork.unit(AtlasNetwork.mix(crossing, 1)) * 5);
        // the deck climbs a step or two off each bank, high enough to read as a bridge
        BlockPos deck = surface.above(1 + Math.min(2, fromBank / 2));
        if (middle && Math.floorMod((index - first) - span / 2, span) < 2) {
            for (BlockPos p = surface; world.getFluidState(p).is(FluidTags.WATER); p = p.below()) {
                world.setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), 3);
            }
            for (BlockPos p = surface.above(); p.getY() < deck.getY(); p = p.above()) {
                world.setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), 3);
            }
        }
        // the ends by each bank always stand, so the road is seen to carry on across
        double gapShare = Math.min(0.75, 0.05 + wear);
        // and every one has lost at least one stretch, somewhere in its middle half
        int breach = first + (int) (width * (0.3 + 0.4 * AtlasNetwork.unit(AtlasNetwork.mix(crossing, 2))));
        boolean fallen = fromBank > 4 && (width > HOPELESS
                ? fromBank > STUB
                : Math.abs(index - breach) <= 1 + width / 16
                        || AtlasNetwork.noise(crossing, (index - first) / 7.0) < 2 * gapShare - 1);
        if (!fallen) {
            world.setBlock(deck, STONE[(int) (roll * STONE.length)].defaultBlockState(), 3);
        } else if (roll < 0.06) {
            BlockPos bed = surface;
            while (world.getFluidState(bed.below()).is(FluidTags.WATER)) bed = bed.below();
            world.setBlock(bed, Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), 3);
        }
        return true;
    }

    private static boolean wet(BlockPos p) {
        return AtlasRoads.waterTop(p.getX(), p.getZ()) != Integer.MIN_VALUE;
    }

    private static BlockState slab(Block block) {
        return block.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    }
}
