package com.example.bubblegun.ranger.core;

import com.example.bubblegun.ranger.core.ProjectileTraits.CritterSpawn;
import com.example.bubblegun.ranger.core.ProjectileTraits.FieldSpawn;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import static com.example.bubblegun.ranger.core.WeaponCategory.BOW;
import static com.example.bubblegun.ranger.core.WeaponCategory.CROSSBOW;
import static com.example.bubblegun.ranger.core.WeaponCategory.PISTOL;
import static com.example.bubblegun.ranger.core.WeaponCategory.RIFLE;
import static com.example.bubblegun.ranger.core.WeaponCategory.SNIPER;

/**
 * The 31 kinds of ranger ammunition: four basic rounds, one per {@link AmmoFamily}, and 27 special bubble charges
 * that fit onto the projectile of any compatible weapon in place of a basic round. Each kind's item id is its
 * {@link #id()}; its effects are its {@link #traits()}.
 */
public enum AmmoKind {
    // Basic rounds.
    FOAM_ARROW(AmmoFamily.ARROW, set(BOW), ProjectileTraits.NONE),
    REINFORCED_BOLT(AmmoFamily.BOLT, set(CROSSBOW), ProjectileTraits.NONE),
    STANDARD_BUBBLE_AMMO(AmmoFamily.BUBBLE, set(PISTOL, RIFLE), ProjectileTraits.NONE),
    DENSE_PEARL_ROUND(AmmoFamily.PEARL, set(SNIPER), ProjectileTraits.NONE),

    // Elemental charges.
    FROST_BUBBLE_AMMO(null, all(), fx().element(Element.FROST).explosion(1.5f, 0.3f).build()),
    EMBER_BUBBLE_AMMO(null, all(), fx().element(Element.EMBER)
            .field(new FieldSpawn(FieldKind.EMBER_BURST, 1.5f, 10, 0.3f)).build()),
    VENOM_BUBBLE_AMMO(null, all(), fx().damage(0.95f).element(Element.VENOM).build()),
    ELECTRIC_BUBBLE_AMMO(null, all(), fx().damage(0.95f).element(Element.ELECTRIC).chain(1, 5.0f, 0.5f).build()),
    ABYSSAL_AMMO(null, all(), fx().element(Element.ABYSSAL)
            .field(new FieldSpawn(FieldKind.RIFT, 1.5f, 20, 0.15f)).build()),
    CELESTIAL_AMMO(null, all(), fx().damage(1.05f).element(Element.CELESTIAL).critBonus(0.10f).build()),

    // Special charges.
    BOUNCING_BUBBLE_AMMO(null, set(PISTOL, RIFLE, CROSSBOW), fx().damage(0.9f).bounces(3).build()),
    PIERCING_BUBBLE_AMMO(null, set(BOW, CROSSBOW, RIFLE, SNIPER), fx().damage(0.9f).pierce(3, 0.1f).build()),
    SPLITTER_BUBBLE_AMMO(null, set(BOW, CROSSBOW, PISTOL, RIFLE), fx().damage(0.9f).hitSplit(3, 0.4f, 1)
            .build()),
    HOMING_BUBBLE_AMMO(null, set(BOW, PISTOL, RIFLE), fx().damage(0.9f)
            .homing(ProjectileTraits.DEFAULT_HOMING_TURN, 16.0f, 60.0f).build()),
    EXPLOSIVE_BUBBLE_AMMO(null, set(CROSSBOW, RIFLE, SNIPER, PISTOL), fx().damage(0.9f).explosion(2.0f, 0.6f)
            .build()),
    STICKY_BUBBLE_AMMO(null, set(PISTOL, RIFLE, CROSSBOW), fx().damage(0.5f).sticky(20).explosion(1.5f, 0.9f)
            .build()),
    GRAVITY_BUBBLE_AMMO(null, set(CROSSBOW, SNIPER), fx().damage(0.9f)
            .field(new FieldSpawn(FieldKind.SINGULARITY, 4.0f, 20, 0.0f)).build()),
    RAINBOW_AMMO(null, all(), fx().element(Element.RAINBOW).build()),
    PHANTOM_AMMO(null, set(BOW, CROSSBOW, SNIPER), fx().damage(0.9f).pierce(4, 0.05f).phantom().build()),
    CHAIN_LIGHTNING_AMMO(null, set(PISTOL, RIFLE, CROSSBOW), fx().damage(0.9f).element(Element.ELECTRIC)
            .chain(3, 6.0f, 0.6f).build()),
    BUBBLE_BEE_AMMO(null, set(PISTOL, RIFLE, CROSSBOW), fx().damage(0.85f)
            .critter(new CritterSpawn(CritterKind.BEE, 1, 0)).build()),
    JELLYFISH_AMMO(null, set(PISTOL, CROSSBOW, RIFLE), fx().damage(0.8f)
            .critter(new CritterSpawn(CritterKind.JELLYFISH, 1, 0)).build()),
    FOAM_HOUND_AMMO(null, set(CROSSBOW, RIFLE), fx().damage(0.8f)
            .critter(new CritterSpawn(CritterKind.HOUND, 1, 0)).build()),
    HYDRA_BURST_AMMO(null, set(BOW, CROSSBOW, RIFLE), fx().damage(0.85f)
            .critter(new CritterSpawn(CritterKind.HYDRA_HEAD, 3, 6)).build()),

