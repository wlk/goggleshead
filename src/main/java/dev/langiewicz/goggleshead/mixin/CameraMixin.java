package dev.langiewicz.goggleshead.mixin;

import dev.langiewicz.goggleshead.client.GogglesHead;
import dev.langiewicz.goggleshead.core.HeadOffset;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the head offset to the first-person camera.
 *
 * <p>In Minecraft 26.x {@code Camera.update} calls {@code alignWithEntity}, which copies the
 * entity rotation via {@code setRotation}; only afterwards are the view matrix, cull frustum and
 * render state derived from {@code rotation}. Adjusting the rotation at the tail of
 * {@code alignWithEntity} therefore reaches every consumer consistently.
 */
@Mixin(Camera.class)
abstract class CameraMixin {

	@Unique
	private static final float MAX_PITCH = 90.0F;

	@Shadow
	@Final
	private static Vector3fc FORWARDS;

	@Shadow
	@Final
	private static Vector3fc UP;

	@Shadow
	@Final
	private static Vector3fc LEFT;

	@Shadow
	private float xRot;

	@Shadow
	private float yRot;

	@Shadow
	private boolean detached;

	@Shadow
	@Final
	private Quaternionf rotation;

	@Shadow
	@Final
	private Vector3f forwards;

	@Shadow
	@Final
	private Vector3f up;

	@Shadow
	@Final
	private Vector3f left;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void goggleshead$applyHeadOffset(float partialTicks, CallbackInfo ci) {
		if (this.detached) {
			return; // third person: the orbit position was already computed from the unmodified rotation
		}
		HeadOffset offset = GogglesHead.cameraOffset();
		if (offset.isZero()) {
			return;
		}
		if (offset.yaw() != 0 || offset.pitch() != 0) {
			float pitch = Mth.clamp(this.xRot + (float) offset.pitch(), -MAX_PITCH, MAX_PITCH);
			this.setRotation(this.yRot + (float) offset.yaw(), pitch);
		}
		if (offset.roll() != 0) {
			goggleshead$applyRoll((float) Math.toRadians(offset.roll()));
		}
	}

	/**
	 * Rolls around the view axis; positive tilts the picture as if the head leaned right.
	 * {@code alignWithEntity} always calls {@code setRotation}, which already marked the cached
	 * view matrices dirty, so they are rebuilt from the rolled quaternion later in this frame.
	 */
	@Unique
	private void goggleshead$applyRoll(float radians) {
		this.rotation.rotateZ(-radians);
		FORWARDS.rotate(this.rotation, this.forwards);
		UP.rotate(this.rotation, this.up);
		LEFT.rotate(this.rotation, this.left);
	}
}
