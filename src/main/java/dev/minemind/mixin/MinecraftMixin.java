package dev.minemind.mixin;

import dev.minemind.Controls;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla resets block-breaking progress every tick when the attack key is up. Suppress that while the bot mines. */
@Mixin(Minecraft.class)
public class MinecraftMixin {
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void minemind$keepBreaking(boolean down, CallbackInfo ci) {
        if (Controls.isMining()) ci.cancel();
    }
}
