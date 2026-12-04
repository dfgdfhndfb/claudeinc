package com.example.bubblegun;

import net.minecraft.entity.attribute.ClampedEntityAttribute;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

/**
 * Player attributes of the summoner class, Terraria style: how many minions a player can have at once and how
 * hard they hit. Summoner armour and accessories raise them with attribute modifiers; the values are synced
 * to the client so tooltips and the HUD can show them.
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

    private ModAttributes() {
    }

    private static RegistryEntry<EntityAttribute> register(String name, EntityAttribute attribute) {
        return Registry.registerReference(Registries.ATTRIBUTE, Identifier.of(BubbleGunMod.MOD_ID, name), attribute);
    }

    /**
     * Forces class loading so that the attributes are registered at a well-defined point. The player attribute
     * builder may load this class even earlier, during game bootstrap; registering then is fine as well.
     */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered summoner attributes");
    }
}
