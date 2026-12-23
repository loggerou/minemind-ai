package dev.minemind;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

public final class Hazards {
    private static final Set<String> HARMFUL = Set.of("fire", "soul_fire", "magma_block", "cactus", "campfire",
            "soul_campfire", "powder_snow", "sweet_berry_bush", "wither_rose", "cobweb", "pointed_dripstone");

    public static String id(BlockState s) { return BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString(); }

    public static boolean loaded(Level l, BlockPos p) {
        return !l.isOutsideBuildHeight(p) && l.hasChunk(p.getX() >> 4, p.getZ() >> 4);
    }

    public static boolean harmful(BlockState s) {
        return s.getFluidState().is(FluidTags.LAVA)
                || HARMFUL.contains(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath());
    }

    public static boolean passable(Level l, BlockPos p) {
        if (!loaded(l, p)) return false;
        BlockState s = l.getBlockState(p);
        return !harmful(s) && s.getFluidState().isEmpty() && s.getCollisionShape(l, p).isEmpty();
    }

    public static boolean floor(Level l, BlockPos p) {
        if (!loaded(l, p)) return false;
        BlockState s = l.getBlockState(p);
        return !harmful(s) && s.isFaceSturdy(l, p, Direction.UP);
    }

    public static boolean standable(Level l, BlockPos feet) {
        return passable(l, feet) && passable(l, feet.above()) && floor(l, feet.below());
    }

    /** True if breaking p cannot release a fluid, drop gravel on the player or remove their footing. */
    public static boolean canBreak(Level l, BlockPos p, BlockPos feet) {
        if (!loaded(l, p) || p.equals(feet.below())) return false;
        BlockState s = l.getBlockState(p);
        if (s.isAir() || s.getDestroySpeed(l, p) < 0 || s.hasBlockEntity()) return false;
        for (Direction d : Direction.values()) {
            BlockPos n = p.relative(d);
            if (!loaded(l, n) || !l.getBlockState(n).getFluidState().isEmpty()) return false;
        }
        boolean overHead = p.getX() == feet.getX() && p.getZ() == feet.getZ() && p.getY() > feet.getY();
        return !(overHead && l.getBlockState(p.above()).getBlock() instanceof FallingBlock);
    }
}
