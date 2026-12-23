package dev.minemind;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.component.SwingAnimation;

/** The only place that moves the player, aims and breaks blocks. Uses normal client input paths. */
public final class Controls {
    private static BlockPos breaking;
    private static boolean pressed;

    public static boolean isMining() { return breaking != null; }

    public static void lookAt(Vec3 target) {
        var p = Minecraft.getInstance().player;
        Vec3 d = target.subtract(p.getEyePosition());
        double flat = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, flat));
        p.setYRot(p.getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - p.getYRot()), -45f, 45f));
        p.setXRot(Mth.clamp(pitch, -90f, 90f));
    }

    public static void move(boolean forward, boolean back, boolean jump) {
        var o = Minecraft.getInstance().options;
        o.keyUp.setDown(forward);
        o.keyDown.setDown(back);
        o.keyJump.setDown(jump);
        pressed = true;
    }

    public static void use(boolean down) {
        Minecraft.getInstance().options.keyUse.setDown(down);
        pressed = true;
    }

    public static void mine(BlockPos pos, Direction face) {
        var mc = Minecraft.getInstance();
        lookAt(Vec3.atCenterOf(pos));
        if (!pos.equals(breaking)) {
            stopMining();
            breaking = pos.immutable();
            mc.gameMode.startDestroyBlock(pos, face);
        } else {
            mc.gameMode.continueDestroyBlock(pos, face);
        }
        p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
    }

    public static void stopMining() {
        if (breaking == null) return;
        breaking = null;
        var gm = Minecraft.getInstance().gameMode;
        if (gm != null) gm.stopDestroyBlock();
    }

    /** Releases only what the bot pressed, so manual play is not disturbed while idle. */
    public static void release() {
        stopMining();
        if (!pressed) return;
        move(false, false, false);
        use(false);
        pressed = false;
    }
}
