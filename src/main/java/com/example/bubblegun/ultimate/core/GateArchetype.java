package com.example.bubblegun.ultimate.core;

import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.ProjectileVisual;

/**
 * The six weapons of Gate of a Thousand Bubbles' arsenal: how each looks, flies and bursts (as ranger projectile
 * traits), and how often each pattern looses it. Damage comes from the config ({@code UltimateConfig.Gate}); what
 * is here is the shape of each weapon, so they differ in more than numbers:
 *
 * <ul>
 *   <li>{@link #LANCE}: long, dense and very fast; passes through {@link #LANCE_PIERCE} foes.</li>
 *   <li>{@link #PRISM}: a large rainbow sphere at middling speed; a heavy burst (in the Judgment it also breaks
 *       into smaller bubbles).</li>
 *   <li>{@link #ABYSS}: a slow dark sphere; the cast drags foes towards it in flight and opens a whirlpool where it
 *       bursts.</li>
 *   <li>{@link #FOAM}: a dense ball of foam on a slight arc; bursts into many small bubbles and leaves puddles.</li>
 *   <li>{@link #HOMING}: steers after a foe, never instantly: it turns {@link #HOMING_TURN} degrees a tick at
 *       most and only sees foes ahead of it.</li>
 *   <li>{@link #CLUSTER}: splits in flight into {@link #CLUSTER_CHILDREN}, each on its own path.</li>
 * </ul>
 */
public enum GateArchetype {

    LANCE(ProjectileVisual.BUBBLE_LANCE, Element.NONE, 2.2, 0.0f, 1.0f),
    PRISM(ProjectileVisual.PRISMATIC_ORB, Element.RAINBOW, 1.0, 0.0f, 1.6f),
    ABYSS(ProjectileVisual.ABYSSAL_SPHERE, Element.ABYSSAL, 0.85, 0.0f, 1.4f),
    FOAM(ProjectileVisual.FOAM_BOMB, Element.NONE, 1.05, 0.02f, 1.3f),
    HOMING(ProjectileVisual.HOMING_BUBBLE, Element.RAINBOW, 1.15, 0.0f, 0.9f),
    CLUSTER(ProjectileVisual.CLUSTER_BUBBLE, Element.RAINBOW, 1.3, 0.0f, 1.1f);

    /** Foes a lance passes through before it stops, and the damage it loses at each (share). */
    public static final int LANCE_PIERCE = 3;
    public static final float LANCE_PIERCE_FALLOFF = 0.15f;
    /** The orb's burst: radius, blocks, and centre damage as a share of its own. */
    public static final float PRISM_BLAST_RADIUS = 3.2f;
    public static final float PRISM_BLAST_SHARE = 1.0f;
    /** In the Judgment, an orb breaks into this many small bubbles, each for this share. */
    public static final int PRISM_JUDGMENT_CHILDREN = 3;
    public static final float PRISM_CHILD_SHARE = 0.35f;
    /** The foam bomb: small bubbles it bursts into, their share, its burst radius and share, its puddle radius. */
    public static final int FOAM_CHILDREN = 6;
    public static final float FOAM_CHILD_SHARE = 0.3f;
    public static final float FOAM_BLAST_RADIUS = 1.8f;
    public static final float FOAM_BLAST_SHARE = 0.7f;
    public static final float FOAM_SOAK_RADIUS = 1.6f;
    /** The homing bubble: turn, degrees per tick, the farthest it looks, blocks, and its cone's half-angle. */
    public static final float HOMING_TURN = 4.5f;
    public static final float HOMING_MAX_RANGE = 24.0f;
    public static final float HOMING_CONE = 75.0f;
    /** The cluster: projectiles it splits into, their share, the fan they spread into and when, ticks. */
    public static final int CLUSTER_CHILDREN = 4;
    public static final float CLUSTER_CHILD_SHARE = 0.45f;
    public static final float CLUSTER_FAN_DEGREES = 50.0f;
    public static final int CLUSTER_SPLIT_TICKS = 10;
    public static final float CLUSTER_BLAST_RADIUS = 1.2f;
    public static final float CLUSTER_BLAST_SHARE = 0.6f;
    /** The shortest and longest any shot flies before it fades, ticks. */
    public static final int MIN_LIFETIME = 20;
    public static final int MAX_LIFETIME = 120;
    /** A shot may fly this many times the seek range before it fades. */
    private static final double FLIGHT_REACH = 1.5;
    private static final int LIFETIME_SLACK = 10;

    /**
     * How often each part looses each weapon (rows: SINGLE, BARRAGE, SPIRAL, RAIN, CHARGE, JUDGMENT). The charge
     * gathers the Judgment's shots, so both rows hold only weapons that can be held ({@link #holdable()}).
     */
    private static final int[][] WEIGHTS = {
            // LANCE PRISM ABYSS FOAM HOMING CLUSTER
            {4, 1, 1, 0, 3, 0},
            {2, 2, 1, 2, 1, 2},
            {2, 1, 0, 0, 3, 1},
            {0, 2, 1, 3, 0, 2},
            {2, 4, 1, 3, 0, 0},
            {2, 4, 1, 3, 0, 0},
    };

