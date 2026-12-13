package com.example.bubblegun;

import net.minecraft.entity.attribute.ClampedEntityAttribute;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

/**
 * Player attributes added by the mod, all synced to the client so tooltips, the HUD and the bubble rendering
 * can use them:
 *
 * <ul>
 *   <li>summoner class, Terraria style: how many minion slots a player has, how hard their minions hit, and
 *       multipliers of their speed, attack speed, health, search range, area damage, healing and
 *       responsiveness, raised by summoner armour and accessories;</li>
 *   <li>bubble blower: how big blown bubbles can get, how long they live, how much they shimmer and whether
 *       the player can steer them, raised by the bubble amulets;</li>
 *   <li>soap tools and weapons: the chance to use no durability, and the extra reach of the mop's thrust;</li>
 *   <li>ranger class: ranged damage, critical chance, projectile speed, reload and draw speed, accuracy,
 *       penetration, ammunition efficiency, and the damage of special ammunition and charged shots, raised by
 *       ranger armour (read into {@code RangerStats} by {@code RangerAttributes}).</li>
 * </ul>
 *
 * <p>The attributes are added to every player by {@code PlayerEntityMixin}.
 */
public final class ModAttributes {

    private static final double DEFAULT_MINION_SLOTS = 1.0;
    private static final double MAX_MINION_SLOTS = 20.0;
    private static final double DEFAULT_SUMMON_DAMAGE = 1.0;
    private static final double MAX_SUMMON_DAMAGE = 10.0;

    /** How many minion slots a player has; each minion takes one. */
    public static final RegistryEntry<EntityAttribute> MINION_SLOTS = register("minion_slots",
            new ClampedEntityAttribute("attribute.name.bubblegun.minion_slots",
                    DEFAULT_MINION_SLOTS, 0.0, MAX_MINION_SLOTS).setTracked(true));

    /** Multiplier of the damage the player's minions deal. */
    public static final RegistryEntry<EntityAttribute> SUMMON_DAMAGE = register("summon_damage",
            new ClampedEntityAttribute("attribute.name.bubblegun.summon_damage",
                    DEFAULT_SUMMON_DAMAGE, 0.0, MAX_SUMMON_DAMAGE).setTracked(true));

    private static final double DEFAULT_MULTIPLIER = 1.0;
    private static final double MAX_MULTIPLIER = 5.0;
    private static final double MIN_MINION_MULTIPLIER = 0.1;

    /** Multiplier of how fast the player's minions move. */
    public static final RegistryEntry<EntityAttribute> MINION_SPEED = minionMultiplier("minion_speed");
    /** Multiplier of how often the player's minions attack. */
    public static final RegistryEntry<EntityAttribute> MINION_ATTACK_SPEED = minionMultiplier("minion_attack_speed");
    /** Multiplier of the health of the player's minions (minions that can be hurt). */
    public static final RegistryEntry<EntityAttribute> MINION_HEALTH = minionMultiplier("minion_health");
    /** Multiplier of how far around the player their minions look for enemies. */
    public static final RegistryEntry<EntityAttribute> MINION_RANGE = minionMultiplier("minion_range");
    /** Multiplier of the damage the player's minions deal with explosions and area attacks. */
    public static final RegistryEntry<EntityAttribute> MINION_AREA_DAMAGE = minionMultiplier("minion_area_damage");
    /** Multiplier of how fast hurt minions heal. */
    public static final RegistryEntry<EntityAttribute> MINION_REGENERATION = minionMultiplier("minion_regeneration");
    /** Multiplier of how quickly minions switch to a new target and come back to the player. */
    public static final RegistryEntry<EntityAttribute> MINION_RESPONSIVENESS =
            minionMultiplier("minion_responsiveness");
    private static final double MAX_BUBBLE_BONUS = 5.0;

    /** Multiplier of the largest bubble a bubble blower can blow (and of the time it takes to get there). */
    public static final RegistryEntry<EntityAttribute> BUBBLE_SIZE = register("bubble_size",
            new ClampedEntityAttribute("attribute.name.bubblegun.bubble_size",
                    DEFAULT_MULTIPLIER, 0.25, MAX_MULTIPLIER).setTracked(true));

    /** Multiplier of how long blown bubbles float before they pop. */
    public static final RegistryEntry<EntityAttribute> BUBBLE_LIFETIME = register("bubble_lifetime",
            new ClampedEntityAttribute("attribute.name.bubblegun.bubble_lifetime",
                    DEFAULT_MULTIPLIER, 0.25, MAX_MULTIPLIER).setTracked(true));

    /** Extra iridescence of blown bubbles and their pops: 0 is normal, every point adds colour and sparkle. */
    public static final RegistryEntry<EntityAttribute> BUBBLE_SHIMMER = register("bubble_shimmer",
            new ClampedEntityAttribute("attribute.name.bubblegun.bubble_shimmer",
                    0.0, 0.0, MAX_BUBBLE_BONUS).setTracked(true));

    /** How strongly blown bubbles follow the blower's crosshair; 0 leaves them to the wind. */
    public static final RegistryEntry<EntityAttribute> BUBBLE_STEERING = register("bubble_steering",
            new ClampedEntityAttribute("attribute.name.bubblegun.bubble_steering",
                    0.0, 0.0, MAX_BUBBLE_BONUS).setTracked(true));

