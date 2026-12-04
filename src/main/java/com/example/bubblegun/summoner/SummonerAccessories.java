package com.example.bubblegun.summoner;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.ModParticles;
import com.example.bubblegun.accessory.AccessoryEffects;
import com.example.bubblegun.accessory.AccessoryRarity;
import com.example.bubblegun.accessory.ModAccessories;
import com.example.bubblegun.accessory.ModAccessories.Bonus;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionSummoning;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier.Operation;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The eight summoner accessories, worn in the accessory bag. Most change the owner's minion attributes (more
 * slots, sturdier, faster, further-reaching or harder-hitting minions, several at a price); four also have an
 * effect of their own, which the minions check through {@link #effectsOf}:
 *
 * <ul>
 *   <li>Volatile Bubble Core: a minion that dies bursts, hurting enemies around it.</li>
 *   <li>Pearl of Loyalty: minions near their owner take less damage.</li>
 *   <li>Overloaded Soap Battery: minions slowly lose health, down to a floor.</li>
 *   <li>Sacrificial Bubble: a fatal blow pops the owner's sturdiest minion instead (handled here).</li>
 * </ul>
 */
public final class SummonerAccessories {

    /** +1 minion slot. */
    public static final Item BUBBLE_CROWN = register("bubble_crown", AccessoryRarity.RARE, Rarity.RARE, false,
            new Bonus(ModAttributes.MINION_SLOTS, 1.0, Operation.ADD_VALUE));
    /** Much sturdier minions, a little slower. */
    public static final Item HEAVY_FOAM_PENDANT = register("heavy_foam_pendant", AccessoryRarity.UNCOMMON,
            Rarity.UNCOMMON, true,
            new Bonus(ModAttributes.MINION_HEALTH, 0.4, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_SPEED, -0.15, Operation.ADD_MULTIPLIED_BASE));
    /** Faster minions that attack faster, a little frailer. */
    public static final Item SWIFT_SOAP_RING = register("swift_soap_ring", AccessoryRarity.UNCOMMON,
            Rarity.UNCOMMON, true,
            new Bonus(ModAttributes.MINION_SPEED, 0.25, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_ATTACK_SPEED, 0.15, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_HEALTH, -0.1, Operation.ADD_MULTIPLIED_BASE));
    /** Stronger area attacks and minions that burst when they die; frailer minions. */
    public static final Item VOLATILE_BUBBLE_CORE = register("volatile_bubble_core", AccessoryRarity.EPIC,
            Rarity.EPIC, true,
            new Bonus(ModAttributes.MINION_AREA_DAMAGE, 0.35, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_HEALTH, -0.15, Operation.ADD_MULTIPLIED_BASE));
    /** Faster healing, quicker reactions, and minions near their owner take less damage. */
    public static final Item PEARL_OF_LOYALTY = register("pearl_of_loyalty", AccessoryRarity.RARE, Rarity.RARE,
            false,
            new Bonus(ModAttributes.MINION_REGENERATION, 1.0, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_RESPONSIVENESS, 0.3, Operation.ADD_MULTIPLIED_BASE));
    /** Minions reach further, react much faster and attack a little faster. */
    public static final Item CONDUCTORS_WHISTLE = register("conductors_whistle", AccessoryRarity.RARE,
            Rarity.RARE, false,
            new Bonus(ModAttributes.MINION_RANGE, 0.3, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_RESPONSIVENESS, 0.5, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_ATTACK_SPEED, 0.1, Operation.ADD_MULTIPLIED_BASE));
    /** A fatal blow pops the sturdiest minion instead; then it needs time to form again. */
    public static final Item SACRIFICIAL_BUBBLE = register("sacrificial_bubble", AccessoryRarity.EPIC, Rarity.EPIC,
            true);
    /** Much harder and faster minions that slowly burn out and hardly heal. */
    public static final Item OVERLOADED_SOAP_BATTERY = register("overloaded_soap_battery",
            AccessoryRarity.LEGENDARY, Rarity.EPIC, true,
            new Bonus(ModAttributes.SUMMON_DAMAGE, 0.3, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_ATTACK_SPEED, 0.25, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_REGENERATION, -0.9, Operation.ADD_MULTIPLIED_BASE));

    /** The accessories, for the creative tab. */
    public static final List<Item> ALL = List.of(BUBBLE_CROWN, HEAVY_FOAM_PENDANT, SWIFT_SOAP_RING,
            VOLATILE_BUBBLE_CORE, PEARL_OF_LOYALTY, CONDUCTORS_WHISTLE, SACRIFICIAL_BUBBLE, OVERLOADED_SOAP_BATTERY);

    /** Ticks the Sacrificial Bubble needs to form again after saving its owner. */
    public static final int SACRIFICE_COOLDOWN_TICKS = 2400;
    private static final float SACRIFICE_HEALTH = 6.0f;
    private static final int SACRIFICE_RESISTANCE_TICKS = 60;
    private static final int SACRIFICE_ABSORPTION_TICKS = 200;
    /** Game time from which each player's Sacrificial Bubble works again. */
    private static final Map<UUID, Long> SACRIFICE_READY_AT = new HashMap<>();

    private SummonerAccessories() {
    }

    private static Item register(String name, AccessoryRarity accessoryRarity, Rarity rarity, boolean hasDrawback,
                                 Bonus... bonuses) {
        Item item = new SummonerAccessoryItem(
                ModAccessories.accessorySettings("summoner_accessory/" + name, accessoryRarity, rarity, bonuses),
                hasDrawback);
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, name), item);
    }

    /** The accessory effects that change how a player's minions behave. */
    public record MinionEffects(boolean volatileCore, boolean loyalty, boolean overloaded) {

        /** No accessory effects. */
        public static final MinionEffects NONE = new MinionEffects(false, false, false);
    }

    /** Which minion-changing accessory effects the player has on. */
    public static MinionEffects effectsOf(PlayerEntity player) {
        List<Item> worn = AccessoryEffects.worn(player).stream().map(ItemStack::getItem).toList();
        if (worn.isEmpty()) {
            return MinionEffects.NONE;
        }
        return new MinionEffects(worn.contains(VOLATILE_BUBBLE_CORE), worn.contains(PEARL_OF_LOYALTY),
                worn.contains(OVERLOADED_SOAP_BATTERY));
    }

    /** Registers the items (via class loading) and the Sacrificial Bubble. Call once during mod initialization. */
    public static void initialize() {
        ServerLivingEntityEvents.ALLOW_DEATH.register(SummonerAccessories::allowDeath);
    }

    /** The Sacrificial Bubble: returns {@code false} (the player lives) if a minion was sacrificed. */
    private static boolean allowDeath(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity instanceof ServerPlayerEntity player) || !(player.getWorld() instanceof ServerWorld world)
                || !AccessoryEffects.isWorn(player, SACRIFICIAL_BUBBLE)) {
            return true;
        }
        long now = world.getTime();
        if (now < SACRIFICE_READY_AT.getOrDefault(player.getUuid(), Long.MIN_VALUE)) {
            return true;
        }
        Optional<MinionEntity> sacrifice = MinionSummoning.minionsOf(world, player).stream()
                .max(Comparator.comparingDouble(SummonerAccessories::sturdiness));
        if (sacrifice.isEmpty()) {
            return true;
        }
        MinionEntity minion = sacrifice.get();
        world.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, minion.getX(), minion.getBodyY(0.5), minion.getZ(), 20,
                0.3, 0.3, 0.3, 0.3);
        minion.pop();
        SACRIFICE_READY_AT.put(player.getUuid(), now + SACRIFICE_COOLDOWN_TICKS);
        player.setHealth(SACRIFICE_HEALTH);
        player.clearStatusEffects();
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, SACRIFICE_RESISTANCE_TICKS, 1));
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, SACRIFICE_ABSORPTION_TICKS, 1));
        world.spawnParticles(ModParticles.SOAP_BUBBLE, player.getX(), player.getBodyY(0.5), player.getZ(), 40,
                0.5, 0.8, 0.5, 0.2);
        world.playSound(null, player.getX(), player.getY(), player.getZ(), SummonerSounds.SACRIFICIAL_BUBBLE_SAVE,
                SoundCategory.PLAYERS, 1.0f, 1.0f);
        player.sendMessage(Text.translatable("message.bubblegun.sacrificial_bubble", minion.getDisplayName())
                .formatted(Formatting.LIGHT_PURPLE), true);
        return false;
    }

    /** How much a minion is worth to sacrifice: the sturdiest goes (slots first, then health). */
    private static double sturdiness(MinionEntity minion) {
        return minion.slotCost() * 1000.0 + minion.getMaxHealth();
    }
}
