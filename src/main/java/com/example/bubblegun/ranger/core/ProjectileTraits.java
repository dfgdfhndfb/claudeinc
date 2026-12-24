package com.example.bubblegun.ranger.core;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything a ranger projectile does besides flying straight and hitting: piercing, ricochets, homing, splitting,
 * explosions (never breaking blocks), sticking, chains, elements, fields and critters. A projectile's traits are
 * composed from its weapon, its ammunition, the fire mode and the charge with {@link #merge(ProjectileTraits)}; the
 * server's projectile entity then acts on them.
 *
 * <p>Shares ({@code ...Share}) are fractions of the damage of the projectile that has the trait.
 *
 * <p>Instances are immutable; build them with {@link #builder()} or change a copy with {@link #toBuilder()}.
 */
public final class ProjectileTraits {

    /** Traits of a plain projectile: no effects at all. */
    public static final ProjectileTraits NONE = builder().build();

    /** Turn rate a homing projectile gets by default, degrees per tick. */
    public static final float DEFAULT_HOMING_TURN = 8.0f;

    /** The largest damage share any trait may have (a bigger number is a typo, not a design). */
    private static final float MAX_SHARE = 5.0f;

    /**
     * A split into smaller projectiles.
     *
     * @param count       how many projectiles it splits into
     * @param share       damage of each, as a share of the parent's
     * @param fanDegrees  for a split in flight: the width of the fan they spread into; on a hit they scatter
     * @param generations how many times in a row children may split again (1: only the first projectile splits)
     */
    public record Split(int count, float share, float fanDegrees, int generations) {

        public Split {
            requireNonNegative(count, "split count");
            requireShare(share, "split share");
            requireFinite(fanDegrees, "split fan");
            if (generations < 1) {
                throw new IllegalArgumentException("split generations must be at least 1, was " + generations);
            }
        }
    }

    /**
     * A field left where the projectile lands.
     *
     * @param kind   which field
     * @param radius its radius, blocks
     * @param ticks  how long it lasts
     * @param share  damage of each of its pulses (for fields that hurt), as a share of the projectile's damage
     */
    public record FieldSpawn(FieldKind kind, float radius, int ticks, float share) {

        public FieldSpawn {
            if (kind == null) {
                throw new IllegalArgumentException("field kind is missing");
            }
            requirePositive(radius, "field radius");
            if (ticks <= 0) {
                throw new IllegalArgumentException("field must last at least a tick, was " + ticks);
            }
            requireShare(share, "field share");
        }

        /** A field with the kind's usual radius and length. */
        public static FieldSpawn of(FieldKind kind, float share) {
            return new FieldSpawn(kind, kind.radius(), kind.durationTicks(), share);
        }
    }

    /**
     * Critters made by the projectile.
     *
     * @param kind       which critter
     * @param count      how many
     * @param delayTicks 0: made where the projectile hits; above 0: the projectile turns into them after flying
     *                   this long (or when it hits first)
     */
    public record CritterSpawn(CritterKind kind, int count, int delayTicks) {

        public CritterSpawn {
            if (kind == null) {
                throw new IllegalArgumentException("critter kind is missing");
            }
            if (count <= 0) {
                throw new IllegalArgumentException("critter count must be positive, was " + count);
            }
            requireNonNegative(delayTicks, "critter delay");
        }
    }

    private final float damage;
    private final float critBonus;
    private final float knockback;
    private final Element element;
    private final int elementLevel;
    private final float gravityScale;
    private final float scale;
    private final float homingTurn;
    private final float homingRange;
    private final float homingCone;
    private final boolean converge;
    private final boolean portalDive;
    private final boolean harpoon;
    private final int pierce;
    private final float pierceFalloff;
    private final boolean phantom;
    private final int bounces;
    private final boolean sticky;
    private final int fuseTicks;
    private final float explosionRadius;
    private final float explosionShare;
    private final int chain;
    private final float chainRange;
    private final float chainShare;
    private final int markLevel;
    private final int markTicks;
    private final int starfall;
    private final float starfallShare;
    private final float soak;
    private final float crater;
    private final boolean cataclysm;
    @Nullable
    private final Split hitSplit;
    @Nullable
    private final Split flightSplit;
    private final int flightSplitDelay;
    private final int innerShots;
    private final float innerShare;
    private final int miniBubbles;
    private final float miniShare;
    private final int barrage;
    private final float barrageShare;
    private final int shotCap;
    private final List<FieldSpawn> fields;
    private final List<CritterSpawn> critters;

    private ProjectileTraits(Builder b) {
        this.damage = b.damage;
        this.critBonus = b.critBonus;
        this.knockback = b.knockback;
        this.element = b.element;
        this.elementLevel = b.elementLevel;
        this.gravityScale = b.gravityScale;
        this.scale = b.scale;
        this.homingTurn = b.homingTurn;
        this.homingRange = b.homingRange;
        this.homingCone = b.homingCone;
        this.converge = b.converge;
        this.portalDive = b.portalDive;
        this.harpoon = b.harpoon;
        this.pierce = b.pierce;
        this.pierceFalloff = b.pierceFalloff;
        this.phantom = b.phantom;
        this.bounces = b.bounces;
        this.sticky = b.sticky;
        this.fuseTicks = b.fuseTicks;
        this.explosionRadius = b.explosionRadius;
        this.explosionShare = b.explosionShare;
        this.chain = b.chain;
        this.chainRange = b.chainRange;
        this.chainShare = b.chainShare;
        this.markLevel = b.markLevel;
        this.markTicks = b.markTicks;
        this.starfall = b.starfall;
        this.starfallShare = b.starfallShare;
        this.soak = b.soak;
        this.crater = b.crater;
        this.cataclysm = b.cataclysm;
        this.hitSplit = b.hitSplit;
        this.flightSplit = b.flightSplit;
        this.flightSplitDelay = b.flightSplitDelay;
        this.innerShots = b.innerShots;
        this.innerShare = b.innerShare;
        this.miniBubbles = b.miniBubbles;
        this.miniShare = b.miniShare;
        this.barrage = b.barrage;
        this.barrageShare = b.barrageShare;
        this.shotCap = b.shotCap;
        this.fields = List.copyOf(b.fields);
        this.critters = List.copyOf(b.critters);
    }

    /** A builder of plain traits. */
    public static Builder builder() {
        return new Builder();
    }

    /** A builder starting from these traits. */
    public Builder toBuilder() {
        return new Builder(this);
    }

    /**
     * These traits with {@code other}'s on top: damage, gravity and scale multiply; pierce, crit chance and
     * knockback add up; for everything else the stronger of the two wins; fields and critters of both are kept
     * (one of each kind, the bigger); the other's element replaces this one unless it is {@link Element#NONE}.
     */
    public ProjectileTraits merge(ProjectileTraits other) {
        if (other == NONE) {
            return this;
        }
        if (this == NONE) {
            return other;
        }
        Builder b = toBuilder();
        b.damage = damage * other.damage;
        b.critBonus = critBonus + other.critBonus;
        b.knockback = knockback + other.knockback;
        b.element = other.element != Element.NONE ? other.element : element;
        b.elementLevel = Math.max(elementLevel, other.elementLevel);
        b.gravityScale = gravityScale * other.gravityScale;
        b.scale = scale * other.scale;
        b.homingTurn = Math.max(homingTurn, other.homingTurn);
        b.homingRange = Math.max(homingRange, other.homingRange);
        b.homingCone = Math.max(homingCone, other.homingCone);
        b.converge = converge || other.converge;
        b.portalDive = portalDive || other.portalDive;
        b.harpoon = harpoon || other.harpoon;
        b.pierce = saturatedAdd(pierce, other.pierce);
        b.pierceFalloff = Math.max(pierceFalloff, other.pierceFalloff);
        b.phantom = phantom || other.phantom;
        b.bounces = Math.max(bounces, other.bounces);
        b.sticky = sticky || other.sticky;
        b.fuseTicks = Math.max(fuseTicks, other.fuseTicks);
        b.explosionRadius = Math.max(explosionRadius, other.explosionRadius);
        b.explosionShare = Math.max(explosionShare, other.explosionShare);
        b.chain = Math.max(chain, other.chain);
        b.chainRange = Math.max(chainRange, other.chainRange);
        b.chainShare = Math.max(chainShare, other.chainShare);
        b.markLevel = Math.max(markLevel, other.markLevel);
        b.markTicks = Math.max(markTicks, other.markTicks);
        b.starfall = Math.max(starfall, other.starfall);
        b.starfallShare = Math.max(starfallShare, other.starfallShare);
        b.soak = Math.max(soak, other.soak);
        b.crater = Math.max(crater, other.crater);
        b.cataclysm = cataclysm || other.cataclysm;
        b.hitSplit = bigger(hitSplit, other.hitSplit);
        b.flightSplit = bigger(flightSplit, other.flightSplit);
        b.flightSplitDelay = other.flightSplit != null && b.flightSplit == other.flightSplit
                ? other.flightSplitDelay : flightSplitDelay;
        b.innerShots = Math.max(innerShots, other.innerShots);
        b.innerShare = Math.max(innerShare, other.innerShare);
        b.miniBubbles = Math.max(miniBubbles, other.miniBubbles);
        b.miniShare = Math.max(miniShare, other.miniShare);
        b.barrage = Math.max(barrage, other.barrage);
        b.barrageShare = Math.max(barrageShare, other.barrageShare);
        b.shotCap = shotCap == 0 ? other.shotCap : other.shotCap == 0 ? shotCap : Math.min(shotCap, other.shotCap);
        b.fields.clear();
        b.fields.addAll(mergeFields(fields, other.fields));
        b.critters.clear();
        b.critters.addAll(mergeCritters(critters, other.critters));
        return b.build();
    }

    /**
     * The traits a projectile's split-off children carry: its element, piercing, ricochets, chains, marks,
     * explosions and further hit splits, but nothing that would multiply without end (fields, critters, starfall,
     * splits in flight, inner shots, mini bubbles, barrages) nor the weapon's one-off tricks (portal dive, harpoon,
     * converging arcs).
     */
    public ProjectileTraits forChildren() {
        Builder b = toBuilder();
        b.fields.clear();
        b.critters.clear();
        b.starfall = 0;
        // A child's burst floods a smaller patch than its parent's.
        b.soak = soak * 0.4f;
        // Only the shot's own projectile digs a crater: a dozen splits would turn the ground into a quarry.
        b.crater = 0.0f;
        // Only the spear itself sets off the cataclysm, never the bubbles it bursts into.
        b.cataclysm = false;
        b.flightSplit = null;
        b.flightSplitDelay = 0;
        b.innerShots = 0;
        b.miniBubbles = 0;
        b.barrage = 0;
        b.portalDive = false;
        b.harpoon = false;
        b.converge = false;
        b.scale = Math.min(scale, 1.0f);
        return b.build();
    }

    private static int saturatedAdd(int a, int b) {
        long sum = (long) a + b;
        return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }

    @Nullable
    private static Split bigger(@Nullable Split a, @Nullable Split b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return b.count() * b.share() * b.generations() > a.count() * a.share() * a.generations() ? b : a;
    }

    private static List<FieldSpawn> mergeFields(List<FieldSpawn> a, List<FieldSpawn> b) {
        List<FieldSpawn> merged = new ArrayList<>(a);
        for (FieldSpawn field : b) {
            int existing = indexOfField(merged, field.kind());
            if (existing < 0) {
                merged.add(field);
            } else if (field.radius() * field.ticks() > merged.get(existing).radius() * merged.get(existing).ticks()) {
                merged.set(existing, field);
            }
        }
        return merged;
    }

    private static int indexOfField(List<FieldSpawn> fields, FieldKind kind) {
        for (int i = 0; i < fields.size(); i++) {
            if (fields.get(i).kind() == kind) {
                return i;
            }
        }
        return -1;
    }

    private static List<CritterSpawn> mergeCritters(List<CritterSpawn> a, List<CritterSpawn> b) {
        List<CritterSpawn> merged = new ArrayList<>(a);
        for (CritterSpawn critter : b) {
            int existing = -1;
            for (int i = 0; i < merged.size(); i++) {
                if (merged.get(i).kind() == critter.kind()) {
                    existing = i;
                    break;
                }
            }
            if (existing < 0) {
                merged.add(critter);
            } else if (critter.count() > merged.get(existing).count()) {
                merged.set(existing, critter);
            }
        }
        return merged;
    }

    /** Damage multiplier (1 = the shot's damage as it is). */
    public float damage() {
        return damage;
    }

    /** Extra chance 0..1 of a critical hit. */
    public float critBonus() {
        return critBonus;
    }

    /** Extra knockback of a hit. */
    public float knockback() {
        return knockback;
    }

    /** The element it carries. */
    public Element element() {
        return element;
    }

    /** How much stronger than usual its element's effect is: 0 normal, each level one amplifier more. */
    public int elementLevel() {
        return elementLevel;
    }

    /** Multiplier of the projectile's gravity. */
    public float gravityScale() {
        return gravityScale;
    }

    /** Multiplier of the projectile's size (its hitbox and how it is drawn). */
    public float scale() {
        return scale;
    }

    /** How fast it turns towards a target, degrees per tick; 0 if it does not home. */
    public float homingTurn() {
        return homingTurn;
    }

    /** How far it looks for a target to home on, blocks. */
    public float homingRange() {
        return homingRange;
    }

    /** Half-angle of the cone ahead it looks for targets in, degrees (180: all round). */
    public float homingCone() {
        return homingCone;
    }

    /** Whether it bends back towards the point the shooter aimed at (side arrows of a volley). */
    public boolean converge() {
        return converge;
    }

    /** Whether it dives into a portal and comes out behind the target it was aimed at. */
    public boolean portalDive() {
        return portalDive;
    }

    /** Whether it is a harpoon on a line: pulls small creatures in, or the shooter to the wall it struck. */
    public boolean harpoon() {
        return harpoon;
    }

    /** How many creatures it passes through before it stops. */
    public int pierce() {
        return pierce;
    }

    /** Damage it loses for each creature passed through, as a share of its damage. */
    public float pierceFalloff() {
        return pierceFalloff;
    }

    /** Whether it passes through walls one block thick. */
    public boolean phantom() {
        return phantom;
    }

    /** How many times it ricochets off blocks. */
    public int bounces() {
        return bounces;
    }

    /** Whether it sticks to what it hits and goes off after {@link #fuseTicks()}. */
    public boolean sticky() {
        return sticky;
    }

    /** Ticks a stuck projectile waits before it goes off. */
    public int fuseTicks() {
        return fuseTicks;
    }

    /** Radius of its explosion, blocks; 0 if it does not explode. Explosions never break blocks. */
    public float explosionRadius() {
        return explosionRadius;
    }

    /** Damage of its explosion at the centre, as a share of its damage. */
    public float explosionShare() {
        return explosionShare;
    }

    /** How many more creatures a chain of lightning jumps to from its hit. */
    public int chain() {
        return chain;
    }

    /** How far each jump of the chain reaches, blocks. */
    public float chainRange() {
        return chainRange;
    }

    /** Damage of each jump, as a share of its damage. */
    public float chainShare() {
        return chainShare;
    }

    /** Level (amplifier) of the ranger mark it puts on what it hits; -1 for none. */
    public int markLevel() {
        return markLevel;
    }

    /** How long its mark lasts, ticks. */
    public int markTicks() {
        return markTicks;
    }

    /** How many stars fall from the sky on what it hits. */
    public int starfall() {
        return starfall;
    }

    /** Damage of each falling star, as a share of its damage. */
    public float starfallShare() {
        return starfallShare;
    }

    /**
     * How far round where it lands it floods the ground with soap, blocks (0: not at all). A projectile that soaks
     * the ground leaves the mod's soap puddles there, and the first of a shot also spills soap that runs over the
     * floor around.
     */
    public float soak() {
        return soak;
    }

    /**
     * The radius of the crater it blows where it lands on the ground, blocks (0: none). Only the shot's own projectile
     * carries it ({@link #forChildren} drops it); the crater is lined with soaked blocks and a pool of soap solution
     * gathers at its bottom.
     */
    public float crater() {
        return crater;
    }

    /**
     * Whether its landing sets off the Oceanic Cataclysm (the Divine Tidebreaker's spear): a water column and
     * secondary blasts round the impact, after its own burst. Only the shot's own projectile carries it
     * ({@link #forChildren} drops it).
     */
    public boolean cataclysm() {
        return cataclysm;
    }

    /** How it splits when it hits, or {@code null}. */
    @Nullable
    public Split hitSplit() {
        return hitSplit;
    }

    /** How it splits in flight (after {@link #flightSplitDelay()} ticks), or {@code null}. */
    @Nullable
    public Split flightSplit() {
        return flightSplit;
    }

    /** Ticks of flight before it splits in flight. */
    public int flightSplitDelay() {
        return flightSplitDelay;
    }

    /** How many projectiles it releases when its bubble pops (bubbleception). */
    public int innerShots() {
        return innerShots;
    }

    /** Damage of each released projectile, as a share of its damage. */
    public float innerShare() {
        return innerShare;
    }

    /** How many mini bubbles burst out of it on a hit and go after nearby enemies. */
    public int miniBubbles() {
        return miniBubbles;
    }

    /** Damage of each mini bubble, as a share of its damage. */
    public float miniShare() {
        return miniShare;
    }

    /** How many small bubbles each of its rounds turns into as it is fired; 0 for none. */
    public int barrage() {
        return barrage;
    }

    /** Damage of each barrage bubble, as a share of the round's damage. */
    public float barrageShare() {
        return barrageShare;
    }

    /**
     * The most projectiles a shot with these traits may come to in all, splits included, whatever the weapon does
     * (the recursive bubble's seven); 0 for no cap of its own.
     */
    public int shotCap() {
        return shotCap;
    }

    /** Fields it leaves where it lands. */
    public List<FieldSpawn> fields() {
        return fields;
    }

    /** Critters it makes. */
    public List<CritterSpawn> critters() {
        return critters;
    }

    /** Whether it makes critters in flight rather than where it hits. */
    public boolean turnsIntoCritters() {
        return critters.stream().anyMatch(critter -> critter.delayTicks() > 0);
    }

    /**
     * How many extra projectiles (split children, released shots, mini bubbles, falling stars) a projectile with
     * these traits may make over its life, at most, before {@link SplitBudget} caps it.
     */
    public int extraProjectileDemand() {
        long hitDemand = 0;
        if (hitSplit != null) {
            long generation = 1;
            for (int g = 0; g < hitSplit.generations() && hitDemand < Integer.MAX_VALUE; g++) {
                generation = Math.min(Integer.MAX_VALUE, generation * hitSplit.count());
                hitDemand += generation;
            }
        }
        // A projectile that splits in flight is replaced by its children, and each of them may split on a hit.
        long demand = flightSplit != null ? flightSplit.count() * (1 + hitDemand) : hitDemand;
        demand += starfall + (long) innerShots + miniBubbles;
        return (int) Math.min(Integer.MAX_VALUE, demand);
    }

    /**
     * The deepest generation of split children these traits can lead to: one for a split in flight plus one for
     * every generation of hit splits; 0 if they never split.
     */
    public int splitGenerations() {
        return (flightSplit != null ? 1 : 0) + (hitSplit != null ? hitSplit.generations() : 0);
    }

    private static void requireFinite(float value, String what) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(what + " must be a finite number, was " + value);
        }
    }

    private static void requireNonNegative(float value, String what) {
        requireFinite(value, what);
        if (value < 0.0f) {
            throw new IllegalArgumentException(what + " must not be negative, was " + value);
        }
    }

    private static void requirePositive(float value, String what) {
        requireFinite(value, what);
        if (value <= 0.0f) {
            throw new IllegalArgumentException(what + " must be positive, was " + value);
        }
    }

    private static void requireShare(float value, String what) {
        requireNonNegative(value, what);
        if (value > MAX_SHARE) {
            throw new IllegalArgumentException(what + " must be at most " + MAX_SHARE + ", was " + value);
        }
    }

    /** Builds {@link ProjectileTraits}; every setter checks its value. */
    public static final class Builder {

        private float damage = 1.0f;
        private float critBonus;
        private float knockback;
        private Element element = Element.NONE;
        private int elementLevel;
        private float gravityScale = 1.0f;
        private float scale = 1.0f;
        private float homingTurn;
        private float homingRange;
        private float homingCone;
        private boolean converge;
        private boolean portalDive;
        private boolean harpoon;
        private int pierce;
        private float pierceFalloff;
        private boolean phantom;
        private int bounces;
        private boolean sticky;
        private int fuseTicks;
        private float explosionRadius;
        private float explosionShare;
        private int chain;
        private float chainRange;
        private float chainShare;
        private int markLevel = -1;
        private int markTicks;
        private int starfall;
        private float starfallShare;
        private float soak;
        private float crater;
        private boolean cataclysm;
        @Nullable
        private Split hitSplit;
        @Nullable
        private Split flightSplit;
        private int flightSplitDelay;
        private int innerShots;
        private float innerShare;
        private int miniBubbles;
        private float miniShare;
        private int barrage;
        private float barrageShare;
        private int shotCap;
        private final List<FieldSpawn> fields = new ArrayList<>();
        private final List<CritterSpawn> critters = new ArrayList<>();

        private Builder() {
        }

        private Builder(ProjectileTraits t) {
            this.damage = t.damage;
            this.critBonus = t.critBonus;
            this.knockback = t.knockback;
            this.element = t.element;
            this.elementLevel = t.elementLevel;
            this.gravityScale = t.gravityScale;
            this.scale = t.scale;
            this.homingTurn = t.homingTurn;
            this.homingRange = t.homingRange;
            this.homingCone = t.homingCone;
            this.converge = t.converge;
            this.portalDive = t.portalDive;
            this.harpoon = t.harpoon;
            this.pierce = t.pierce;
            this.pierceFalloff = t.pierceFalloff;
            this.phantom = t.phantom;
            this.bounces = t.bounces;
            this.sticky = t.sticky;
            this.fuseTicks = t.fuseTicks;
            this.explosionRadius = t.explosionRadius;
            this.explosionShare = t.explosionShare;
            this.chain = t.chain;
            this.chainRange = t.chainRange;
            this.chainShare = t.chainShare;
            this.markLevel = t.markLevel;
            this.markTicks = t.markTicks;
            this.starfall = t.starfall;
            this.starfallShare = t.starfallShare;
            this.soak = t.soak;
            this.crater = t.crater;
            this.cataclysm = t.cataclysm;
            this.hitSplit = t.hitSplit;
            this.flightSplit = t.flightSplit;
            this.flightSplitDelay = t.flightSplitDelay;
            this.innerShots = t.innerShots;
            this.innerShare = t.innerShare;
            this.miniBubbles = t.miniBubbles;
            this.miniShare = t.miniShare;
            this.barrage = t.barrage;
            this.barrageShare = t.barrageShare;
            this.shotCap = t.shotCap;
            this.fields.addAll(t.fields);
            this.critters.addAll(t.critters);
        }

        /** Damage multiplier. */
        public Builder damage(float multiplier) {
            requireNonNegative(multiplier, "damage multiplier");
            this.damage = multiplier;
            return this;
        }

        /** Extra critical chance 0..1. */
        public Builder critBonus(float bonus) {
            requireNonNegative(bonus, "crit bonus");
            this.critBonus = Math.min(1.0f, bonus);
            return this;
        }

        /** Extra knockback. */
        public Builder knockback(float extra) {
            requireNonNegative(extra, "knockback");
            this.knockback = extra;
            return this;
        }

        /** The element. */
        public Builder element(Element element) {
            this.element = element == null ? Element.NONE : element;
            return this;
        }

        /** The element, with an effect {@code level} amplifiers stronger than usual. */
        public Builder element(Element element, int level) {
            requireNonNegative(level, "element level");
            this.element = element == null ? Element.NONE : element;
            this.elementLevel = level;
            return this;
        }

        /** Gravity multiplier (0: flies straight). */
        public Builder gravityScale(float multiplier) {
            requireNonNegative(multiplier, "gravity scale");
            this.gravityScale = multiplier;
            return this;
        }

        /** Size multiplier. */
        public Builder scale(float multiplier) {
            requirePositive(multiplier, "scale");
            this.scale = multiplier;
            return this;
        }

        /** Homes on targets within {@code range} blocks and {@code cone} degrees of its flight. */
        public Builder homing(float turnDegrees, float range, float cone) {
            requirePositive(turnDegrees, "homing turn");
            requirePositive(range, "homing range");
            requirePositive(cone, "homing cone");
            this.homingTurn = turnDegrees;
            this.homingRange = range;
            this.homingCone = Math.min(180.0f, cone);
            return this;
        }

        /** Bends back towards the aimed point. */
        public Builder converge() {
            this.converge = true;
            return this;
        }

        /** Dives through a portal behind its target. */
        public Builder portalDive() {
            this.portalDive = true;
            return this;
        }

        /** Is a harpoon on a line. */
        public Builder harpoon() {
            this.harpoon = true;
            return this;
        }

        /** Passes through {@code targets} creatures, losing {@code falloff} of its damage at each. */
        public Builder pierce(int targets, float falloff) {
            requireNonNegative(targets, "pierce");
            requireNonNegative(falloff, "pierce falloff");
            if (falloff >= 1.0f) {
                throw new IllegalArgumentException("pierce falloff must be below 1, was " + falloff);
            }
            this.pierce = targets;
            this.pierceFalloff = falloff;
            return this;
        }

        /** Passes through walls one block thick. */
        public Builder phantom() {
            this.phantom = true;
            return this;
        }

        /** Ricochets off blocks this many times. */
        public Builder bounces(int times) {
            requireNonNegative(times, "bounces");
            this.bounces = times;
            return this;
        }

        /** Sticks to what it hits and goes off after {@code fuse} ticks. */
        public Builder sticky(int fuse) {
            if (fuse <= 0) {
                throw new IllegalArgumentException("a sticky fuse must be positive, was " + fuse);
            }
            this.sticky = true;
            this.fuseTicks = fuse;
            return this;
        }

        /** Explodes (never breaking blocks) with this radius and centre damage share. */
        public Builder explosion(float radius, float share) {
            requirePositive(radius, "explosion radius");
            requireShare(share, "explosion share");
            this.explosionRadius = radius;
            this.explosionShare = share;
            return this;
        }

        /** Chains to {@code targets} more creatures within {@code range}, each for {@code share}. */
        public Builder chain(int targets, float range, float share) {
            if (targets <= 0) {
                throw new IllegalArgumentException("chain targets must be positive, was " + targets);
            }
            requirePositive(range, "chain range");
            requireShare(share, "chain share");
            this.chain = targets;
            this.chainRange = range;
            this.chainShare = share;
            return this;
        }

        /** Marks what it hits: ranger mark of this level for this long. */
        public Builder mark(int level, int ticks) {
            requireNonNegative(level, "mark level");
            if (ticks <= 0) {
                throw new IllegalArgumentException("a mark must last at least a tick, was " + ticks);
            }
            this.markLevel = level;
            this.markTicks = ticks;
            return this;
        }

        /** Calls {@code stars} stars down on what it hits, each for {@code share}. */
        public Builder starfall(int stars, float share) {
            if (stars <= 0) {
                throw new IllegalArgumentException("starfall needs at least one star, was " + stars);
            }
            requireShare(share, "starfall share");
            this.starfall = stars;
            this.starfallShare = share;
            return this;
        }

        /** Floods the ground round where it lands with soap, {@code radius} blocks out. */
        public Builder soak(float radius) {
            if (!(radius >= 0.0f) || !Float.isFinite(radius)) {
                throw new IllegalArgumentException("a soak radius must be finite and not negative, was " + radius);
            }
            this.soak = radius;
            return this;
        }

        /** Blows a crater {@code radius} blocks across where it lands on the ground (0: none). */
        public Builder crater(float radius) {
            if (!(radius >= 0.0f) || !Float.isFinite(radius)) {
                throw new IllegalArgumentException("a crater radius must be finite and not negative, was " + radius);
            }
            this.crater = radius;
            return this;
        }

        /** Its landing sets off the Oceanic Cataclysm ({@link ProjectileTraits#cataclysm()}). */
        public Builder cataclysm() {
            this.cataclysm = true;
            return this;
        }

        /** Splits when it hits. */
        public Builder hitSplit(int count, float share, int generations) {
            this.hitSplit = new Split(count, share, 0.0f, generations);
            return this;
        }

        /** Splits into a fan after {@code delayTicks} of flight. */
        public Builder flightSplit(int count, float share, float fanDegrees, int delayTicks) {
            if (delayTicks <= 0) {
                throw new IllegalArgumentException("a split in flight needs a positive delay, was " + delayTicks);
            }
            this.flightSplit = new Split(count, share, fanDegrees, 1);
            this.flightSplitDelay = delayTicks;
            return this;
        }

        /** Releases {@code shots} inner projectiles when it pops, each for {@code share}. */
        public Builder innerShots(int shots, float share) {
            if (shots <= 0) {
                throw new IllegalArgumentException("inner shots must be positive, was " + shots);
            }
            requireShare(share, "inner share");
            this.innerShots = shots;
            this.innerShare = share;
            return this;
        }

        /** Bursts into {@code bubbles} seeking mini bubbles on a hit, each for {@code share}. */
        public Builder miniBubbles(int bubbles, float share) {
            if (bubbles <= 0) {
                throw new IllegalArgumentException("mini bubbles must be positive, was " + bubbles);
            }
            requireShare(share, "mini bubble share");
            this.miniBubbles = bubbles;
            this.miniShare = share;
            return this;
        }

        /** Each round turns into {@code bubbles} small bubbles as it is fired, each for {@code share}. */
        public Builder barrage(int bubbles, float share) {
            if (bubbles <= 1) {
                throw new IllegalArgumentException("a barrage needs at least two bubbles, was " + bubbles);
            }
            requireShare(share, "barrage share");
            this.barrage = bubbles;
            this.barrageShare = share;
            return this;
        }

        /** Caps the projectiles a shot may come to in all, splits included. */
        public Builder shotCap(int projectiles) {
            if (projectiles <= 0) {
                throw new IllegalArgumentException("a shot cap must be positive, was " + projectiles);
            }
            this.shotCap = projectiles;
            return this;
        }

        /** Leaves a field where it lands. */
        public Builder field(FieldSpawn field) {
            this.fields.removeIf(existing -> existing.kind() == field.kind());
            this.fields.add(field);
            return this;
        }

        /** Makes critters. */
        public Builder critter(CritterSpawn critter) {
            this.critters.removeIf(existing -> existing.kind() == critter.kind());
            this.critters.add(critter);
            return this;
        }

        /** The traits. */
        public ProjectileTraits build() {
            return new ProjectileTraits(this);
        }
    }
}