    private static final double MAX_SOAP_SAVING = 0.9;
    private static final double MAX_THRUST_REACH = 6.0;

    /** Chance (0..0.9) that a soap tool or weapon uses no durability. */
    public static final RegistryEntry<EntityAttribute> SOAP_SAVING = register("soap_saving",
            new ClampedEntityAttribute("attribute.name.bubblegun.soap_saving",
                    0.0, 0.0, MAX_SOAP_SAVING).setTracked(true));

    /** Extra reach of the mop's thrust, in blocks. */
    public static final RegistryEntry<EntityAttribute> THRUST_REACH = register("thrust_reach",
            new ClampedEntityAttribute("attribute.name.bubblegun.thrust_reach",
                    0.0, 0.0, MAX_THRUST_REACH).setTracked(true));

    private static final double MAX_RANGER_MULTIPLIER = 10.0;
    private static final double MIN_RANGER_SPEED = 0.1;
    private static final double MAX_RANGER_SPEED = 5.0;
    private static final double DEFAULT_RANGED_CRIT = 0.04;
    private static final double MAX_PENETRATION = 20.0;
    private static final double MAX_AMMO_EFFICIENCY = 0.9;

    /** Ranger: multiplier of all ranged damage. */
    public static final RegistryEntry<EntityAttribute> RANGED_DAMAGE = ranger("ranged_damage",
            DEFAULT_MULTIPLIER, 0.0, MAX_RANGER_MULTIPLIER);
    /** Ranger: chance 0..1 that a shot is a critical hit (x1.75). */
    public static final RegistryEntry<EntityAttribute> RANGED_CRIT_CHANCE = ranger("ranged_crit_chance",
            DEFAULT_RANGED_CRIT, 0.0, 1.0);
    /** Ranger: multiplier of projectile speed. */
    public static final RegistryEntry<EntityAttribute> PROJECTILE_VELOCITY = ranger("projectile_velocity",
            DEFAULT_MULTIPLIER, 0.25, 4.0);
    /** Ranger: multiplier of reload speed (2 halves reload times). */
    public static final RegistryEntry<EntityAttribute> RELOAD_SPEED = ranger("reload_speed",
            DEFAULT_MULTIPLIER, MIN_RANGER_SPEED, MAX_RANGER_SPEED);
    /** Ranger: multiplier of bow draw and weapon charge speed. */
    public static final RegistryEntry<EntityAttribute> DRAW_SPEED = ranger("draw_speed",
            DEFAULT_MULTIPLIER, MIN_RANGER_SPEED, MAX_RANGER_SPEED);
    /** Ranger: divides the spread of shots. */
    public static final RegistryEntry<EntityAttribute> ACCURACY = ranger("accuracy",
            DEFAULT_MULTIPLIER, MIN_RANGER_SPEED, MAX_RANGER_MULTIPLIER);
    /** Ranger: extra creatures every projectile passes through. */
    public static final RegistryEntry<EntityAttribute> PROJECTILE_PENETRATION = ranger("projectile_penetration",
            0.0, 0.0, MAX_PENETRATION);
    /** Ranger: chance 0..0.9 that a shot spends no ammunition. */
    public static final RegistryEntry<EntityAttribute> AMMO_EFFICIENCY = ranger("ammo_efficiency",
            0.0, 0.0, MAX_AMMO_EFFICIENCY);
    /** Ranger: multiplier of the damage of shots fired with special bubble charges. */
    public static final RegistryEntry<EntityAttribute> SPECIAL_AMMO_DAMAGE = ranger("special_ammo_damage",
            DEFAULT_MULTIPLIER, 0.0, MAX_RANGER_MULTIPLIER);
    /** Ranger: multiplier of the damage of drawn and charged shots. */
    public static final RegistryEntry<EntityAttribute> CHARGED_SHOT_DAMAGE = ranger("charged_shot_damage",
            DEFAULT_MULTIPLIER, 0.0, MAX_RANGER_MULTIPLIER);

    private ModAttributes() {
    }

    private static RegistryEntry<EntityAttribute> ranger(String name, double base, double min, double max) {
        return register(name, new ClampedEntityAttribute("attribute.name.bubblegun." + name, base, min, max)
                .setTracked(true));
    }

    private static RegistryEntry<EntityAttribute> minionMultiplier(String name) {
        return register(name, new ClampedEntityAttribute("attribute.name.bubblegun." + name,
                DEFAULT_MULTIPLIER, MIN_MINION_MULTIPLIER, MAX_MULTIPLIER).setTracked(true));
    }

    private static RegistryEntry<EntityAttribute> register(String name, EntityAttribute attribute) {
        return Registry.registerReference(Registries.ATTRIBUTE, Identifier.of(BubbleGunMod.MOD_ID, name), attribute);
    }

    /**
     * Forces class loading so that the attributes are registered at a well-defined point. The player attribute
     * builder may load this class even earlier, during game bootstrap; registering then is fine as well.
     */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered summoner, bubble blower and ranger attributes");
    }
}
