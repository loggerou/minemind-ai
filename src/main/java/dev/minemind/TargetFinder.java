package dev.minemind;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Scans a box around the player a slice at a time and caches the matches. */
public class TargetFinder {
    private final List<BlockPos> found = new ArrayList<>();
    private final Set<BlockPos> blacklist = new HashSet<>();
    private BlockPos origin;
    private int index;

    public void reset() { found.clear(); blacklist.clear(); origin = null; }

    public void skip(BlockPos p) { blacklist.add(p); found.remove(p); }

    private boolean valid(Level l, BlockPos p, BlockPos feet) {
        MiningConfig c = MiningConfig.get();
        if (blacklist.contains(p) || !Hazards.loaded(l, p)) return false;
        if (!c.targets.containsKey(Hazards.id(l.getBlockState(p))) || !Hazards.canBreak(l, p, feet)) return false;
        if (!c.exposedOnly) return true;
        for (Direction d : Direction.values()) if (Hazards.passable(l, p.relative(d))) return true;
        return false;
    }

    /** Returns true once a full sweep is complete. */
    public boolean scan(Level l, BlockPos feet) {
        MiningConfig c = MiningConfig.get();
        int r = Math.max(4, Math.min(c.radius, 48)), v = Math.max(2, Math.min(c.verticalRadius, 32));
        int w = r * 2 + 1, h = v * 2 + 1, total = w * w * h;
        if (origin == null) { origin = feet; index = 0; found.clear(); }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < c.scanPerTick && index < total; i++, index++) {
            m.set(origin.getX() + index % w - r, origin.getY() + index / (w * w) - v, origin.getZ() + index / w % w - r);
            if (Hazards.loaded(l, m) && c.targets.containsKey(Hazards.id(l.getBlockState(m)))) found.add(m.immutable());
        }
        if (index < total) return false;
        origin = null;
        return true;
    }

    public BlockPos best(Level l, BlockPos feet) {
        MiningConfig c = MiningConfig.get();
        found.removeIf(p -> !valid(l, p, feet));
        Comparator<BlockPos> near = Comparator.comparingDouble(p -> p.distSqr(feet));
        Comparator<BlockPos> order = c.priorityMining
                ? Comparator.<BlockPos>comparingInt(p -> -c.targets.getOrDefault(Hazards.id(l.getBlockState(p)), 1)).thenComparing(near)
                : near;
        return found.stream().min(order).orElse(null);
    }
}
