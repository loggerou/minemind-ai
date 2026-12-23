package dev.minemind;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.stream.StreamSupport;

/** Finite state machine. step() is ordered by priority: hazards, combat, food/health, inventory, mining. */
public class MiningController {
    public enum State { IDLE, SCANNING, PATHFINDING, MOVING, MINING, COLLECTING, EATING, COMBAT,
        RETREATING, RETURNING_HOME, PAUSED, EMERGENCY_STOP }

    public static final MiningController INSTANCE = new MiningController();

    public State state = State.IDLE;
    public BlockPos target, home;
    private final TargetFinder finder = new TargetFinder();
    private Pathfinder search;
    private List<BlockPos> path;
    private int pathIndex, replans, stuckTicks, turns, homeSegments, collectTicks, lastItems;
    private double stuckBest;
    private BlockPos collectAt;
    private Direction stripDir;
    private boolean returningHome, eating, recovering, fleeing;
    private ClientLevel world;

    public boolean isRunning() {
        return state != State.IDLE && state != State.PAUSED && state != State.EMERGENCY_STOP;
    }

    public void start() {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        if (MiningConfig.get().targets.isEmpty() && MiningConfig.get().mode == MiningConfig.Mode.ORE_HUNT) {
            Notifier.send("no_targets");
            return;
        }
        world = Minecraft.getInstance().level;
        if (home == null) home = p.blockPosition();
        stripDir = p.getDirection();
        finder.reset();
        clearRoute();
        target = collectAt = null;
        returningHome = eating = recovering = fleeing = false;
        replans = turns = 0;
        lastItems = InventoryManager.totalItems();
        state = State.SCANNING;
        Notifier.send("started");
    }

    public void stop(String reason) {
        halt(State.IDLE, reason);
    }

    public void emergencyStop() {
        halt(State.EMERGENCY_STOP, "emergency");
        Notifier.send("emergency");
    }

    public void togglePause() {
        if (isRunning()) halt(State.PAUSED, "paused");
        else if (state == State.PAUSED && world == Minecraft.getInstance().level) {
            returningHome = false;
            lastItems = InventoryManager.totalItems();
            state = State.SCANNING;
        }
    }

    private void halt(State next, String reason) {
        state = next;
        clearRoute();
        eating = fleeing = false;
        // Always release, even with no player, so manual block breaking is never left suppressed.
        Controls.release();
        Stats.get().lastStopReason = reason;
        Stats.save();
    }

