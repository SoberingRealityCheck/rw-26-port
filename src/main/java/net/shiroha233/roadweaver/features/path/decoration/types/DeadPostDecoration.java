package net.shiroha233.roadweaver.features.path.decoration.types;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.shiroha233.roadweaver.core.model.WoodAssets;
import net.shiroha233.roadweaver.features.path.decoration.base.OrientedDecoration;
import net.shiroha233.roadweaver.features.path.decoration.material.BiomeWoodAware;

/** What is left of a lamp post: a bare stump of one to three posts, or one lying where it fell. Never a light. */
public class DeadPostDecoration extends OrientedDecoration implements BiomeWoodAware {
    private final long roll;
    private WoodAssets wood;

    public DeadPostDecoration(BlockPos pos, Vec3i direction, WorldGenLevel world, long roll) {
        super(pos, direction, world);
        this.roll = roll;
    }

    @Override
    public void place() {
        if (!placeAllowed() || wood == null) return;
        WorldGenLevel world = this.getWorld();
        BlockPos base = this.getPos();
        Block fence = wood.fence();
        int height = 1 + (int) Math.floorMod(roll, 3L);
        if (Math.floorMod(roll >> 8, 4L) == 0) {
            Direction.Axis axis = (roll >> 16 & 1) == 0 ? Direction.Axis.X : Direction.Axis.Z;
            Direction along = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
            for (int i = 0; i <= height; i++) {
                BlockPos at = base.relative(along, i);
                if (!world.getBlockState(at).canBeReplaced() || !world.getBlockState(at.below()).isSolidRender()) return;
                world.setBlock(at, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis), 3);
            }
            return;
        }
        for (int i = 0; i < height; i++) {
            world.setBlock(base.above(i), fence.defaultBlockState(), 3);
        }
    }

    @Override
    public void setWoodType(WoodAssets assets) {
        this.wood = assets;
    }
}
