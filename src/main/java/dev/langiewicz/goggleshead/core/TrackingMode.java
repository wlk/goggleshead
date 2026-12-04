package dev.langiewicz.goggleshead.core;

/** How head rotation is applied inside Minecraft. */
public enum TrackingMode {
	/** Head movement turns the player: aim, crosshair and walking direction follow the head. */
	PLAYER,
	/** Head movement only rotates the first-person camera; aim stays with the mouse (free look). */
	CAMERA
}
