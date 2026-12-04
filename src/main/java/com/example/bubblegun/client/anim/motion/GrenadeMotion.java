package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;

/**
 * Motion of a thrown soap grenade: it faces its flight direction, tumbles forward end over end and rocks from side
 * to side with every turn, like a real thrown grenade.
 */
public final class GrenadeMotion {

    public static final Rig RIG = Rig.of("grenade");
    private static final int GRENADE = RIG.part("grenade");
    /** How far, in radians, the grenade rocks around its flight direction while tumbling. */
    private static final float WOBBLE = (float) Math.toRadians(20.0);

    private GrenadeMotion() {
    }

    /**
     * Sets the pose for this moment.
     *
     * @param flightYawDegrees the direction of flight
     * @param spinDegrees      how far it has tumbled
     */
    public static void pose(float flightYawDegrees, float spinDegrees, Pose out) {
        out.reset();
        float spin = (float) Math.toRadians(spinDegrees);
        out.set(GRENADE, Channel.YAW, (float) Math.toRadians(flightYawDegrees));
        out.set(GRENADE, Channel.PITCH, spin);
        out.set(GRENADE, Channel.ROLL, WOBBLE * (float) Math.sin(spin));
    }
}