    // Experimental charges.
    BUBBLECEPTION_AMMO(null, set(PISTOL, RIFLE, SNIPER), fx().damage(0.75f).innerShots(1, 0.6f).build()),
    GUNSHOT_BUBBLE_AMMO(null, set(PISTOL, RIFLE), fx().damage(0.8f).miniBubbles(4, 0.25f).build()),
    SOAPWORM_AMMO(null, set(CROSSBOW, RIFLE, SNIPER), fx().damage(0.8f)
            .critter(new CritterSpawn(CritterKind.WORM, 1, 0)).build()),
    RECURSIVE_BUBBLE_AMMO(null, set(BOW, PISTOL, RIFLE), fx().damage(0.8f).hitSplit(2, 0.5f, 2)
            .shotCap(RangerLimits.RECURSIVE_SHOT_CAP).build()),
    BUBBLE_BARRAGE_AMMO(null, set(PISTOL, RIFLE, CROSSBOW), fx().barrage(8, 0.18f).build()),
    MIMIC_PROJECTILE_AMMO(null, set(PISTOL, CROSSBOW), fx().damage(0.8f)
            .critter(new CritterSpawn(CritterKind.MIMIC, 1, 4)).build()),
    BUBBLE_ARSENAL_AMMO(null, set(RIFLE, SNIPER, CROSSBOW), fx().damage(0.75f)
            .critter(new CritterSpawn(CritterKind.ARSENAL_GUN, 3, 0)).build());

    private static final AmmoKind[] VALUES = values();

    @Nullable
    private final AmmoFamily family;
    private final Set<WeaponCategory> categories;
    private final ProjectileTraits traits;

    AmmoKind(@Nullable AmmoFamily family, Set<WeaponCategory> categories, ProjectileTraits traits) {
        this.family = family;
        this.categories = Collections.unmodifiableSet(categories);
        this.traits = traits;
    }

    private static Set<WeaponCategory> set(WeaponCategory first, WeaponCategory... rest) {
        return EnumSet.of(first, rest);
    }

    private static Set<WeaponCategory> all() {
        return EnumSet.allOf(WeaponCategory.class);
    }

    private static ProjectileTraits.Builder fx() {
        return ProjectileTraits.builder();
    }

    /** The item id under the mod's namespace ({@code foam_arrow}, {@code frost_bubble_ammo}...). */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The family of a basic round, or {@code null} for a special charge. */
    @Nullable
    public AmmoFamily family() {
        return family;
    }

    /** Whether this is a special bubble charge rather than a basic round. */
    public boolean isSpecial() {
        return family == null;
    }

    /** The weapon categories it can be fired from. */
    public Set<WeaponCategory> categories() {
        return categories;
    }

    /** What it does to the projectile it is fired with. */
    public ProjectileTraits traits() {
        return traits;
    }

    /** Whether weapons of this category can fire it at all. */
    public boolean fits(WeaponCategory category) {
        return categories.contains(category);
    }

    /**
     * Whether this weapon may fire it: its category must take it, and a weapon that only takes basic rounds (or
     * makes its own projectile) never takes a special charge.
     */
    public boolean fits(RangerWeaponSpec spec) {
        return fits(spec.category()) && (!isSpecial() || spec.ammoPolicy().acceptsSpecial());
    }

    /** The basic round of a weapon category. */
    public static AmmoKind base(WeaponCategory category) {
        return switch (AmmoFamily.of(category)) {
            case ARROW -> FOAM_ARROW;
            case BOLT -> REINFORCED_BOLT;
            case BUBBLE -> STANDARD_BUBBLE_AMMO;
            case PEARL -> DENSE_PEARL_ROUND;
        };
    }

    /** The kind with this item id (without the namespace). */
    public static Optional<AmmoKind> byId(String id) {
        if (id == null || id.isEmpty()) {
            return Optional.empty();
        }
        for (AmmoKind kind : VALUES) {
            if (kind.id().equals(id)) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }

    /** The kind with this index, or {@code null} for an unknown index. */
    public static AmmoKind byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }
}
