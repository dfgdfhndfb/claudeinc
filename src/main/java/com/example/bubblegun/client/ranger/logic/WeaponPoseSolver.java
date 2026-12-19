package com.example.bubblegun.client.ranger.logic;

/**
 * Places a ranger weapon in first person, every frame, from procedural layers: the hold at the hip blended into the
 * aim (the sight brought onto the crosshair), carried low while sprinting, lowered while being drawn or put away,
 * breathing and bobbing at rest, lagging behind the view's turns (sway), kicked by recoil and turned over while
 * inspected. The weapon's own space is its model's file space in blocks: the grip at the origin, y up, the muzzle
 * along -z.
 *
 * <p>Every layer turns the weapon about its grip (as a wrist would), except inspecting, which turns it about its
 * middle. The result is a {@link Placement} in view space.
 */
public final class WeaponPoseSolver {

    /** How far a fully lowered weapon drops, blocks, and how far it tips forward, radians. */
    private static final float EQUIP_DROP = 0.55f;
    private static final float EQUIP_TIP = (float) Math.toRadians(-55.0);
    /** Breathing: blocks of rise and radians of lift at rest, and its rate, radians per tick. */
    private static final float BREATH_RISE = 0.004f;
    private static final float BREATH_LIFT = (float) Math.toRadians(0.4);
    private static final float BREATH_RATE = 0.075f;
    /** Walking bob: blocks of side sway and of rise at full walking speed. */
    private static final float BOB_SIDE = 0.012f;
    private static final float BOB_RISE = 0.01f;
    /** Aiming steadies breathing and bobbing to this share. */
    private static final float AIM_STEADINESS = 0.3f;
    /** Inspecting: how far the weapon is brought towards the middle and the camera, blocks. */
    private static final Vec3 INSPECT_REACH = new Vec3(-0.12f, 0.06f, 0.1f);

    /**
     * Everything one frame's pose depends on.
     *
     * @param style         how this kind of weapon is held
     * @param eye           the sight point in the weapon's space, blocks ({@link WeaponShape#sight})
     * @param center        the weapon's middle in its space, blocks (inspecting turns it about this)
     * @param mirrored      whether it is held in the left hand (mirrors the hold across the view)
     * @param aim           how far it is raised to the eye, 0..1 (already eased)
     * @param sprint        how far it is carried for sprinting, 0..1
     * @param lowered       how far it is lowered for drawing or putting away, 0 (up) .. 1 (out of view)
     * @param time          the holder's age in ticks (with the frame's fraction), for breathing
     * @param walk          walking cycle position (the limb animator's position)
     * @param walkAmount    walking speed share, 0..1
     * @param swayYaw       sway: degrees the muzzle lags sideways
     * @param swayPitch     sway: degrees it lags up or down
     * @param swayRoll      sway: degrees it leans
     * @param recoil        this frame's recoil
     * @param inspect       how far through an inspection, 0..1, or a negative number when not inspecting
     */
    public record Input(HoldStyle style, Vec3 eye, Vec3 center, boolean mirrored, float aim, float sprint,
                        float lowered, float time, float walk, float walkAmount, float swayYaw, float swayPitch,
                        float swayRoll, RecoilSprings.Offset recoil, float inspect) {
    }

    private WeaponPoseSolver() {
    }

    /** Where the weapon is drawn this frame. */
    public static Placement solve(Input input) {
        HoldStyle style = input.style();
        float side = input.mirrored() ? -1.0f : 1.0f;
        float aim = clamp01(input.aim());
        float scale = style.scale();

        // Hip and aim: at the hip the grip sits at the style's spot, turned; aimed, the sight is on the crosshair
        // (or beside it, for a bow), canted about it.
        Vec3 hip = mirror(style.hip(), side);
        Rotation hipTurn = Rotation.yawPitchRoll(style.hipYaw() * side, style.hipPitch(), style.hipRoll() * side);
        Vec3 aimSpot = new Vec3(style.aimSide() * side, -style.eyeHeight(), -style.eyeDistance());
        Rotation aimTurn = Rotation.aboutZ(-style.aimRoll() * side);
        Vec3 aimed = aimSpot.subtract(aimTurn.rotate(input.eye().scale(scale)));
        Vec3 translation = hip.lerp(aimed, aim);
        Rotation rotation = hipTurn.slerp(aimTurn, aim);

        // Sprinting carries it low and across, less the more it is aimed.
        float sprint = clamp01(input.sprint()) * (1.0f - aim);
        if (sprint > 0.0f) {
            translation = translation.add(mirror(style.sprint(), side).scale(sprint));
            rotation = Rotation.yawPitchRoll(style.sprintYaw() * side * sprint, style.sprintPitch() * sprint,
                    style.sprintRoll() * side * sprint).then(rotation);
        }

        // Breathing and the walking bob, steadied while aiming.
        float steadiness = 1.0f - aim * (1.0f - AIM_STEADINESS);
        float breath = (float) Math.sin(input.time() * BREATH_RATE);
        float walk = clamp01(input.walkAmount()) * steadiness;
        float walkPhase = input.walk() * 0.6662f;
        translation = translation.add(new Vec3(
                (float) Math.sin(walkPhase) * BOB_SIDE * walk * side,
                breath * BREATH_RISE * steadiness + Math.abs((float) Math.cos(walkPhase)) * BOB_RISE * walk,
                0.0f));
        rotation = Rotation.aboutX(breath * BREATH_LIFT * steadiness).then(rotation);

        // Sway: the weapon lags behind the view's turns.
        rotation = Rotation.yawPitchRoll(toRadians(input.swayYaw()), toRadians(input.swayPitch()),
                toRadians(input.swayRoll())).then(rotation);

        // Recoil: kicked back and up, the muzzle thrown up and aside.
        RecoilSprings.Offset recoil = input.recoil();
        translation = translation.add(new Vec3(recoil.side() * side, recoil.up(), recoil.back()));
        rotation = Rotation.yawPitchRoll(recoil.yaw() * side, recoil.pitch(), recoil.roll() * side).then(rotation);

        // Inspecting: brought in and turned over about its middle.
        if (input.inspect() >= 0.0f) {
            InspectMotion.Angles turn = InspectMotion.at(input.inspect());
            translation = translation.add(mirror(INSPECT_REACH, side).scale(turn.reach()));
            Vec3 middle = rotation.rotate(input.center().scale(scale));
            Rotation turned = Rotation.yawPitchRoll(turn.yaw() * side, turn.pitch(), turn.roll() * side)
                    .then(rotation);
            translation = translation.add(middle).subtract(turned.rotate(input.center().scale(scale)));
            rotation = turned;
        }

        // Drawing and putting away: dropped below the view, muzzle tipped down.
        float lowered = clamp01(input.lowered());
        if (lowered > 0.0f) {
            float eased = lowered * lowered;
            translation = translation.add(new Vec3(0.0f, -EQUIP_DROP * eased, 0.0f));
            rotation = Rotation.aboutX(EQUIP_TIP * eased).then(rotation);
        }
        return new Placement(translation, rotation, scale);
    }

    private static Vec3 mirror(Vec3 point, float side) {
        return new Vec3(point.x() * side, point.y(), point.z());
    }

    private static float toRadians(float degrees) {
        return Float.isFinite(degrees) ? degrees * (float) (Math.PI / 180.0) : 0.0f;
    }

    private static float clamp01(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, Math.min(1.0f, value)) : 0.0f;
    }
}
