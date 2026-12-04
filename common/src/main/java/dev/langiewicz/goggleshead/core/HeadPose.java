package dev.langiewicz.goggleshead.core;

/**
 * One opentrack sample as published by shramko-goggles-link.
 *
 * <p>Angles are degrees in the goggles' convention: yaw &gt; 0 turns right, pitch &gt; 0 looks
 * up, roll &gt; 0 tilts towards the right shoulder. Positions are centimetres; DJI Goggles 3 only
 * report orientation, so x, y and z are always zero from that source.
 */
public record HeadPose(double x, double y, double z, double yaw, double pitch, double roll) {
}
