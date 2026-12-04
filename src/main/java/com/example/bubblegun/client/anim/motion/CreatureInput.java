package com.example.bubblegun.client.anim.motion;

/**
 * What the motion of a summoner-expansion creature depends on. The action values come from the entity: they
 * start at 1 when the action happens and run down to 0 (attack, special, hurt); death runs up from 0 to 1.
 *
 * @param time        the creature's age in ticks, with the frame's fraction
 * @param limbAngle   distance walked (vanilla limb angle)
 * @param limbDistance walking speed 0..1 (vanilla limb distance)
 * @param attack      attack animation left, 1..0
 * @param special     special ability animation left, 1..0
 * @param hurt        hurt flinch left, 1..0
 * @param death       death animation progress, 0..1
 * @param headYaw     head turn relative to the body, degrees
 * @param headPitch   head pitch, degrees
 */
public record CreatureInput(float time, float limbAngle, float limbDistance, float attack, float special, float hurt,
                            float death, float headYaw, float headPitch) {

    /** A creature at rest at this time (for previews). */
    public static CreatureInput idle(float time) {
        return new CreatureInput(time, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
    }
}
