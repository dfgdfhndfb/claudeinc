package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Track;
import com.example.bubblegun.warrior.WarriorMove;

import java.util.function.UnaryOperator;

/**
 * Motion of a summoner's artefact, held out in the main hand and worked rather than swung: the same moves as a whip
 * (the same controls and timings), each artefact working them its own way ({@link Kind}).
 *
 * <ul>
 *   <li>Drawing it: raised and presented.</li>
 *   <li>The marionette's strings: every move a pull on the strings ({@link #stringsMoves}).</li>
 *   <li>The conductor's staff: every move a beat of a conductor's pattern ({@link #batonMoves}).</li>
 *   <li>The bell and the crown: thrusts, strokes across, a circle overhead, a stroke down and a great thrust
 *       ({@link #heldMoves}), the bell swinging and ringing on each.</li>
 *   <li>Charge: raised and held, trembling with power.</li>
 *   <li>The ability, by the kind.</li>
 * </ul>
 */
public final class ArtifactMotion extends WeaponMotion {

    /** Which artefact, and so how its moves are accented. */
    public enum Kind {
        /** A marionette's control cross: the wrist flicks it, jerking the strings. */
        STRINGS,
        /** A hand bell hanging from the fist: it swings and rings. */
        BELL,
        /** A conductor's staff: it strokes the beat. */
        BATON,
        /** A crown floating upright over the hand: held out, raised. */
        CROWN
    }

    private static final float WALK_FREQUENCY = 0.6662f;
    private static final float REST_MAIN = -0.5f;
    private static final float REST_FIRST_PERSON_PITCH = 0.2f;
    /** How fast and how far a charged artefact trembles. */
    private static final float TREMBLE_RATE = 2.3f;
    private static final float TREMBLE = 0.04f;
    /** The bell's swing either way when it rings (radians of roll). */
    private static final float RING = 0.9f;

    /** The marionette strings' motion. */
    public static final ArtifactMotion STRINGS = new ArtifactMotion(Kind.STRINGS);
    /** The bubble bell's motion. */
    public static final ArtifactMotion BELL = new ArtifactMotion(Kind.BELL);
    /** The conductor's staff's motion. */
    public static final ArtifactMotion BATON = new ArtifactMotion(Kind.BATON);
    /** The crown's motion. */
    public static final ArtifactMotion CROWN = new ArtifactMotion(Kind.CROWN);

    private final Kind kind;

