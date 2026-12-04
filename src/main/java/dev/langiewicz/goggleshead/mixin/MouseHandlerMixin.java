package dev.langiewicz.goggleshead.mixin;

import dev.langiewicz.goggleshead.client.GogglesHead;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code MouseHandler.handleAccumulatedMovement()} runs once per rendered frame (from
 * {@code Minecraft.runTick}) right before the frame is drawn, which is exactly where vanilla turns
 * the player with the mouse. Turning the player here keeps head tracking as smooth as mouse look.
 */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {

	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "handleAccumulatedMovement", at = @At("RETURN"))
	private void goggleshead$applyHeadTracking(CallbackInfo ci) {
		GogglesHead.onFrame(this.minecraft);
	}
}
