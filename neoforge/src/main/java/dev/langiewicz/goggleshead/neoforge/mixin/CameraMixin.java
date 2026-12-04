package dev.langiewicz.goggleshead.neoforge.mixin;

import dev.langiewicz.goggleshead.client.GogglesHead;
import dev.langiewicz.goggleshead.core.ViewAngles;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the head offset to the first-person camera (NeoForge).
 *
 * <p>NeoForge's {@code ViewportEvent.ComputeCameraAngles} is not enough: {@code alignWithEntity}
 * skips it while riding a minecart that interpolates its movement, and overwrites the angles
 * afterwards while the player sleeps. Like on Fabric, the offset is therefore added at the tail of
 * {@code alignWithEntity}, after every path has set the rotation and before the view matrix, cull
 * frustum and render state are derived from it. The roll other mods set through the event is kept.
 */
@Mixin(Camera.class)
abstract class CameraMixin {

	@Shadow
	private float xRot;

	@Shadow
	private float yRot;

	@Shadow
	private float roll;

	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot, float roll);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void goggleshead$applyHeadOffset(float partialTicks, CallbackInfo ci) {
		if (this.detached) {
			return; // third person: the orbit position was already computed from the unmodified rotation
		}
		ViewAngles entity = new ViewAngles(this.yRot, this.xRot, this.roll);
		ViewAngles view = GogglesHead.cameraView(entity);
		if (!view.equals(entity)) {
			this.setRotation(view.yaw(), view.pitch(), view.roll());
		}
	}
}
