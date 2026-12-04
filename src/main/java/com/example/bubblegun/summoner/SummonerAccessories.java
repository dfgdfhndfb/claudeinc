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
import net.minecraft.entity.attribute.EntityAttributeModifier.Operation;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The eight summoner accessories, worn in the accessory bag. Each makes a different trade with the owner's minion
 * attributes (slots, damage, speed, attack speed, health, healing, range, reactions); two also have an effect of
 * their own:
 *
 * <ul>
 *   <li>Conductor's Whistle: idle minions hurry back to their owner (checked by the minions through
 *       {@link #effectsOf}).</li>
 *   <li>Sacrificial Bubble: after a strong hit, a minion blows a shield bubble around its owner that takes a share
 *       of the next blow (see {@link #onPlayerDamaged}).</li>
 * </ul>
 */
public final class SummonerAccessories {

    /** +2 minion slots, +5% minion damage. */
    public static final Item BUBBLE_CROWN = register("bubble_crown", AccessoryRarity.RARE, Rarity.RARE, false,
            new Bonus(ModAttributes.MINION_SLOTS, 2.0, Operation.ADD_VALUE),
            new Bonus(ModAttributes.SUMMON_DAMAGE, 0.05, Operation.ADD_MULTIPLIED_BASE));
    /** Heavier minions: +15% damage, -10% speed. */
    public static final Item HEAVY_FOAM_PENDANT = register("heavy_foam_pendant", AccessoryRarity.EPIC,
            Rarity.EPIC, true,
            new Bonus(ModAttributes.SUMMON_DAMAGE, 0.15, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_SPEED, -0.1, Operation.ADD_MULTIPLIED_BASE));
    /** Quicker minions: +12% speed, +8% attack speed, -5% damage. */
    public static final Item SWIFT_SOAP_RING = register("swift_soap_ring", AccessoryRarity.RARE, Rarity.RARE, true,
            new Bonus(ModAttributes.MINION_SPEED, 0.12, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_ATTACK_SPEED, 0.08, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.SUMMON_DAMAGE, -0.05, Operation.ADD_MULTIPLIED_BASE));
    /** +20% damage of minion blasts and area attacks, -10% minion health. */
    public static final Item VOLATILE_BUBBLE_CORE = register("volatile_bubble_core", AccessoryRarity.EPIC,
            Rarity.EPIC, true,
            new Bonus(ModAttributes.MINION_AREA_DAMAGE, 0.2, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_HEALTH, -0.1, Operation.ADD_MULTIPLIED_BASE));
    /** Sturdier minions: +25% health, +10% healing, -5% attack speed. */
    public static final Item PEARL_OF_LOYALTY = register("pearl_of_loyalty", AccessoryRarity.EPIC, Rarity.EPIC,
            true,
            new Bonus(ModAttributes.MINION_HEALTH, 0.25, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_REGENERATION, 0.1, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_ATTACK_SPEED, -0.05, Operation.ADD_MULTIPLIED_BASE));
    /** +15% detection range, +10% reactions, and idle minions hurry back to their owner. */
    public static final Item CONDUCTORS_WHISTLE = register("conductors_whistle", AccessoryRarity.LEGENDARY,
            Rarity.EPIC, false,
            new Bonus(ModAttributes.MINION_RANGE, 0.15, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_RESPONSIVENESS, 0.1, Operation.ADD_MULTIPLIED_BASE));
    /** After a strong hit, a minion shields its owner from a share of the next blow. */
    public static final Item SACRIFICIAL_BUBBLE = register("sacrificial_bubble", AccessoryRarity.LEGENDARY,
            Rarity.EPIC, true);
    /** A bigger army of slightly slower minions: +3 slots, +8% damage, -7% speed, -5% attack speed. */
    public static final Item OVERLOADED_SOAP_BATTERY = register("overloaded_soap_battery", AccessoryRarity.MYTHIC,
            Rarity.EPIC, true,
            new Bonus(ModAttributes.MINION_SLOTS, 3.0, Operation.ADD_VALUE),
            new Bonus(ModAttributes.SUMMON_DAMAGE, 0.08, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_SPEED, -0.07, Operation.ADD_MULTIPLIED_BASE),
            new Bonus(ModAttributes.MINION_ATTACK_SPEED, -0.05, Operation.ADD_MULTIPLIED_BASE));

    /** The accessories, for the creative tab. */
    public static final List<Item> ALL = List.of(BUBBLE_CROWN, HEAVY_FOAM_PENDANT, SWIFT_SOAP_RING,
            VOLATILE_BUBBLE_CORE, PEARL_OF_LOYALTY, CONDUCTORS_WHISTLE, SACRIFICIAL_BUBBLE, OVERLOADED_SOAP_BATTERY);

    /** Ticks before the Sacrificial Bubble can shield its owner again. */
    public static final int SHIELD_COOLDOWN_TICKS = 900;
    /** Share of the next blow the shield takes. */
    public static final float SHIELD_ABSORB = 0.2f;
    /** A hit is strong if it deals at least this much... */
    private static final float STRONG_HIT_DAMAGE = 6.0f;
    /** ...or at least this share of the player's max health, whichever is lower. */
    private static final float STRONG_HIT_SHARE = 0.25f;
    private static final int SHIELD_RING_POINTS = 24;
    /** Game time from which each player's Sacrificial Bubble works again. */
    private static final Map<UUID, Long> SHIELD_READY_AT = new HashMap<>();
    /** Players with a shield bubble waiting for the next blow. */
    private static final Set<UUID> SHIELDED = new HashSet<>();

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
    public record MinionEffects(boolean fastReturn) {

        /** No accessory effects. */
        public static final MinionEffects NONE = new MinionEffects(false);
    }

    /** Which minion-changing accessory effects the player has on. */
    public static MinionEffects effectsOf(PlayerEntity player) {
        List<Item> worn = AccessoryEffects.worn(player).stream().map(ItemStack::getItem).toList();
        return worn.isEmpty() ? MinionEffects.NONE : new MinionEffects(worn.contains(CONDUCTORS_WHISTLE));
    }

    /** Registers the items (via class loading). Call once during mod initialization. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered {} summoner accessories", ALL.size());
    }

    /**
     * The Sacrificial Bubble, called with every blow a player takes (on the server): a waiting shield takes
     * {@link #SHIELD_ABSORB} of the blow and pops; a strong blow makes the nearest minion blow a new shield, if
     * the accessory is worn and ready.
     *
     * @return the damage the player actually takes
     */
    public static float onPlayerDamaged(PlayerEntity player, DamageSource source, float amount) {
        if (!(player.getWorld() instanceof ServerWorld world) || amount <= 0.0f || player.isInvulnerableTo(source)) {
            return amount;
        }
        UUID id = player.getUuid();
        float taken = amount;
        if (SHIELDED.remove(id)) {
            taken = amount * (1.0f - SHIELD_ABSORB);
            world.spawnParticles(ParticleTypes.BUBBLE_POP, player.getX(), player.getBodyY(0.5), player.getZ(), 20,
                    0.6, 0.8, 0.6, 0.05);
            world.playSound(null, player.getX(), player.getY(), player.getZ(), SummonerSounds.SACRIFICIAL_BUBBLE_POP,
                    SoundCategory.PLAYERS, 1.0f, 1.0f);
        }
        boolean strong = amount >= Math.min(STRONG_HIT_DAMAGE, player.getMaxHealth() * STRONG_HIT_SHARE);
        long now = world.getTime();
        if (strong && now >= SHIELD_READY_AT.getOrDefault(id, Long.MIN_VALUE)
                && AccessoryEffects.isWorn(player, SACRIFICIAL_BUBBLE)) {
            Optional<MinionEntity> guard = MinionSummoning.minionsOf(world, player).stream()
                    .min(Comparator.comparingDouble(minion -> minion.squaredDistanceTo(player)));
            guard.ifPresent(minion -> raiseShield(world, player, minion, now));
        }
        return taken;
    }

    /** The minion blows a shield bubble around its owner: a stream of bubbles to the player and a ring around. */
    private static void raiseShield(ServerWorld world, PlayerEntity player, MinionEntity minion, long now) {
        SHIELDED.add(player.getUuid());
        SHIELD_READY_AT.put(player.getUuid(), now + SHIELD_COOLDOWN_TICKS);
        Vec3d from = minion.getPos().add(0.0, minion.getHeight() / 2, 0.0);
        Vec3d to = player.getPos().add(0.0, player.getHeight() / 2, 0.0);
        int steps = Math.max(2, MathHelper.ceil(from.distanceTo(to) * 3.0));
        for (int i = 0; i <= steps; i++) {
            Vec3d at = from.lerp(to, i / (double) steps);
            world.spawnParticles(ModParticles.SOAP_BUBBLE, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
        for (int i = 0; i < SHIELD_RING_POINTS; i++) {
            double angle = i * Math.PI * 2.0 / SHIELD_RING_POINTS;
            world.spawnParticles(ModParticles.SOAP_BUBBLE, player.getX() + Math.cos(angle) * 0.9,
                    player.getBodyY(0.5), player.getZ() + Math.sin(angle) * 0.9, 1, 0.0, 0.3, 0.0, 0.0);
        }
        world.playSound(null, player.getX(), player.getY(), player.getZ(), SummonerSounds.SACRIFICIAL_BUBBLE_SAVE,
                SoundCategory.PLAYERS, 0.9f, 1.2f);
        player.sendMessage(Text.translatable("message.bubblegun.sacrificial_bubble", minion.getDisplayName())
                .formatted(Formatting.LIGHT_PURPLE), true);
    }
}