    private final ProjectileVisual visual;
    private final Element element;
    private final double speed;
    private final float gravity;
    private final float scale;

    GateArchetype(ProjectileVisual visual, Element element, double speed, float gravity, float scale) {
        this.visual = visual;
        this.element = element;
        this.speed = speed;
        this.gravity = gravity;
        this.scale = scale;
    }

    /** What it looks like. */
    public ProjectileVisual visual() {
        return visual;
    }

    /** Its element (its colour, and what its hits do). */
    public Element element() {
        return element;
    }

    /** Its speed, blocks per tick. */
    public double speed() {
        return speed;
    }

    /** Its gravity, blocks per tick squared; the Judgment's shots fly without any, so they can be held. */
    public float gravity(boolean judgment) {
        return judgment ? 0.0f : gravity;
    }

    /** Its size. */
    public float scale() {
        return scale;
    }

    /**
     * Whether it can be held in a formation before the Judgment's release: only shots that neither steer nor split
     * by themselves stay where they are put.
     */
    public boolean holdable() {
        return this != HOMING && this != CLUSTER;
    }

    /** How many projectiles it may split into over its flight (what it adds to the cast's load). */
    public int children(boolean judgment) {
        return switch (this) {
            case PRISM -> judgment ? PRISM_JUDGMENT_CHILDREN : 0;
            case FOAM -> FOAM_CHILDREN;
            case CLUSTER -> CLUSTER_CHILDREN;
            case LANCE, ABYSS, HOMING -> 0;
        };
    }

    /** How long it may fly, ticks: far enough to cross the seek range half again, within the limits. */
    public int lifetime(double seekRange) {
        double reach = Double.isFinite(seekRange) ? Math.max(0.0, seekRange) * FLIGHT_REACH : 0.0;
        int ticks = (int) Math.ceil(reach / speed) + LIFETIME_SLACK;
        return Math.max(MIN_LIFETIME, Math.min(MAX_LIFETIME, ticks));
    }

    /**
     * Its projectile traits.
     *
     * @param judgment  whether it is one of the final volley's shots
     * @param puddles   whether it may leave soap puddles (the world rule)
     * @param seekRange how far the cast's shots seek foes, blocks
     */
    public ProjectileTraits traits(boolean judgment, boolean puddles, double seekRange) {
        ProjectileTraits.Builder builder = ProjectileTraits.builder().element(element);
        switch (this) {
            case LANCE -> builder.pierce(LANCE_PIERCE, LANCE_PIERCE_FALLOFF);
            case PRISM -> {
                builder.explosion(PRISM_BLAST_RADIUS, PRISM_BLAST_SHARE);
                if (judgment) {
                    builder.hitSplit(PRISM_JUDGMENT_CHILDREN, PRISM_CHILD_SHARE, 1);
                }
            }
            case ABYSS -> {
                // Its pull and whirlpool are the cast's own (bosses are spared them); the sphere itself just hits.
            }
            case FOAM -> {
                builder.hitSplit(FOAM_CHILDREN, FOAM_CHILD_SHARE, 1).explosion(FOAM_BLAST_RADIUS, FOAM_BLAST_SHARE);
                if (puddles) {
                    builder.soak(FOAM_SOAK_RADIUS);
                }
            }
            case HOMING -> {
                float range = (float) Math.max(1.0, Math.min(HOMING_MAX_RANGE, seekRange));
                builder.homing(HOMING_TURN, range, HOMING_CONE);
            }
            case CLUSTER -> builder.flightSplit(CLUSTER_CHILDREN, CLUSTER_CHILD_SHARE, CLUSTER_FAN_DEGREES,
                    CLUSTER_SPLIT_TICKS).explosion(CLUSTER_BLAST_RADIUS, CLUSTER_BLAST_SHARE);
        }
        return builder.build();
    }

    /**
     * Picks the weapon a part looses, by its weights.
     *
     * @param part the part of the cast
     * @param roll a number from 0 (inclusive) to 1 (exclusive)
     */
    public static GateArchetype pick(ThousandGatePlan.Part part, double roll) {
        int[] weights = WEIGHTS[part.ordinal()];
        int total = 0;
        for (int weight : weights) {
            total += weight;
        }
        double clamped = Double.isFinite(roll) ? Math.max(0.0, Math.min(0.999999, roll)) : 0.0;
        double left = clamped * total;
        GateArchetype[] values = values();
        for (int index = 0; index < weights.length; index++) {
            left -= weights[index];
            if (left < 0.0) {
                return values[index];
            }
        }
        return LANCE;
    }

    /** How often a part looses this weapon, against the part's other weapons (0: never). */
    public int weight(ThousandGatePlan.Part part) {
        return WEIGHTS[part.ordinal()][ordinal()];
    }
}
