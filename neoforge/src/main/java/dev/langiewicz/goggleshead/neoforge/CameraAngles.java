package dev.langiewicz.goggleshead.neoforge;

import dev.langiewicz.goggleshead.client.GogglesHead;
import dev.langiewicz.goggleshead.core.ViewAngles;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Adds the head offset to the first-person camera through NeoForge's camera angles event (Fabric
 * does the same in a mixin). The event also carries roll, so other mods' camera roll is kept.
 */
final class CameraAngles {

	private CameraAngles() {
	}

	static void addHeadOffset(ViewportEvent.ComputeCameraAngles event) {
		if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
			return; // third person orbits around the player's own rotation
		}
		ViewAngles entity = new ViewAngles(event.getYaw(), event.getPitch(), event.getRoll());
		ViewAngles view = GogglesHead.cameraView(entity);
		if (view.equals(entity)) {
			return; // no head offset: leave the event untouched
		}
		event.setYaw(view.yaw());
		event.setPitch(view.pitch());
		event.setRoll(view.roll());
	}
}
