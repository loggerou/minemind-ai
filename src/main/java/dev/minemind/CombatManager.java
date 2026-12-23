package dev.minemind;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.component.SwingAnimation;

import java.util.Comparator;
import java.util.List;
import java.util.stream.StreamSupport;

public final class CombatManager {
    private static String type(Entity e) { return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath(); }

    public static List<LivingEntity> threats() {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        var mode = MiningConfig.get().combat;
        double range = mode == MiningConfig.CombatMode.AGGRESSIVE ? 10 : p.hurtTime > 0 ? 8 : 5;
        return StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
                .filter(e -> e instanceof LivingEntity le && e instanceof Enemy && le.isAlive())
                .map(e -> (LivingEntity) e)
                .filter(e -> e.distanceTo(p) <= range && p.hasLineOfSight(e))
                // Neutral mobs are left alone unless they are right next to us and we are being hurt.
                .filter(e -> !(type(e).equals("enderman") || type(e).equals("zombified_piglin") || type(e).equals("piglin"))
                        || (p.hurtTime > 0 && e.distanceTo(p) < 4))
                .sorted(Comparator.comparingDouble(e -> e.distanceTo(p)))
                .toList();
    }

    public static boolean mustFlee(List<LivingEntity> t) {
        var p = Minecraft.getInstance().player;
        return MiningConfig.get().combat == MiningConfig.CombatMode.AVOID || t.size() >= 3
                || p.getHealth() <= MiningConfig.get().minHealth;
    }

    public static void fight(LivingEntity e) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        ToolManager.selectWeapon();
        Controls.stopMining();
        Controls.use(false);
        Controls.lookAt(e.getEyePosition());
        double d = p.distanceTo(e);
        boolean creeper = type(e).equals("creeper");
        boolean ready = p.getAttackStrengthScale(0f) >= 0.95f;
        if (d <= 3.0 && ready) {
            mc.gameMode.attack(p, e);
            pp.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
            Stats.get().attacks++;
        }
        boolean back = creeper && (d < 3 || !ready && d < 6) && safe(p.getDirection().getOpposite());
        boolean forward = !back && d > 2.8 && !(creeper && !ready) && safe(p.getDirection());
        Controls.move(forward, back, false);
    }

    private static boolean safe(Direction d) {
        var mc = Minecraft.getInstance();
        BlockPos next = mc.player.blockPosition().relative(d);
        return Hazards.standable(mc.level, next);
    }

    /** A standable spot near the player that is farthest from the threat. */
    public static BlockPos fleeSpot(Entity threat) {
        var mc = Minecraft.getInstance();
        BlockPos feet = mc.player.blockPosition(), best = null;
        double score = threat.distanceToSqr(mc.player);
        for (BlockPos q : BlockPos.betweenClosed(feet.offset(-10, -2, -10), feet.offset(10, 2, 10))) {
            if (!Hazards.standable(mc.level, q)) continue;
            double s = q.distToCenterSqr(threat.position());
            if (s > score) { score = s; best = q.immutable(); }
        }
        return best;
    }
}