    public void tick() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.level != world) {
            if (world != null) {
                // Left the world or changed dimension: stored positions are meaningless now.
                halt(State.IDLE, "world_changed");
                world = null;
                home = null;
            }
            return;
        }
        if (!isRunning()) return;
        if (!mc.player.isAlive()) { stop("death"); return; }
        // Any open screen (inventory, chest, menu) suspends the bot so it never fights the user.
        if (mc.gui.screen() != null) { Controls.release(); return; }
        try {
            Stats.get().activeTicks++;
            int items = InventoryManager.totalItems();
            if (items > lastItems) Stats.get().itemsCollected += items - lastItems;
            lastItems = items;
            step(mc.player, mc.level);
        } catch (RuntimeException e) {
            MineMindClient.LOG.error("Bot failed", e);
            emergencyStop();
        }
    }

    private void step(LocalPlayer p, ClientLevel level) {
        MiningConfig c = MiningConfig.get();
        BlockPos feet = p.blockPosition();

        if (p.isInLava() || p.isOnFire() && Hazards.harmful(level.getBlockState(feet))) { escape(p, level, feet); return; }
        if (p.isUnderWater() && p.getAirSupply() < p.getMaxAirSupply() / 3) {
            Controls.stopMining();
            Controls.lookAt(p.getEyePosition().add(0.01, 1, 0.01));
            Controls.move(false, false, true);
            state = State.RETREATING;
            return;
        }

        var threats = CombatManager.threats();
        if (!threats.isEmpty()) {
            if (!fleeing && state != State.COMBAT) Notifier.send("enemy");
            if (CombatManager.mustFlee(threats)) {
                if (!fleeing) { clearRoute(); fleeing = true; }
                state = State.RETREATING;
                if (path == null && search == null) {
                    BlockPos spot = CombatManager.fleeSpot(threats.get(0));
                    if (spot == null) { CombatManager.fight(threats.get(0)); return; }
                    search = new Pathfinder(level, feet, spot, spot::equals, true);
                }
                follow(p, level, State.RETREATING);
            } else {
                fleeing = false;
                clearRoute();
                state = State.COMBAT;
                CombatManager.fight(threats.get(0));
            }
            return;
        }
        if (fleeing || state == State.COMBAT || state == State.RETREATING) { fleeing = false; clearRoute(); Controls.release(); state = State.SCANNING; }

        int food = p.getFoodData().getFoodLevel();
        boolean low = p.getHealth() <= c.minHealth;
        if (food <= c.eatBelow || low && food < 18) eating = true;
        if (eating) {
            boolean critical = p.getHealth() <= Math.max(4, c.minHealth / 2);
            int slot = food >= 18 && !critical ? -1 : InventoryManager.foodSlot(critical);
            // With a full hunger bar only a golden apple can be eaten.
            if (slot >= 0 && food >= 20 && !InventoryManager.id(p.getInventory().getItem(slot)).equals("minecraft:golden_apple")) slot = -1;
            if (slot >= 0) {
                state = State.EATING;
                Controls.stopMining();
                Controls.move(false, false, false);
                if (!InventoryManager.hold(slot, 7)) return;
                Controls.lookAt(p.getEyePosition().add(0.01, 1, 0.01));
                Controls.use(true);
                return;
            }
            eating = false;
            Controls.use(false);
            if (food <= c.eatBelow && !returningHome) { finish("no_food"); return; }
        }

        if (low && !recovering) { recovering = true; Notifier.send("low_health"); }
        if (recovering && food < 18) {
            // No food and no natural regeneration: waiting would never end, so head home instead.
            recovering = false;
            if (!returningHome) { finish("no_food"); return; }
        }
        if (recovering) {
            if (p.getHealth() < Math.min(20, c.minHealth + 6)) { Controls.release(); state = State.RETREATING; return; }
            recovering = false;
        }

        if (returningHome) { goHome(p, level, feet); return; }

        if (InventoryManager.freeSlots() == 0) {
            if (!InventoryManager.dropJunk()) finish("inventory_full");
            return;
        }

        if (collectAt != null) { collect(p, level, feet); return; }

        if (target != null && !c.targets.containsKey(Hazards.id(level.getBlockState(target)))) {
            BlockState now = level.getBlockState(target);
            if (now.isAir()) { collectAt = target; collectTicks = 0; }
            target = null;
            clearRoute();
            return;
        }

        if (target == null && path == null && search == null) {
            state = State.SCANNING;
            BlockPos next = finder.best(level, feet);
            if (next == null) {
                Controls.release();
                if (!finder.scan(level, feet)) return;
                next = finder.best(level, feet);
            }
            if (next != null) {
                target = next;
                replans = 0;
                if (Hazards.id(level.getBlockState(next)).contains("diamond")) Notifier.send("diamond");
            } else if (c.mode == MiningConfig.Mode.STRIP) {
                BlockPos goal = feet.relative(stripDir, 8);
                search = new Pathfinder(level, feet, goal, goal::equals, true);
            } else {
                finish("completed");
                return;
            }
        }

        if (target != null && canReach(feet, target) && p.onGround()) {
            clearRoute();
            Controls.move(false, false, false);
            mineBlock(p, level, target);
            return;
        }
        if (target != null && path == null && search == null) {
            BlockPos t = target;
            search = new Pathfinder(level, feet, t, n -> canReach(n, t), false);
        }
        follow(p, level, State.MOVING);
    }

    private static boolean canReach(BlockPos feet, BlockPos t) {
        return !t.equals(feet.below())
                && Vec3.atBottomCenterOf(feet).add(0, 1.62, 0).distanceTo(Vec3.atCenterOf(t)) <= 4.0;
    }

    /** Mines pos, or whatever is in the line of sight to it, if that is safe. */
    private void mineBlock(LocalPlayer p, ClientLevel level, BlockPos pos) {
        var hit = level.clip(new ClipContext(p.getEyePosition(), Vec3.atCenterOf(pos),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        boolean blockHit = hit.getType() == HitResult.Type.BLOCK;
        BlockPos actual = blockHit ? hit.getBlockPos() : pos;
        Direction face = blockHit ? hit.getDirection() : Direction.UP;
        if (!Hazards.canBreak(level, actual, p.blockPosition())) { fail(); return; }
        BlockState s = level.getBlockState(actual);
        switch (ToolManager.select(s)) {
            case NONE -> finish("no_tool");
            case WAIT -> Controls.stopMining();
            case READY -> {
                state = State.MINING;
                stuckTicks++;
                if (stuckTicks > 600) { fail(); return; }
                Controls.mine(actual, face);
                if (level.getBlockState(actual).isAir()) countBroken(Hazards.id(s));
            }
        }
    }

    private void countBroken(String id) {
        Stats.get().blocks++;
        if (id.endsWith("_ore") || id.equals("minecraft:ancient_debris")) Stats.get().ores++;
        if (id.contains("diamond_ore")) Stats.get().diamonds++;
        stuckTicks = 0;
    }

    private void follow(LocalPlayer p, ClientLevel level, State moving) {
        if (search != null) {
            state = State.PATHFINDING;
            Controls.release();
            search.step(MiningConfig.get().pathNodesPerTick);
            if (!search.finished) return;
            path = search.path;
            search = null;
            pathIndex = 0;
            stuckTicks = 0;
            stuckBest = Double.MAX_VALUE;
            if (path == null || path.isEmpty()) { path = null; fail(); }
            return;
        }
        if (path == null) return;
        if (!p.onGround() && !p.isInWater()) return;
        if (pathIndex >= path.size()) { path = null; return; }

        BlockPos feet = p.blockPosition();
        BlockPos w = path.get(pathIndex);
        double dx = w.getX() + 0.5 - p.getX(), dz = w.getZ() + 0.5 - p.getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 0.35 && Math.abs(p.getY() - w.getY()) < 0.6) {
            pathIndex++;
            stuckTicks = 0;
            stuckBest = Double.MAX_VALUE;
            return;
        }
        if (Math.abs(w.getX() - feet.getX()) + Math.abs(w.getZ() - feet.getZ()) > 1) { fail(); return; }
        for (BlockPos cell : Pathfinder.required(feet, w)) {
            if (Hazards.passable(level, cell)) continue;
            Controls.move(false, false, false);
            mineBlock(p, level, cell);
            return;
        }
        if (!Hazards.floor(level, w.below())) { fail(); return; }

        state = moving;
        Controls.stopMining();
        Controls.use(false);
        Controls.lookAt(new Vec3(w.getX() + 0.5, p.getEyeY(), w.getZ() + 0.5));
        float want = (float) Math.toDegrees(Math.atan2(-dx, dz));
        boolean aligned = Math.abs(Mth.wrapDegrees(want - p.getYRot())) < 20;
        Controls.move(aligned, false, w.getY() > feet.getY() || p.isInWater());

        if (flat < stuckBest - 0.05) { stuckBest = flat; stuckTicks = 0; }
        else if (++stuckTicks > 60) fail();
    }

    private void fail() {
        clearRoute();
        Controls.release();
        stuckTicks = 0;
        if (fleeing) return;
        if (returningHome) {
            if (++replans > 3) halt(State.PAUSED, "home_unreachable");
        } else if (collectAt != null) {
            collectAt = null;
        } else if (target != null) {
            if (++replans > 3) {
                finder.skip(target);
                target = null;
                replans = 0;
            }
        } else if (MiningConfig.get().mode == MiningConfig.Mode.STRIP && ++turns < 4) {
            stripDir = stripDir.getClockWise();
        } else {
            Notifier.send("blocked");
            halt(State.PAUSED, "blocked");
        }
    }

    private void collect(LocalPlayer p, ClientLevel level, BlockPos feet) {
        state = State.COLLECTING;
        if (++collectTicks < 10) { Controls.release(); return; }
        ItemEntity item = StreamSupport.stream(level.entitiesForRendering().spliterator(), false)
                .filter(e -> e instanceof ItemEntity && e.position().distanceTo(Vec3.atCenterOf(collectAt)) < 5)
                .map(e -> (ItemEntity) e)
                .min(Comparator.comparingDouble(e -> e.distanceTo(p))).orElse(null);
        if (item == null || collectTicks > 160) { collectAt = null; clearRoute(); Controls.release(); return; }
        BlockPos at = item.blockPosition();
        if (path == null && search == null) {
            if (feet.equals(at)) {
                Controls.lookAt(new Vec3(item.getX(), p.getEyeY(), item.getZ()));
                Controls.move(true, false, false);
                return;
            }
            search = new Pathfinder(level, feet, at, at::equals, false);
        }
        follow(p, level, State.COLLECTING);
    }

    private void escape(LocalPlayer p, ClientLevel level, BlockPos feet) {
        state = State.RETREATING;
        clearRoute();
        Controls.stopMining();
        BlockPos best = null;
        for (BlockPos q : BlockPos.betweenClosed(feet.offset(-5, -1, -5), feet.offset(5, 3, 5))) {
            if (Hazards.standable(level, q) && (best == null || q.distSqr(feet) < best.distSqr(feet))) best = q.immutable();
        }
        if (best != null) Controls.lookAt(new Vec3(best.getX() + 0.5, p.getEyeY(), best.getZ() + 0.5));
        Controls.move(best != null, false, true);
    }

    /** Stop condition: walk home if there is one, otherwise wait in place. */
    private void finish(String reason) {
        Notifier.send(reason);
        Stats.get().lastStopReason = reason;
        clearRoute();
        Controls.release();
        target = collectAt = null;
        if (home == null || returningHome) { halt(State.PAUSED, reason); return; }
        returningHome = true;
        replans = homeSegments = 0;
        Notifier.send("returning");
    }

    private void goHome(LocalPlayer p, ClientLevel level, BlockPos feet) {
        if (feet.distSqr(home) <= 4) { halt(State.PAUSED, Stats.get().lastStopReason); Notifier.send("home"); return; }
        if (path == null && search == null) {
            if (++homeSegments > 40) { halt(State.PAUSED, "home_unreachable"); return; }
            BlockPos h = home;
            search = new Pathfinder(level, feet, h, n -> n.distSqr(h) <= 2, true);
        }
        follow(p, level, State.RETURNING_HOME);
    }

    private void clearRoute() {
        search = null;
        path = null;
    }
}
