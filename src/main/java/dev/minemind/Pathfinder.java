package dev.minemind;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Predicate;

/** Incremental A*: a bounded number of nodes per tick, so the game thread is never stalled. */
public class Pathfinder {
    private record Node(BlockPos pos, Node parent, double g, double f) {}

    private final Level level;
    private final BlockPos goal;
    private final Predicate<BlockPos> done;
    private final boolean allowPartial;
    private final PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
    private final Map<BlockPos, Double> best = new HashMap<>();
    private Node closest;
    private final double startDistance;
    private int expanded;

    public List<BlockPos> path;
    public boolean finished;

    public Pathfinder(Level level, BlockPos start, BlockPos goal, Predicate<BlockPos> done, boolean allowPartial) {
        this.level = level;
        this.goal = goal;
        this.done = done;
        this.allowPartial = allowPartial;
        closest = new Node(start, null, 0, h(start));
        startDistance = h(start);
        open.add(closest);
        best.put(start, 0.0);
    }

    private double h(BlockPos p) {
        return Math.abs(p.getX() - goal.getX()) + Math.abs(p.getY() - goal.getY()) + Math.abs(p.getZ() - goal.getZ());
    }

    public void step(int budget) {
        while (!finished && budget-- > 0) {
            Node n = open.poll();
            if (n == null || expanded++ > MiningConfig.get().pathMaxNodes) {
                finished = true;
                if (allowPartial && h(closest.pos) < startDistance) path = build(closest);
                return;
            }
            if (done.test(n.pos)) { finished = true; path = build(n); return; }
            if (h(n.pos) < h(closest.pos)) closest = n;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos side = n.pos.relative(d);
                for (int dy = 1; dy >= -1; dy--) add(n, side.above(dy));
                // Safe drop of 2-3 blocks through open air
                if (Hazards.passable(level, side) && Hazards.passable(level, side.above())) {
                    for (int k = 1; k <= 3; k++) {
                        BlockPos down = side.below(k);
                        if (!Hazards.passable(level, down)) break;
                        if (k >= 2 && Hazards.floor(level, down.below())) { push(n, down, 1.5 + k); break; }
                    }
                }
            }
        }
    }

    /** Cells that must be empty to move from one feet position to an adjacent one, top first. */
    public static List<BlockPos> required(BlockPos from, BlockPos to) {
        List<BlockPos> r = new ArrayList<>(3);
        if (to.getY() > from.getY()) r.add(from.above(2));
        if (to.getY() < from.getY()) r.add(to.above(2));
        r.add(to.above());
        r.add(to);
        return r;
    }

    private void add(Node n, BlockPos to) {
        if (!Hazards.loaded(level, to) || !Hazards.floor(level, to.below())) return;
        double cost = to.getY() == n.pos.getY() ? 1 : 1.6;
        for (BlockPos c : required(n.pos, to)) {
            if (Hazards.passable(level, c)) continue;
            if (!Hazards.canBreak(level, c, n.pos)) return;
            cost += 1 + Math.min(20, level.getBlockState(c).getDestroySpeed(level, c));
        }
        push(n, to, cost);
    }

    private void push(Node n, BlockPos to, double cost) {
        double g = n.g + cost;
        if (g >= best.getOrDefault(to, Double.MAX_VALUE)) return;
        best.put(to, g);
        open.add(new Node(to, n, g, g + h(to)));
    }

    private static List<BlockPos> build(Node n) {
        List<BlockPos> r = new ArrayList<>();
        for (; n.parent != null; n = n.parent) r.add(n.pos);
        Collections.reverse(r);
        return r;
    }
}
