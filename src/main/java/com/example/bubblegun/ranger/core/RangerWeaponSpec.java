package com.example.bubblegun.ranger.core;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The numbers of one ranger weapon, shared by the server (which fires and deals the damage) and the client (which
 * predicts the player's own shots with the same {@link FireController}, and draws recoil, sights and the HUD).
 *
 * <p>Times are in ticks (20 a second), distances in blocks, angles in degrees, damage in half-hearts. Build specs
 * with {@link #builder(String)}: it starts from the category's usual handling, so each weapon only states what
 * makes it different.
 */
public final class RangerWeaponSpec {

    /** A charge at or above this is a full charge. */
    public static final float FULL_CHARGE = 0.999f;
    /**
     * What a whole fan of the spread mode is worth when every projectile hits, in normal shots: more than one,
     * because at range most of it misses.
     */
    public static final float FAN_TOTAL_SHARE = 1.5f;

    private final String id;
    private final WeaponCategory category;
    private final RangerRarity rarity;
    private final int stage;
    private final float damage;
    private final int fireIntervalTicks;
    private final int autoIntervalTicks;
    private final int magazine;
    private final int reloadTicks;
    private final int chargeTicks;
    private final float minCharge;
    private final float chargeFloor;
    private final int burstCount;
    private final int burstIntervalTicks;
    private final int projectiles;
    private final int spreadCount;
    private final float fanAngle;
    private final float spreadDamageShare;
    private final float speed;
    private final float gravity;
    private final float spread;
    private final float aimSpreadFactor;
    private final float bloomPerShot;
    private final float bloomMax;
    private final List<RangerFireMode> modes;
    private final AmmoPolicy ammoPolicy;
    private final int specialCooldownTicks;
    private final RecoilProfile recoil;
    private final ScopeType scope;
    private final float aimZoom;
    private final float aimMoveSpeed;
    private final int durability;
    private final float jamChance;
    private final int pierce;
    private final float knockback;
    private final int equipTicks;
    private final float range;
    private final ShotPattern pattern;
    private final float patternAngle;
    private final ProjectileVisual visual;
    private final float projectileScale;
    @Nullable
    private final ProjectileVisual fullChargeVisual;
    private final ProjectileTraits traits;
    private final ProjectileTraits fullChargeTraits;
    private final Map<RangerFireMode, ProjectileTraits> modeTraits;
    private final int chargeStages;
    private final int overholdTicks;
    private final float overholdFallback;
    private final boolean specialAtFullCharge;
    private final List<ChargeTier> chargeTiers;

    /**
     * What a draw from {@code from} on (below full) looses instead of the weapon's plain projectile.
     *
     * @param from       the least draw, 0..1
     * @param visual     what the projectile looks like
     * @param traits     what it does besides the weapon's traits
     * @param speedScale its speed, as a share of the plain projectile's
     */
    public record ChargeTier(float from, ProjectileVisual visual, ProjectileTraits traits, float speedScale) {
    }

    private RangerWeaponSpec(Builder b) {
        this.id = b.id;
        this.category = b.entry.category();
        this.rarity = b.entry.rarity();
        this.stage = b.entry.stage();
        this.damage = b.damage;
        this.fireIntervalTicks = b.fireIntervalTicks;
        this.autoIntervalTicks = b.autoIntervalTicks > 0 ? b.autoIntervalTicks : b.fireIntervalTicks;
        this.magazine = b.magazine;
        this.reloadTicks = b.reloadTicks;
        this.chargeTicks = b.chargeTicks;
        this.minCharge = b.minCharge;
        this.chargeFloor = b.chargeFloor;
        this.burstCount = b.burstCount;
        this.burstIntervalTicks = b.burstIntervalTicks;
        this.projectiles = b.projectiles;
        this.spreadCount = b.spreadCount;
        this.fanAngle = b.fanAngle;
        this.spreadDamageShare = b.spreadDamageShare;
        this.speed = b.speed;
        this.gravity = b.gravity;
        this.spread = b.spread;
        this.aimSpreadFactor = b.aimSpreadFactor;
        this.bloomPerShot = b.bloomPerShot;
        this.bloomMax = b.bloomMax;
        this.modes = List.copyOf(b.modes);
        this.ammoPolicy = b.ammoPolicy;
        this.specialCooldownTicks = b.specialCooldownTicks;
        this.recoil = b.recoil;
        this.scope = b.scope;
        this.aimZoom = b.aimZoom;
        this.aimMoveSpeed = b.aimMoveSpeed;
        this.durability = b.durability > 0 ? b.durability : defaultDurability(category, stage);
        this.jamChance = b.jamChance;
        this.pierce = b.pierce;
        this.knockback = b.knockback;
        this.equipTicks = b.equipTicks;
        this.range = b.range;
        this.pattern = b.pattern;
        this.patternAngle = b.patternAngle;
        this.visual = b.visual;
        this.projectileScale = b.projectileScale;
        this.fullChargeVisual = b.fullChargeVisual;
        this.traits = b.traits;
        this.fullChargeTraits = b.fullChargeTraits;
        this.modeTraits = Collections.unmodifiableMap(new EnumMap<>(b.modeTraits));
        this.chargeStages = b.chargeStages;
        this.overholdTicks = b.overholdTicks;
        this.overholdFallback = b.overholdFallback;
        this.specialAtFullCharge = b.specialAtFullCharge;
        List<ChargeTier> tiers = new ArrayList<>(b.chargeTiers);
        tiers.sort(Comparator.comparingDouble(ChargeTier::from));
        this.chargeTiers = List.copyOf(tiers);
    }

    /** Durability of a weapon that does not set its own: grows with the stage; quick-firing weapons get more. */
    static int defaultDurability(WeaponCategory category, int stage) {
        int base = switch (Math.max(1, Math.min(5, stage))) {
            case 1 -> 350;
            case 2 -> 600;
            case 3 -> 900;
            case 4 -> 1300;
            default -> 2000;
        };
        int perShot = switch (category) {
            case RIFLE -> 3;
            case PISTOL -> 2;
            case BOW, CROSSBOW, SNIPER -> 1;
        };
        return base * perShot;
    }

    /**
     * A builder for the weapon {@code id} of {@link RangerRoster}, starting from its category's usual handling.
     *
     * @throws IllegalArgumentException if the roster has no such weapon
     */
    public static Builder builder(String id) {
        RangerRoster.Entry entry = RangerRoster.find(id)
                .orElseThrow(() -> new IllegalArgumentException("no ranger weapon " + id + " in RangerRoster"));
        return new Builder(entry);
    }

    /** Item id (without the namespace), as in {@link RangerRoster}. */
    public String id() {
        return id;
    }

    public WeaponCategory category() {
        return category;
    }

    public RangerRarity rarity() {
        return rarity;
    }

    /** Progression stage 1..5. */
    public int stage() {
        return stage;
    }

    /** Damage of one projectile of a normal shot (of a fully drawn or charged shot for charging modes). */
    public float damage() {
        return damage;
    }

    /** Ticks after a shot (after the last shot of a burst) before the next one. */
    public int fireIntervalTicks() {
        return fireIntervalTicks;
    }

    /** Ticks between shots of automatic fire. */
    public int autoIntervalTicks() {
        return autoIntervalTicks;
    }

    /** Ticks after a shot fired in {@code mode} before the next one. */
    public int intervalFor(RangerFireMode mode) {
        return mode == RangerFireMode.AUTO ? autoIntervalTicks : fireIntervalTicks;
    }

    /** Rounds fired before a reload; 0 for bows, which take each arrow straight from the inventory. */
    public int magazine() {
        return magazine;
    }

    /** Whether rounds are taken straight from the inventory, shot by shot, with no magazine and no reload. */
    public boolean directFeed() {
        return magazine == 0;
    }

    /** Ticks a reload (crossbows: cocking and loading) takes at normal reload speed. */
    public int reloadTicks() {
        return reloadTicks;
    }

    /** Ticks to a full draw or charge at normal draw speed; 0 if the weapon never charges. */
    public int chargeTicks() {
        return chargeTicks;
    }

    /** A draw or charge let go below this share is cancelled instead of fired. */
    public float minCharge() {
        return minCharge;
    }

    /** Damage share of a shot at the lowest charge that still fires (a full charge is worth 1). */
    public float chargeFloor() {
        return chargeFloor;
    }

    /** Shots in a burst. */
    public int burstCount() {
        return burstCount;
    }

    /** Ticks between the shots of a burst; 0 fires them all at once. */
    public int burstIntervalTicks() {
        return burstIntervalTicks;
    }

    /** Projectiles per shot outside the spread mode. */
    public int projectiles() {
        return projectiles;
    }

    /** Projectiles of a shot in the spread mode. */
    public int spreadCount() {
        return spreadCount;
    }

    /** Full width of the spread mode's fan, degrees. */
    public float fanAngle() {
        return fanAngle;
    }

    /** Damage of each projectile of the spread mode's fan, as a share of {@link #damage()}. */
    public float spreadDamageShare() {
        return spreadDamageShare;
    }

    /** Muzzle speed, blocks per tick. */
    public float speed() {
        return speed;
    }

    /** Gravity on the projectile, blocks per tick squared. */
    public float gravity() {
        return gravity;
    }

    /** Spread from the hip, degrees (the radius of the cone shots land in). */
    public float spread() {
        return spread;
    }

    /** Spread multiplier while aiming. */
    public float aimSpreadFactor() {
        return aimSpreadFactor;
    }

    /** Spread added by each shot of sustained fire, degrees. */
    public float bloomPerShot() {
        return bloomPerShot;
    }

    /** Most spread sustained fire can add, degrees. */
    public float bloomMax() {
        return bloomMax;
    }

    /** The fire modes, in the order the mode switch cycles them; the first is the default. */
    public List<RangerFireMode> modes() {
        return modes;
    }

    /** The mode at {@code index}, the first mode for an index out of range. */
    public RangerFireMode mode(int index) {
        return index >= 0 && index < modes.size() ? modes.get(index) : modes.get(0);
    }

    /** Whether the weapon has this mode. */
    public boolean hasMode(RangerFireMode mode) {
        return modes.contains(mode);
    }

    public AmmoPolicy ammoPolicy() {
        return ammoPolicy;
    }

    /** Cooldown of the special attack, ticks; 0 if the weapon has none. */
    public int specialCooldownTicks() {
        return specialCooldownTicks;
    }

    /** Whether the weapon has a special attack. */
    public boolean hasSpecial() {
        return specialCooldownTicks > 0;
    }

    /** Whether its special attack can only be used at full draw (it spends the drawn arrow). */
    public boolean specialAtFullCharge() {
        return specialAtFullCharge;
    }

    /**
     * How many equal stages its draw is split into (each change is reported as {@link RangerEvent#CHARGE_STAGE});
     * 0 for none.
     */
    public int chargeStages() {
        return chargeStages;
    }

    /** How long it may be held at full draw before the charge spills, ticks; 0 if it never spills. */
    public int overholdTicks() {
        return overholdTicks;
    }

    /** The draw a spilled charge falls back to and is held at until release, 0..1. */
    public float overholdFallback() {
        return overholdFallback;
    }

    /** What draws below full loose instead of the plain projectile, by the least draw, lowest first. */
    public List<ChargeTier> chargeTiers() {
        return chargeTiers;
    }

    /** The tier a draw below full looses (the highest whose least draw it reaches), or null for the plain one. */
    @Nullable
    public ChargeTier chargeTier(float power) {
        ChargeTier found = null;
        for (ChargeTier tier : chargeTiers) {
            if (power + 1.0e-6f >= tier.from()) {
                found = tier;
            }
        }
        return found;
    }

    /** How it kicks. */
    public RecoilProfile recoil() {
        return recoil;
    }

    /** Its sight. */
    public ScopeType scope() {
        return scope;
    }

    /** Field of view multiplier while aiming (1: no zoom, 0.25: four times). */
    public float aimZoom() {
        return aimZoom;
    }

    /** Movement speed multiplier while aiming or drawing (1: no slowdown). */
    public float aimMoveSpeed() {
        return aimMoveSpeed;
    }

    /** Item durability; each shot wears it by one. */
    public int durability() {
        return durability;
    }

    /** Chance 0..1 that a shot jams the mechanism (a reload clears it). */
    public float jamChance() {
        return jamChance;
    }

    /** Creatures its projectiles pass through on their own (before ammunition and attributes). */
    public int pierce() {
        return pierce;
    }

    /** Knockback of a hit. */
    public float knockback() {
        return knockback;
    }

    /** Ticks after drawing the weapon before it can fire. */
    public int equipTicks() {
        return equipTicks;
    }

    /** How far its projectiles fly before they pop, blocks. */
    public float range() {
        return range;
    }

    /** How long its projectiles fly before they pop, ticks, at muzzle speed. */
    public int lifetimeTicks() {
        int ticks = (int) Math.ceil(range / Math.max(0.05f, speed));
        return Math.max(1, Math.min(RangerLimits.MAX_PROJECTILE_LIFETIME, ticks));
    }

    /** How the projectiles of one shot leave it. */
    public ShotPattern pattern() {
        return pattern;
    }

    /** For volleys and twin barrels: the side angle of the outer projectiles, degrees. */
    public float patternAngle() {
        return patternAngle;
    }

    /** What its projectiles look like. */
    public ProjectileVisual visual() {
        return visual;
    }

    /** Size of its projectiles. */
    public float projectileScale() {
        return projectileScale;
    }

    /** What a fully charged projectile looks like (its normal look if it does not change). */
    public ProjectileVisual fullChargeVisual() {
        return fullChargeVisual != null ? fullChargeVisual : visual;
    }

    /** What every projectile of the weapon does. */
    public ProjectileTraits traits() {
        return traits;
    }

    /** What a fully charged projectile does besides. */
    public ProjectileTraits fullChargeTraits() {
        return fullChargeTraits;
    }

    /** What a projectile fired in {@code mode} does besides. */
    public ProjectileTraits modeTraits(RangerFireMode mode) {
        return modeTraits.getOrDefault(mode, ProjectileTraits.NONE);
    }

    /** Whether any of its modes charges. */
    public boolean charges() {
        return modes.stream().anyMatch(RangerFireMode::charges);
    }

    @Override
    public String toString() {
        return "RangerWeaponSpec[" + id + "]";
    }

    /** Builds a {@link RangerWeaponSpec}, starting from the usual handling of the weapon's category. */
    public static final class Builder {

        private final String id;
        private final RangerRoster.Entry entry;
        private float damage = Float.NaN;
        private int fireIntervalTicks;
        private int autoIntervalTicks;
        private int magazine;
        private int reloadTicks;
        private int chargeTicks;
        private float minCharge;
        private float chargeFloor;
        private int burstCount = 3;
        private int burstIntervalTicks = 2;
        private int projectiles = 1;
        private int spreadCount = 5;
        private float fanAngle = 24.0f;
        private float spreadDamageShare = FAN_TOTAL_SHARE / 5;
        private float speed;
        private float gravity;
        private float spread;
        private float aimSpreadFactor;
        private float bloomPerShot;
        private float bloomMax;
        private List<RangerFireMode> modes;
        private AmmoPolicy ammoPolicy = AmmoPolicy.ANY;
        private int specialCooldownTicks;
        private RecoilProfile recoil;
        private ScopeType scope;
        private float aimZoom;
        private float aimMoveSpeed;
        private int durability;
        private float jamChance;
        private int pierce;
        private float knockback;
        private int equipTicks;
        private float range;
        private ShotPattern pattern = ShotPattern.STRAIGHT;
        private float patternAngle;
        private ProjectileVisual visual;
        private float projectileScale = 1.0f;
        @Nullable
        private ProjectileVisual fullChargeVisual;
        private ProjectileTraits traits = ProjectileTraits.NONE;
        private ProjectileTraits fullChargeTraits = ProjectileTraits.NONE;
        private final EnumMap<RangerFireMode, ProjectileTraits> modeTraits = new EnumMap<>(RangerFireMode.class);
        private int chargeStages;
        private int overholdTicks;
        private float overholdFallback = 1.0f;
        private boolean specialAtFullCharge;
        private final List<ChargeTier> chargeTiers = new ArrayList<>();

        private Builder(RangerRoster.Entry entry) {
            this.id = entry.id();
            this.entry = entry;
            this.recoil = RecoilProfile.of(entry.category());
            this.visual = ProjectileVisual.of(AmmoFamily.of(entry.category()));
            switch (entry.category()) {
                case BOW -> {
                    magazine = 0;
                    fireIntervalTicks = 4;
                    chargeTicks = 20;
                    minCharge = 0.15f;
                    chargeFloor = 0.25f;
                    speed = 3.0f;
                    gravity = 0.05f;
                    spread = 1.0f;
                    aimSpreadFactor = 0.6f;
                    modes = List.of(RangerFireMode.CHARGED);
                    scope = ScopeType.NONE;
                    aimZoom = 0.85f;
                    aimMoveSpeed = 0.6f;
                    knockback = 0.35f;
                    equipTicks = 8;
                    range = 90.0f;
                }
                case CROSSBOW -> {
                    magazine = 1;
                    reloadTicks = 26;
                    fireIntervalTicks = 4;
                    chargeTicks = 30;
                    minCharge = 0.3f;
                    chargeFloor = 0.6f;
                    speed = 3.2f;
                    gravity = 0.035f;
                    spread = 0.8f;
                    aimSpreadFactor = 0.5f;
                    modes = List.of(RangerFireMode.SINGLE);
                    scope = ScopeType.NONE;
                    aimZoom = 0.8f;
                    aimMoveSpeed = 0.75f;
                    knockback = 0.45f;
                    equipTicks = 10;
                    range = 100.0f;
                }
                case PISTOL -> {
                    magazine = 12;
                    reloadTicks = 24;
                    fireIntervalTicks = 5;
                    chargeTicks = 30;
                    minCharge = 0.25f;
                    chargeFloor = 0.4f;
                    speed = 2.8f;
                    gravity = 0.012f;
                    spread = 2.2f;
                    aimSpreadFactor = 0.55f;
                    bloomPerShot = 0.4f;
                    bloomMax = 3.0f;
                    modes = List.of(RangerFireMode.SINGLE);
                    scope = ScopeType.IRON;
                    aimZoom = 0.9f;
                    aimMoveSpeed = 0.9f;
                    knockback = 0.12f;
                    equipTicks = 6;
                    range = 70.0f;
                }
                case RIFLE -> {
                    magazine = 30;
                    reloadTicks = 40;
                    fireIntervalTicks = 4;
                    chargeTicks = 30;
                    minCharge = 0.25f;
                    chargeFloor = 0.4f;
                    speed = 3.2f;
                    gravity = 0.01f;
                    spread = 1.6f;
                    aimSpreadFactor = 0.5f;
                    bloomPerShot = 0.25f;
                    bloomMax = 4.0f;
                    modes = List.of(RangerFireMode.AUTO);
                    scope = ScopeType.IRON;
                    aimZoom = 0.8f;
                    aimMoveSpeed = 0.8f;
                    knockback = 0.06f;
                    equipTicks = 10;
                    range = 90.0f;
                }
                case SNIPER -> {
                    magazine = 5;
                    reloadTicks = 50;
                    fireIntervalTicks = 24;
                    chargeTicks = 30;
                    minCharge = 1.0f;
                    chargeFloor = 1.0f;
                    speed = 5.0f;
                    gravity = 0.006f;
                    spread = 4.0f;
                    aimSpreadFactor = 0.04f;
                    modes = List.of(RangerFireMode.SINGLE);
                    scope = ScopeType.SIMPLE;
                    aimZoom = 0.3f;
                    aimMoveSpeed = 0.55f;
                    knockback = 0.6f;
                    pierce = 1;
                    equipTicks = 16;
                    range = 160.0f;
                }
            }
        }

        /** Damage of one projectile (of a full charge for charging modes). */
        public Builder damage(float damage) {
            this.damage = damage;
            return this;
        }

        /** Ticks between shots. */
        public Builder fireInterval(int ticks) {
            this.fireIntervalTicks = ticks;
            return this;
        }

        /** Ticks between shots of automatic fire (when it differs from the other modes). */
        public Builder autoInterval(int ticks) {
            this.autoIntervalTicks = ticks;
            return this;
        }

        /** Magazine size and reload length. */
        public Builder magazine(int rounds, int reloadTicks) {
            this.magazine = rounds;
            this.reloadTicks = reloadTicks;
            return this;
        }

        /** Ticks to a full draw or charge. */
        public Builder charge(int ticks) {
            this.chargeTicks = ticks;
            return this;
        }

        /** The lowest charge that fires, and the damage share it is worth. */
        public Builder chargeFloor(float minCharge, float damageShare) {
            this.minCharge = minCharge;
            this.chargeFloor = damageShare;
            return this;
        }

        /** Shots per burst and the ticks between them (0: all at once). */
        public Builder burst(int count, int intervalTicks) {
            this.burstCount = count;
            this.burstIntervalTicks = intervalTicks;
            return this;
        }

        /** Projectiles per normal shot. */
        public Builder projectiles(int count) {
            this.projectiles = count;
            return this;
        }

        /**
         * Projectiles and fan width of the spread mode; together the fan is worth {@link #FAN_TOTAL_SHARE} of a
         * normal shot when every projectile hits.
         */
        public Builder fan(int count, float angle) {
            return fan(count, angle, FAN_TOTAL_SHARE / Math.max(1, count));
        }

        /** Projectiles and fan width of the spread mode, and the damage share of each. */
        public Builder fan(int count, float angle, float share) {
            this.spreadCount = count;
            this.fanAngle = angle;
            this.spreadDamageShare = share;
            return this;
        }

        /** Muzzle speed and gravity. */
        public Builder ballistics(float speed, float gravity) {
            this.speed = speed;
            this.gravity = gravity;
            return this;
        }

        /** Spread from the hip, and its multiplier while aiming. */
        public Builder spread(float degrees, float aimFactor) {
            this.spread = degrees;
            this.aimSpreadFactor = aimFactor;
            return this;
        }

        /** Spread added by each shot of sustained fire, and the most it can add. */
        public Builder bloom(float perShot, float max) {
            this.bloomPerShot = perShot;
            this.bloomMax = max;
            return this;
        }

        /** The fire modes; the first is the default. */
        public Builder modes(RangerFireMode... modes) {
            this.modes = List.of(modes);
            return this;
        }

        /** Which ammunition it takes. */
        public Builder ammo(AmmoPolicy policy) {
            this.ammoPolicy = policy;
            return this;
        }

        /** Gives it a special attack with this cooldown. */
        public Builder special(int cooldownTicks) {
            this.specialCooldownTicks = cooldownTicks;
            return this;
        }

        /** Its kick, as the category's scaled by {@code factor}. */
        public Builder recoil(float factor) {
            this.recoil = RecoilProfile.of(entry.category()).scaled(factor);
            return this;
        }

        /** Its kick. */
        public Builder recoil(RecoilProfile profile) {
            this.recoil = profile;
            return this;
        }

        /** Its sight and zoom. */
        public Builder scope(ScopeType scope, float zoom) {
            this.scope = scope;
            this.aimZoom = zoom;
            return this;
        }

        /** Its durability (instead of the stage's usual). */
        public Builder durability(int durability) {
            this.durability = durability;
            return this;
        }

        /** Chance a shot jams. */
        public Builder jam(float chance) {
            this.jamChance = chance;
            return this;
        }

        /** Creatures its projectiles pass through. */
        public Builder pierce(int targets) {
            this.pierce = targets;
            return this;
        }

        /** Knockback of a hit. */
        public Builder knockback(float knockback) {
            this.knockback = knockback;
            return this;
        }

        /** Range of its projectiles. */
        public Builder range(float blocks) {
            this.range = blocks;
            return this;
        }

        /** How the projectiles of a shot leave it, and their side angle. */
        public Builder pattern(ShotPattern pattern, float angle) {
            this.pattern = pattern;
            this.patternAngle = angle;
            return this;
        }

        /** What its projectiles look like, and their size. */
        public Builder visual(ProjectileVisual visual, float scale) {
            this.visual = visual;
            this.projectileScale = scale;
            return this;
        }

        /** What a fully charged projectile looks like. */
        public Builder fullChargeVisual(ProjectileVisual visual) {
            this.fullChargeVisual = visual;
            return this;
        }

        /** What every projectile does. */
        public Builder traits(ProjectileTraits traits) {
            this.traits = traits;
            return this;
        }

        /** What a fully charged projectile does besides. */
        public Builder fullCharge(ProjectileTraits traits) {
            this.fullChargeTraits = traits;
            return this;
        }

        /** What a projectile fired in {@code mode} does besides. */
        public Builder modeTraits(RangerFireMode mode, ProjectileTraits traits) {
            this.modeTraits.put(mode, traits);
            return this;
        }

        /** Splits the draw into {@code stages} equal stages, each change reported to clients. */
        public Builder chargeStages(int stages) {
            this.chargeStages = stages;
            return this;
        }

        /**
         * Lets the charge spill when held at full for longer than {@code ticks}: the draw falls back to
         * {@code fallback} and stays there until release.
         */
        public Builder overhold(int ticks, float fallback) {
            this.overholdTicks = ticks;
            this.overholdFallback = fallback;
            return this;
        }

        /** The special attack can only be used at full draw. */
        public Builder specialAtFullCharge() {
            this.specialAtFullCharge = true;
            return this;
        }

        /** What draws from {@code from} on (below full) loose instead of the plain projectile. */
        public Builder chargeTier(float from, ProjectileVisual visual, ProjectileTraits traits, float speedScale) {
            this.chargeTiers.add(new ChargeTier(from, visual, traits, speedScale));
            return this;
        }

        /**
         * The spec.
         *
         * @throws IllegalArgumentException if a number is out of its range (each message names the weapon)
         */
        public RangerWeaponSpec build() {
            check(Float.isFinite(damage) && damage > 0.0f, "damage must be positive");
            check(fireIntervalTicks >= 1, "fire interval must be at least a tick");
            check(autoIntervalTicks >= 0, "auto interval must not be negative");
            check(magazine >= 0, "magazine must not be negative");
            check(magazine == 0 || reloadTicks >= 1, "a magazine needs a reload of at least a tick");
            check(magazine > 0 || entry.category() == WeaponCategory.BOW, "only bows feed straight from the inventory");
            check(modes != null && !modes.isEmpty(), "needs at least one fire mode");
            check(modes.stream().distinct().count() == modes.size(), "fire modes must not repeat");
            check(!modes.contains(RangerFireMode.CHARGED) || chargeTicks >= 1, "a charged mode needs charge ticks");
            check(magazine > 0 || modes.equals(List.of(RangerFireMode.CHARGED)), "bows only draw");
            check(minCharge >= 0.0f && minCharge <= 1.0f, "min charge must be 0..1");
            check(chargeFloor > 0.0f && chargeFloor <= 1.0f, "charge floor must be 0..1");
            check(burstCount >= 1 && burstIntervalTicks >= 0, "burst must have shots and a non-negative interval");
            check(projectiles >= 1 && projectiles <= RangerLimits.MAX_PROJECTILES_PER_SHOT,
                    "projectiles per shot out of range");
            check(spreadCount >= 1 && spreadCount <= RangerLimits.MAX_PROJECTILES_PER_SHOT,
                    "spread count out of range");
            check(Float.isFinite(fanAngle) && fanAngle >= 0.0f && fanAngle <= 90.0f, "fan angle must be 0..90");
            check(Float.isFinite(spreadDamageShare) && spreadDamageShare > 0.0f && spreadDamageShare <= 1.0f,
                    "fan damage share must be 0..1");
            check(Float.isFinite(speed) && speed > 0.0f && speed <= 12.0f, "speed must be 0..12");
            check(Float.isFinite(gravity) && gravity >= 0.0f && gravity <= 0.2f, "gravity must be 0..0.2");
            check(Float.isFinite(spread) && spread >= 0.0f && spread <= 30.0f, "spread must be 0..30");
            check(Float.isFinite(aimSpreadFactor) && aimSpreadFactor >= 0.0f && aimSpreadFactor <= 1.0f,
                    "aim spread factor must be 0..1");
            check(Float.isFinite(bloomPerShot) && bloomPerShot >= 0.0f && bloomMax >= 0.0f,
                    "bloom must not be negative");
            check(specialCooldownTicks >= 0, "special cooldown must not be negative");
            check(aimZoom > 0.0f && aimZoom <= 1.0f, "aim zoom must be 0..1");
            check(aimMoveSpeed > 0.0f && aimMoveSpeed <= 1.0f, "aim move speed must be 0..1");
            check(durability >= 0, "durability must not be negative");
            check(jamChance >= 0.0f && jamChance <= 0.1f, "jam chance must be 0..0.1");
            check(pierce >= 0, "pierce must not be negative");
            check(Float.isFinite(knockback) && knockback >= 0.0f && knockback <= 3.0f, "knockback must be 0..3");
            check(equipTicks >= 0, "equip ticks must not be negative");
            check(Float.isFinite(range) && range >= 4.0f && range <= 256.0f, "range must be 4..256");
            check(Float.isFinite(patternAngle) && patternAngle >= 0.0f && patternAngle <= 45.0f,
                    "pattern angle must be 0..45");
            check(pattern != ShotPattern.TWIN || magazine >= 2, "twin barrels need at least two rounds");
            check(Float.isFinite(projectileScale) && projectileScale > 0.0f && projectileScale <= 4.0f,
                    "projectile scale must be 0..4");
            check(traits != null && fullChargeTraits != null, "traits must not be null");
            check(chargeStages >= 0 && chargeStages <= 10, "charge stages must be 0..10");
            check(overholdTicks >= 0, "overhold must not be negative");
            check(overholdTicks == 0 || overholdFallback >= minCharge && overholdFallback < FULL_CHARGE,
                    "a spilled charge must fall back below full and still fire");
            check(!specialAtFullCharge || specialCooldownTicks > 0, "a full-draw special needs a special");
            for (ChargeTier tier : chargeTiers) {
                check(tier.visual() != null && tier.traits() != null, "a charge tier needs a look and traits");
                check(Float.isFinite(tier.from()) && tier.from() > 0.0f && tier.from() < FULL_CHARGE,
                        "a charge tier starts between no draw and full");
                check(Float.isFinite(tier.speedScale()) && tier.speedScale() > 0.0f && tier.speedScale() <= 3.0f,
                        "a charge tier's speed scale must be 0..3");
            }
            return new RangerWeaponSpec(this);
        }

        private void check(boolean condition, String message) {
            if (!condition) {
                throw new IllegalArgumentException(id + ": " + message);
            }
        }
    }
}