    private ArtifactMotion(Kind kind) {
        this.kind = kind;
        float grip = restGrip(kind);
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH,
                                keys(0, 0.2f, 6, -1.8f, 10, -2.2f, 14, -1.2f, 20, REST_MAIN))
                        .channel("item", Channel.PITCH, keys(0, grip - 0.5f, 10, grip + 0.3f, 20, grip))
                        .channel("item", Channel.ROLL, accent(kind, 20, 10, 1.0f))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.Y, keys(0, -12, 6, 6, 10, 8, 20, 0))
                        .channel("item", Channel.PITCH, keys(0, -0.4f, 10, 0.6f, 20, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 6)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -2.3f))
                        .channel("support_arm", Channel.PITCH, keys(0, 0, 6, -1.4f))
                        .channel("item", Channel.PITCH, keys(0, grip, 6, grip + 0.3f))
                        .build(),
                Clip.builder(FIRST_PERSON, 6)
                        .channel("item", Channel.Y, keys(0, 0, 6, 8))
                        .build());
        switch (kind) {
            case STRINGS -> stringsMoves(grip);
            case BATON -> batonMoves(grip);
            case BELL, CROWN -> heldMoves(kind, grip);
        }
        clips(WarriorMove.SPECIAL, switch (kind) {
            case STRINGS -> puppetMaster(grip);
            case BELL -> grandResonance(grip);
            case BATON -> orchestra(grip);
            case CROWN -> court(grip);
        }, switch (kind) {
            case STRINGS -> firstPersonSpecial(30, new float[] {10, 16, 22});
            case BELL -> firstPersonSpecial(34, new float[] {12, 18, 24});
            case BATON -> firstPersonSpecial(44, new float[] {10, 14, 18, 22, 26, 30, 34, 38});
            case CROWN -> firstPersonSpecial(40, new float[] {10, 20, 30});
        });
    }

    /**
     * The bell's and the crown's moves: thrusts at the creature, a stroke across and back, a circle overhead (its
     * blow strikes all round), a stroke down, a great thrust.
     */
    private void heldMoves(Kind kind, float grip) {
        clips(WarriorMove.COMBO_1, thrust(kind, 16, 4, 1.0f), firstPersonThrust(16, 4, 1.0f));
        clips(WarriorMove.COMBO_2,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -1.4f, 5, -1.5f, 8, -1.4f,
                                12, -1.5f, 22, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 2, 0.7f, 5, -0.6f, 8, -0.7f, 12, 0.6f, 22, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 5, 0.25f, 12, -0.25f, 22, 0))
                        .channel("item", Channel.PITCH, accentPitch(kind, grip, 22, 5, 12))
                        .channel("item", Channel.ROLL, accent(kind, 22, 5, 1.0f))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.X, keys(0, 0, 2, 7, 5, -7, 8, -8, 12, 7, 22, 0))
                        .channel("item", Channel.YAW, keys(0, 0, 2, -0.6f, 5, 0.6f, 8, 0.7f, 12, -0.6f, 22, 0))
                        .build());
        clips(WarriorMove.COMBO_3,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 4, -2.6f, 17, -2.6f, 24, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 4, 0.6f, 7, -0.6f, 11, 0.6f, 15, -0.6f, 17, 0,
                                24, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, 0, 7, -1.2f, 15, -1.2f, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, grip, 4, grip + 0.4f, 17, grip + 0.4f, 24, grip))
                        .channel("item", Channel.ROLL, accent(kind, 24, 11, 1.2f))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.Y, keys(0, 0, 4, 10, 17, 10, 24, 0))
                        .channel("item", Channel.X, keys(0, 0, 4, 6, 7, -6, 11, 6, 15, -6, 17, 0, 24, 0))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -2.8f, 5, -0.9f, 8, -0.8f,
                                18, REST_MAIN))
                        .channel("item", Channel.PITCH, accentPitch(kind, grip, 18, 5))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.Y, keys(0, 0, 2, 11, 5, -7, 18, 0))
                        .build());
        clips(WarriorMove.CHARGED, thrust(kind, 22, 7, 1.4f), firstPersonThrust(22, 7, 1.4f));
    }

    /**
     * The marionette's moves, all pulls on strings with the cross held high, never a swing: a snap upwards that
     * sends a thread out, a tug to one side and to the other, a hook, a hoist with both hands and a slam down, a
     * yank down from the air, and from the charge a long reel in towards the chest, hand over hand.
     */
    private void stringsMoves(float grip) {
        clips(WarriorMove.COMBO_1,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -1.8f, 4, -2.45f, 7, -2.2f,
                                16, REST_MAIN))
                        .channel("item", Channel.PITCH, keys(0, grip, 2, grip - 0.3f, 4, grip + 0.7f, 7, grip + 0.4f,
                                16, grip))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.Y, keys(0, 0, 2, 2, 4, 9, 7, 6, 16, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 2, 0.0f, 4, 0.7f, 7, 0.5f,
                                16, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_2,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -1.9f, 5, -1.2f, 9, -1.9f, 12, -1.2f,
                                22, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 2, 0.3f, 5, -0.15f, 9, -0.3f, 12, 0.15f, 22, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 5, -0.2f, 12, 0.2f, 22, 0))
                        .channel("item", Channel.ROLL, keys(0, 0, 2, -0.2f, 5, 0.6f, 9, 0.2f, 12, -0.6f, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, grip, 5, grip + 0.4f, 9, grip, 12, grip + 0.4f,
                                22, grip))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.ROLL, keys(0, 0, 2, -0.15f, 5, 0.5f, 9, 0.1f, 12, -0.5f, 22, 0))
                        .channel("item", Channel.Z, keys(0, 0, 2, -2, 5, 4, 9, -2, 12, 4, 22, 0))
                        .channel("item", Channel.Y, keys(0, 0, 5, 4, 9, 2, 12, 4, 22, 0))
                        .build());
        clips(WarriorMove.COMBO_3,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 4, -1.6f, 7, -1.75f, 11, -2.85f,
                                13, -2.6f, 15, -0.9f, 18, -1.1f, 24, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, 0, 7, -0.6f, 11, -2.5f, 13, -2.3f, 15, -0.8f,
                                24, 0))
                        .channel("item", Channel.PITCH, keys(0, grip, 7, grip - 0.4f, 11, grip + 0.6f, 15,
                                grip - 0.6f, 24, grip))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.Y, keys(0, 0, 4, 1, 7, -2, 11, 12, 13, 11, 15, -8, 18, -6, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 7, -0.2f, 11, 0.8f,
                                15, -0.5f, 24, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -2.8f, 5, -0.6f, 8, -0.8f,
                                18, REST_MAIN))
                        .channel("item", Channel.PITCH, keys(0, grip, 2, grip + 0.6f, 5, grip - 0.7f, 18, grip))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.Y, keys(0, 0, 2, 10, 5, -9, 8, -7, 18, 0))
                        .build());
        clips(WarriorMove.CHARGED,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, -2.3f, 2, -2.5f, 5, -1.5f, 7, -0.9f, 10, -1.0f,
                                22, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, -1.4f, 3, -1.9f, 5, -0.8f, 7, -1.6f,
                                10, -0.6f, 22, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 5, 0.2f, 10, -0.15f, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, grip + 0.3f, 7, grip + 0.8f, 22, grip))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.Z, keys(0, -2, 2, -4, 7, 7, 10, 6, 22, 0))
                        .channel("item", Channel.Y, keys(0, 8, 2, 10, 7, 3, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 7, 0.8f,
                                22, REST_FIRST_PERSON_PITCH))
                        .build());
    }

    /**
     * The conductor's moves, all beats of a conductor's pattern with the baton's tip flicking on each beat: a
     * downbeat, two beats (down to the left, out to the right), a three-beat crescendo (down, out, and up with the
     * free hand rising), a great downbeat from the air, and from the charge the cut-off, a circle closed with a
     * snap.
     */
    private void batonMoves(float grip) {
        clips(WarriorMove.COMBO_1,
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -2.4f, 4, -1.3f, 6, -1.55f,
                                16, REST_MAIN))
                        .channel("item", Channel.PITCH, keys(0, grip, 2, grip + 0.6f, 4, grip - 0.5f, 6, grip - 0.2f,
                                16, grip))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.Y, keys(0, 0, 2, 9, 4, -6, 6, -3, 16, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 2, 0.8f, 4, -0.5f, 6, -0.2f,
                                16, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_2,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -2.2f, 5, -1.4f, 7, -1.7f, 9, -1.85f,
                                12, -1.5f, 15, -1.6f, 22, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 2, 0.3f, 5, -0.45f, 7, -0.35f, 9, -0.5f,
                                12, 0.6f, 15, 0.45f, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, grip, 2, grip + 0.5f, 5, grip - 0.4f, 9, grip + 0.3f,
                                12, grip - 0.3f, 22, grip))
                        .channel("item", Channel.YAW, keys(0, 0, 5, -0.3f, 12, 0.4f, 22, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.X, keys(0, 0, 2, 2, 5, -7, 7, -5, 9, -6, 12, 8, 15, 6, 22, 0))
                        .channel("item", Channel.Y, keys(0, 0, 2, 6, 5, -3, 9, 2, 12, -2, 22, 0))
                        .channel("item", Channel.YAW, keys(0, 0, 5, 0.4f, 12, -0.5f, 22, 0))
                        .build());
        clips(WarriorMove.COMBO_3,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 4, -2.0f, 7, -1.3f, 9, -1.6f,
                                11, -1.6f, 13, -2.0f, 15, -2.7f, 18, -2.5f, 24, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 7, -0.1f, 11, 0.6f, 15, 0.0f, 24, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, 0, 7, -0.5f, 11, -1.2f, 15, -2.4f, 18, -2.3f,
                                24, 0))
                        .channel("item", Channel.PITCH, keys(0, grip, 7, grip - 0.4f, 11, grip - 0.2f, 15,
                                grip + 0.7f, 24, grip))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.Y, keys(0, 0, 3, 3, 7, -5, 11, 0, 15, 11, 18, 9, 24, 0))
                        .channel("item", Channel.X, keys(0, 0, 7, 0, 11, 8, 15, 0, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 7, -0.4f, 15, 0.8f,
                                24, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -2.8f, 5, -0.9f, 7, -1.1f,
                                18, REST_MAIN))
                        .channel("item", Channel.PITCH, keys(0, grip, 2, grip + 0.7f, 5, grip - 0.6f, 18, grip))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.Y, keys(0, 0, 2, 11, 5, -8, 7, -6, 18, 0))
                        .build());
        clips(WarriorMove.CHARGED,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, -2.3f, 2, -2.6f, 4.5f, -2.0f, 7, -1.3f,
                                10, -1.5f, 22, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 2, -0.3f, 4.5f, 0.6f, 7, -0.4f, 10, -0.3f,
                                22, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -1.4f, 2, -2.4f, 7, -0.6f, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, grip + 0.3f, 4.5f, grip + 0.6f, 7, grip - 0.6f,
                                22, grip))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.X, keys(0, 0, 2, -6, 4.5f, 6, 7, -4, 22, 0))
                        .channel("item", Channel.Y, keys(0, 8, 2, 10, 4.5f, 7, 7, -6, 22, 0))
                        .build());
    }

    /** How the artefact sits in the fist at rest (its pitch): see {@link Kind}. */
    private static float restGrip(Kind kind) {
        return switch (kind) {
            case STRINGS -> 0.5f;
            case BELL -> -1.4f;
            case BATON -> 0.25f;
            // Pointing straight up, the crown stands upright over the hand.
            case CROWN -> 1.57f;
        };
    }

    /**
     * A thrust at the creature, the blow landing at {@code strike}: the arm drives out, the artefact accented its
     * own way; {@code strength} scales how far it is drawn back first.
     */
    private static Clip thrust(Kind kind, float length, float strike, float strength) {
        float grip = restGrip(kind);
        float drawn = strike * 0.5f;
        float follow = strike + (length - strike) * 0.4f;
        return Clip.builder(THIRD_PERSON, length)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, drawn, -1.0f + 0.2f * strength, strike,
                        -1.6f - 0.2f * strength, follow, -1.4f, length, REST_MAIN))
                .channel("body", Channel.YAW, keys(0, 0, drawn, 0.15f * strength, strike, -0.15f * strength, length,
                        0))
                .channel("item", Channel.PITCH, accentPitch(kind, grip, length, strike))
                .channel("item", Channel.ROLL, accent(kind, length, strike, strength))
                .build();
    }

    private static Clip firstPersonThrust(float length, float strike, float strength) {
        float drawn = strike * 0.5f;
        return Clip.builder(FIRST_PERSON, length)
                .channel("item", Channel.Z, keys(0, 0, drawn, 3 * strength, strike, -6 * strength, length, 0))
                .channel("item", Channel.Y, keys(0, 0, drawn, 2, strike, 1, length, 0))
                .build();
    }

    /**
     * The artefact's own pitch accent on its blows at {@code strikes}: the strings and the baton are cocked up and
     * flicked down on each, the bell and the crown stay as they are held.
     */
    private static UnaryOperator<Track.Builder> accentPitch(Kind kind, float grip, float length, float... strikes) {
        if (kind == Kind.BELL || kind == Kind.CROWN) {
            return keys(0, grip, length, grip);
        }
        float lift = kind == Kind.STRINGS ? 0.7f : 0.9f;
        float[] pairs = new float[2 * (2 + 2 * strikes.length)];
        int index = 0;
        pairs[index++] = 0;
        pairs[index++] = grip;
        for (float strike : strikes) {
            pairs[index++] = Math.max(0.5f, strike - 2.0f);
            pairs[index++] = grip + lift;
            pairs[index++] = strike;
            pairs[index++] = grip - lift * 0.6f;
        }
        pairs[index++] = length;
        pairs[index] = grip;
        return keys(pairs);
    }

    /** The bell's ringing swing round a blow at {@code strike} (its roll); nothing for the others. */
    private static UnaryOperator<Track.Builder> accent(Kind kind, float length, float strike, float strength) {
        if (kind != Kind.BELL) {
            return keys(0, 0, length, 0);
        }
        float swing = RING * strength;
        return keys(0, 0, Math.max(0.5f, strike - 3.0f), -swing, strike, swing,
                Math.min(length - 0.5f, strike + 3.0f), -swing * 0.4f, length, 0);
    }

    /** Puppet Master: both hands up working the strings, a jerk, a pull down, then both yanked down hard. */
    private static Clip puppetMaster(float grip) {
        return Clip.builder(THIRD_PERSON, 30)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -2.5f, 9, -2.7f, 10, -2.2f, 14, -2.4f,
                        16, -1.0f, 19, -2.2f, 22, -0.4f, 25, -0.5f, 30, REST_MAIN))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 6, -2.4f, 9, -2.6f, 10, -2.1f, 14, -2.3f,
                        16, -1.0f, 19, -2.2f, 22, -0.4f, 25, -0.5f, 30, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 6, -0.3f, 22, -0.2f, 30, 0))
                .channel("item", Channel.PITCH, keys(0, grip, 9, grip + 0.6f, 10, grip - 0.3f, 14, grip + 0.5f,
                        16, grip - 0.5f, 19, grip + 0.6f, 22, grip - 0.8f, 30, grip))
                .build();
    }

    /** Grand Resonance: the bell raised high and rung hard, held up shaking, rung again. */
    private static Clip grandResonance(float grip) {
        return Clip.builder(THIRD_PERSON, 34)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 8, -2.9f, 12, -2.8f, 18, -2.9f, 24, -2.7f,
                        28, -2.0f, 34, REST_MAIN))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 12, -1.0f, 24, -1.0f, 34, 0))
                .channel("item", Channel.PITCH, keys(0, grip, 8, grip - 0.2f, 28, grip - 0.2f, 34, grip))
                .channel("item", Channel.ROLL, keys(0, 0, 9, -1.2f, 12, 1.2f, 14, -0.8f, 16, 0.6f, 18, -0.5f,
                        21, -1.2f, 24, 1.2f, 26, -0.7f, 29, 0.3f, 34, 0))
                .build();
    }

    /** Abyssal Orchestra: the baton beating eight strokes, alternately left and right, the last a great one down. */
    private static Clip orchestra(float grip) {
        float[] strikes = {10, 14, 18, 22, 26, 30, 34, 38};
        float[] pitch = new float[2 * (2 + 2 * strikes.length)];
        float[] yaw = new float[2 * (2 + strikes.length)];
        int p = 0;
        int y = 0;
        pitch[p++] = 0;
        pitch[p++] = REST_MAIN;
        yaw[y++] = 0;
        yaw[y++] = 0;
        for (int beat = 0; beat < strikes.length; beat++) {
            boolean last = beat == strikes.length - 1;
            pitch[p++] = strikes[beat] - 2.0f;
            pitch[p++] = last ? -2.95f : -2.3f;
            pitch[p++] = strikes[beat];
            pitch[p++] = last ? -0.8f : -1.3f;
            yaw[y++] = strikes[beat];
            yaw[y++] = last ? 0.0f : (beat % 2 == 0 ? 0.4f : -0.4f);
        }
        pitch[p++] = 44;
        pitch[p] = REST_MAIN;
        yaw[y++] = 44;
        yaw[y] = 0;
        return Clip.builder(THIRD_PERSON, 44)
                .channel("main_arm", Channel.PITCH, keys(pitch))
                .channel("main_arm", Channel.YAW, keys(yaw))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 8, -1.6f, 36, -1.6f, 38, -0.8f, 44, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 8, -0.5f, 36, -0.5f, 44, 0))
                .channel("item", Channel.PITCH, accentPitch(Kind.BATON, grip, 44, strikes))
                .build();
    }

    /** Eternal Court: the crown raised high, swept out to the court as it appears, raised again to command it. */
    private static Clip court(float grip) {
        return Clip.builder(THIRD_PERSON, 40)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 8, -2.95f, 12, -2.9f, 18, -2.6f, 20, -1.5f,
                        24, -1.4f, 28, -2.7f, 30, -2.95f, 34, -2.6f, 40, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, 18, 0.0f, 20, 0.6f, 24, 0.5f, 28, 0.0f, 40, 0))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 8, -1.8f, 20, -1.6f, 24, -1.6f, 30, -2.4f, 40, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 20, -0.7f, 24, -0.6f, 30, -0.2f, 40, 0))
                .channel("item", Channel.PITCH, keys(0, grip, 40, grip))
                .build();
    }

    /** First person for any ability: raised before it, a thrust on each of its blows, lowered after. */
    private static Clip firstPersonSpecial(float length, float[] strikes) {
        float[] y = new float[2 * (2 + 2 * strikes.length)];
        float[] z = new float[2 * (2 + strikes.length)];
        int a = 0;
        int b = 0;
        y[a++] = 0;
        y[a++] = 0;
        z[b++] = 0;
        z[b++] = 0;
        for (float strike : strikes) {
            y[a++] = strike - 1.5f;
            y[a++] = 9;
            y[a++] = strike;
            y[a++] = 4;
            z[b++] = strike;
            z[b++] = -5;
        }
        y[a++] = length;
        y[a] = 0;
        z[b++] = length;
        z[b] = 0;
        return Clip.builder(FIRST_PERSON, length)
                .channel("item", Channel.Y, keys(y))
                .channel("item", Channel.Z, keys(z))
                .build();
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.3f);
        out.set(MAIN, Channel.PITCH, (input.sprinting() ? 0.4f : REST_MAIN) + sway);
        out.set(SUPPORT, Channel.PITCH, -sway);
        out.set(GRIP, Channel.PITCH, restGrip(kind));
        // The bell sways as it hangs; everything trembles with a held charge.
        float swing = kind == Kind.BELL ? stride(input, WALK_FREQUENCY, 0.25f) : 0.0f;
        out.set(GRIP, Channel.ROLL, swing + (float) Math.sin(input.time() * 0.08f) * 0.05f);
        if (input.move() == WarriorMove.CHARGE) {
            float tremble = (float) Math.sin(input.time() * TREMBLE_RATE) * TREMBLE * (1.0f + input.charge());
            out.set(MAIN, Channel.YAW, tremble);
        }
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.08f) * 0.4f;
        float step = stride(input, WALK_FREQUENCY, 1.2f);
        out.set(ITEM, Channel.PITCH, REST_FIRST_PERSON_PITCH + step * 0.05f);
        out.set(ITEM, Channel.Y, (input.sprinting() ? -3.0f : 0.0f) + bob + Math.abs(step) * 0.6f);
        if (input.move() == WarriorMove.CHARGE) {
            out.set(ITEM, Channel.X, (float) Math.sin(input.time() * TREMBLE_RATE) * 0.6f * (1.0f + input.charge()));
        }
    }

    @Override
    protected float bladeOrientation() {
        return 0.0f;
    }
}
