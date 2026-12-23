package com.example.bubblegun.ranger.core;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Everything one shot sends out: how many projectiles, at what angles, how fast, how hard, and with which traits
 * (weapon, ammunition, fire mode and charge combined). The server spawns exactly these; the client can draw the
 * same muzzle flashes from it. Deterministic for a given random generator.
 *
 * @param projectiles what leaves the weapon (at least one)
 * @param ammo        the ammunition fired
 * @param charged     whether it was a drawn or charged shot
 * @param fullCharge  whether it was fully drawn or charged
 * @param power       draw or charge 0..1 (1 for uncharged shots)
 */
public record ShotPlan(List<Projectile> projectiles, AmmoKind ammo, boolean charged, boolean fullCharge,
                       float power) {

    /** How much the outer projectiles of a fan spread out on their own besides the fan, as a share of the cone. */
    private static final float FAN_JITTER = 0.5f;
    /** Least cone a barrage scatters into, degrees. */
    private static final float BARRAGE_MIN_CONE = 6.0f;
    /** Size of each barrage bubble. */
    private static final float BARRAGE_SCALE = 0.5f;
    /** Speed share of a barely drawn arrow. */
    private static final float MIN_DRAW_SPEED = 0.45f;
    /** Bows scatter more when barely drawn: up to this many times the cone. */
    private static final float WEAK_DRAW_SPREAD = 2.0f;
    /** No projectile flies faster than this, blocks per tick (a charge tier's speed-up stops here). */
    private static final float MAX_SPEED = 12.0f;

    /**
     * One projectile of the shot.
     *
     * @param yaw           offset to the right of the aim, degrees
     * @param pitch         offset above the aim, degrees
     * @param speed         blocks per tick
     * @param damage        damage of a hit, with every bonus of the weapon, ammunition, charge and the shooter's
     *                      attributes already in (critical hits, marks and set bonuses come on the hit)
     * @param gravity       blocks per tick squared
     * @param traits        what it does (its own damage multiplier is already in {@code damage} and is 1)
     * @param visual        what it looks like
     * @param scale         its size
     * @param lifetimeTicks how long it flies before it pops
     * @param barrel        which barrel it leaves from (twin weapons), 0 otherwise
     * @param side          sideways offset of its barrel from the aim line: -1 left, 0 centre, 1 right
     */
    public record Projectile(float yaw, float pitch, float speed, float damage, float gravity,
                             ProjectileTraits traits, ProjectileVisual visual, float scale, int lifetimeTicks,
                             int barrel, int side) {
    }

    /**
     * What a shot is asked to be.
     *
     * @param spec      the weapon
     * @param mode      its fire mode
     * @param ammo      the ammunition fired (a kind the weapon cannot fire counts as its basic round)
     * @param power     draw or charge 0..1 (1 for uncharged shots)
     * @param charged   whether the shot was drawn or charged
     * @param shotIndex the weapon's shot counter (rainbow rounds cycle their element by it)
     * @param barrel    which barrel fires
     * @param stats     the shooter's ranger attributes
     * @param aiming    whether the shooter aims
     * @param moving    whether the shooter moves
     * @param airborne  whether the shooter is in the air
     * @param bloom     spread added by sustained fire, degrees
     */
    public record Request(RangerWeaponSpec spec, RangerFireMode mode, AmmoKind ammo, float power, boolean charged,
                          int shotIndex, int barrel, RangerStats stats, boolean aiming, boolean moving,
                          boolean airborne, float bloom) {
    }

    /** Plans a shot. */
    public static ShotPlan plan(Request request, RandomGenerator random) {
        RangerWeaponSpec spec = request.spec();
        RangerStats stats = request.stats();
        AmmoKind ammo = request.ammo() != null && request.ammo().fits(spec) ? request.ammo()
                : AmmoKind.base(spec.category());
        float power = Float.isFinite(request.power()) ? Math.max(0.0f, Math.min(1.0f, request.power())) : 1.0f;
        boolean charged = request.charged();
        boolean full = charged && power >= RangerWeaponSpec.FULL_CHARGE;
        RangerFireMode mode = request.mode() != null && spec.hasMode(request.mode()) ? request.mode()
                : spec.mode(0);

        ProjectileTraits traits = spec.traits();
        if (ammo.isSpecial()) {
            traits = traits.merge(ammo.traits());
        }
        traits = traits.merge(spec.modeTraits(mode));
        // A draw below full may loose another arrow than the plain one (the Divine Tidebreaker's stages).
        RangerWeaponSpec.ChargeTier tier = charged && !full ? spec.chargeTier(power) : null;
        if (full) {
            traits = traits.merge(spec.fullChargeTraits());
        } else if (tier != null) {
            traits = traits.merge(tier.traits());
        }
        float damage = spec.damage() * chargeMultiplier(spec, charged, power) * traits.damage() * stats.rangedDamage()
                * (ammo.isSpecial() ? stats.specialAmmoDamage() : 1.0f) * (charged ? stats.chargedShotDamage() : 1.0f);
        ProjectileTraits.Builder finalTraits = traits.toBuilder().damage(1.0f);
        if (traits.element() == Element.RAINBOW) {
            finalTraits.element(Element.rainbowCycle(request.shotIndex()));
        }
        int pierce = traits.pierce() + spec.pierce() + stats.penetration();
        finalTraits.pierce(pierce, traits.pierceFalloff());
        ProjectileTraits shotTraits = finalTraits.build();

        float speed = spec.speed() * stats.velocity();
        if (spec.category() == WeaponCategory.BOW) {
            speed *= MIN_DRAW_SPEED + (1.0f - MIN_DRAW_SPEED) * power;
        }
        if (tier != null) {
            speed = Math.min(MAX_SPEED, speed * tier.speedScale());
        }
        float cone = SpreadModel.coneRadius(spec, request.aiming(), request.moving(), request.airborne(),
                request.bloom(), stats.accuracy());
        if (spec.category() == WeaponCategory.BOW) {
            cone *= 1.0f + (WEAK_DRAW_SPREAD - 1.0f) * (1.0f - power);
        }
        ProjectileVisual visual = full ? spec.fullChargeVisual() : tier != null ? tier.visual() : spec.visual();
        float scale = spec.projectileScale() * shotTraits.scale();
        float gravity = spec.gravity() * shotTraits.gravityScale();
        int lifetime = lifetime(spec.range(), speed);

        List<Projectile> projectiles = new ArrayList<>();
        if (mode == RangerFireMode.SPREAD) {
            int count = spec.spreadCount();
            float pelletDamage = damage * spec.spreadDamageShare();
            for (int i = 0; i < count; i++) {
                float[] jitter = SpreadModel.sample(cone * FAN_JITTER, random);
                projectiles.add(new Projectile(SpreadModel.fanOffset(i, count, spec.fanAngle()) + jitter[0],
                        jitter[1], speed, pelletDamage, gravity, shotTraits, visual, scale, lifetime, 0, 0));
            }
        } else {
            int count = spec.projectiles();
            for (int i = 0; i < count; i++) {
                float[] offset = SpreadModel.sample(cone, random);
                float yaw = offset[0];
                ProjectileTraits own = shotTraits;
                int side = 0;
                if (spec.pattern() == ShotPattern.CONVERGE && i > 0) {
                    // Side arrows alternate right and left, each pair further out, and bend back to the aim.
                    int pair = (i + 1) / 2;
                    yaw += (i % 2 == 1 ? 1.0f : -1.0f) * spec.patternAngle() * pair;
                    own = shotTraits.toBuilder().converge().build();
                } else if (spec.pattern() == ShotPattern.TWIN) {
                    side = request.barrel() == 0 ? -1 : 1;
                    yaw += side * spec.patternAngle() * 0.5f;
                }
                projectiles.add(new Projectile(yaw, offset[1], speed, damage, gravity, own, visual, scale, lifetime,
                        request.barrel(), side));
            }
        }
        if (shotTraits.barrage() > 0) {
            projectiles = barrage(projectiles, shotTraits, Math.max(cone, BARRAGE_MIN_CONE), random);
        }
        return new ShotPlan(List.copyOf(projectiles), ammo, charged, full, charged ? power : 1.0f);
    }

    /** Damage multiplier of a draw or charge: the floor at the least charge that fires, 1 at a full one. */
    static float chargeMultiplier(RangerWeaponSpec spec, boolean charged, float power) {
        if (!charged) {
            return 1.0f;
        }
        float min = spec.minCharge();
        if (min >= 1.0f) {
            return 1.0f;
        }
        float t = Math.max(0.0f, Math.min(1.0f, (power - min) / (1.0f - min)));
        return spec.chargeFloor() + (1.0f - spec.chargeFloor()) * t;
    }

    private static int lifetime(float range, float speed) {
        int ticks = (int) Math.ceil(range / Math.max(0.05f, speed));
        return Math.max(1, Math.min(RangerLimits.MAX_PROJECTILE_LIFETIME, ticks));
    }

    /** Every projectile becomes a cluster of small bubbles; never more than the per-shot limit in all. */
    private static List<Projectile> barrage(List<Projectile> rounds, ProjectileTraits traits, float cone,
                                            RandomGenerator random) {
        int perRound = Math.max(2, Math.min(traits.barrage(), RangerLimits.MAX_PROJECTILES_PER_SHOT / rounds.size()));
        // Fewer bubbles than asked keep the round's total damage.
        float share = traits.barrageShare() * traits.barrage() / perRound;
        // Each bubble keeps the round's element, chains, marks and explosions, not its fields or critters.
        ProjectileTraits bubbleTraits = traits.forChildren();
        List<Projectile> bubbles = new ArrayList<>();
        for (Projectile round : rounds) {
            for (int i = 0; i < perRound && bubbles.size() < RangerLimits.MAX_PROJECTILES_PER_SHOT; i++) {
                float[] offset = SpreadModel.sample(cone, random);
                bubbles.add(new Projectile(round.yaw() + offset[0], round.pitch() + offset[1], round.speed(),
                        round.damage() * share, round.gravity(), bubbleTraits, ProjectileVisual.MINI_BUBBLE,
                        round.scale() * BARRAGE_SCALE, round.lifetimeTicks(), round.barrel(), round.side()));
            }
        }
        return bubbles;
    }

    /** Total damage of the shot if every projectile hits (for balance tables). */
    public float totalDamage() {
        float total = 0.0f;
        for (Projectile projectile : projectiles) {
            total += projectile.damage();
        }
        return total;
    }

    /**
     * A fresh budget for the extra projectiles this shot's projectiles may make between them (splits, released
     * shots, mini bubbles, stars), shared by all of them, bringing the shot to at most {@link #lifetimeCap()}
     * projectiles in all. So a recursive bubble makes at most seven projectiles per shot, from a fan too.
     */
    public SplitBudget newBudget() {
        int generations = 0;
        for (Projectile projectile : projectiles) {
            generations = Math.max(generations, projectile.traits().splitGenerations());
        }
        return new SplitBudget(generations, lifetimeCap() - projectiles.size());
    }

    /**
     * How many projectiles the shot may come to in all: never more than one of its projectiles and everything it
     * alone could make, nor than it fires itself if that is more. A fan of five recursive bubbles therefore comes to
     * seven, not thirty-five; a single splitting bolt keeps all its splits.
     */
    public int lifetimeCap() {
        int largestDemand = 0;
        for (Projectile projectile : projectiles) {
            largestDemand = Math.max(largestDemand, projectile.traits().extraProjectileDemand());
        }
        long oneLineage = 1L + Math.min(largestDemand, RangerLimits.MAX_EXTRA_PROJECTILES);
        int cap = (int) Math.max(projectiles.size(), oneLineage);
        for (Projectile projectile : projectiles) {
            int own = projectile.traits().shotCap();
            if (own > 0) {
                cap = Math.min(cap, Math.max(projectiles.size(), own));
            }
        }
        return cap;
    }
}
