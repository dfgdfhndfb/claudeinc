package com.example.bubblegun.client.armor;

import com.example.bubblegun.armor.SummonerArmorItem;
import com.example.bubblegun.armor.SummonerArmorTier;
import com.example.bubblegun.client.fx.FxInstance;
import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The summoner sets' effects on every player in sight, all described in {@code assets/bubblegun/fx/summoner/}:
 * <ul>
 *   <li>a full set wears its aura ({@code aura_<set>}, in the set's own colours): haze round the body, bubbles
 *       circling and popping, glow; it grows stronger and denser with every minion out;</li>
 *   <li>any summoner helmet has tiny bubbles drifting up inside its great bubble ({@code hat_bubbles});</li>
 *   <li>from the fourth set on, a few of the crystals growing from the plates let out a bubble now and then
 *       ({@code inclusion_bubbles});</li>
 *   <li>struck in a full set, a shield of soap film flashes round the wearer, rippling out from the side the blow
 *       came from ({@code shield});</li>
 *   <li>summoning bursts bubbles from the chest's core with a little kick of the field of view
 *       ({@code summon}), and the armour plays its summon animation.</li>
 * </ul>
 * In first person the wearer's own aura keeps its bubbles but not its haze, and their shield does not show (the
 * camera would be inside it). Invisible and spectating players show nothing. Effects follow the bones of the
 * armour as it is drawn ({@link SummonerArmorGeo}); everything goes through BubbleFX, so its quality presets,
 * switches and shader-pack stand-ins apply.
 */
@Environment(EnvType.CLIENT)
public final class SummonerArmorFx {

    private static final Identifier HAT_BUBBLES = fx("hat_bubbles");
    private static final Identifier INCLUSION_BUBBLES = fx("inclusion_bubbles");
    private static final Identifier SHIELD = fx("shield");
    private static final Identifier SUMMON = fx("summon");
    private static final Map<SummonerArmorTier, Identifier> AURAS = new EnumMap<>(SummonerArmorTier.class);
    /** Each set's accent colour (its channels and crystals), 0xAARRGGBB. */
    private static final Map<SummonerArmorTier, Integer> ACCENTS = new EnumMap<>(SummonerArmorTier.class);
    /** The crystals that let out bubbles, by the piece they grow on. */
    private static final Map<EquipmentSlot, String> VENTS = Map.of(EquipmentSlot.HEAD, "inclusion_helmet_0",
            EquipmentSlot.CHEST, "inclusion_chest_0", EquipmentSlot.LEGS, "inclusion_legs_0",
            EquipmentSlot.FEET, "inclusion_boots_0");
    /** From this set on (rank), inclusions let out bubbles. */
    private static final int VENT_RANK = 3;
    /** How much stronger and denser the aura gets per minion out, and the most minions that count. */
    private static final float PER_MINION = 0.12f;
    private static final int MAX_MINIONS_COUNTED = 8;
    /** Summons are new minions this close to their owner, blocks. */
    private static final double SUMMON_RANGE = 4.0;
    /** After joining a world, minions loading in are old ones, not summons, for this many ticks. */
    private static final int JOIN_GRACE_TICKS = 60;

    static {
        AURAS.put(SummonerArmorTier.FOAM, fx("aura_foam"));
        AURAS.put(SummonerArmorTier.JELLY, fx("aura_jelly"));
        AURAS.put(SummonerArmorTier.PEARL, fx("aura_pearl"));
        AURAS.put(SummonerArmorTier.RAINBOW, fx("aura_rainbow"));
        AURAS.put(SummonerArmorTier.BUBBLE_KING, fx("aura_bubble_king"));
        ACCENTS.put(SummonerArmorTier.FOAM, 0xFF78C0E8);
        ACCENTS.put(SummonerArmorTier.JELLY, 0xFF40D696);
        ACCENTS.put(SummonerArmorTier.PEARL, 0xFF60BEF6);
        ACCENTS.put(SummonerArmorTier.RAINBOW, 0xFFE276EE);
        ACCENTS.put(SummonerArmorTier.BUBBLE_KING, 0xFFFFB648);
    }

    /** What each player had going at the last tick. */
    private static final class Worn {
        private @Nullable Identifier aura;
        private @Nullable Identifier hat;
        private final Set<EquipmentSlot> vents = new HashSet<>();
        private int lastHurtTime;
        private int minions;
    }

    private static final Map<PlayerEntity, Worn> WORN = new HashMap<>();
    /** The tick each player last summoned, by entity id. */
    private static final Map<Integer, Long> SUMMONS = new HashMap<>();
    private static @Nullable ClientWorld world;
    private static long joinedAt;
    private static long ticks;

    private SummonerArmorFx() {
    }

    private static Identifier fx(String name) {
        return Identifier.of("bubblegun", "summoner/" + name);
    }

    /** Watches players and summons. Call once from the client entrypoint. */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SummonerArmorFx::tick);
        ClientEntityEvents.ENTITY_LOAD.register((entity, loadedIn) -> {
            if (entity instanceof MinionEntity minion) {
                summoned(minion);
            }
        });
    }

    /** The tick the creature last summoned (client ticks), or -1 if it has not. */
    public static long lastSummon(LivingEntity wearer) {
        Long tick = SUMMONS.get(wearer.getId());
        return tick == null ? -1L : tick;
    }

    private static void tick(MinecraftClient client) {
        if (client.world != world) {
            world = client.world;
            WORN.clear();
            SUMMONS.clear();
            joinedAt = ticks;
        }
        if (world == null || client.isPaused()) {
            return;
        }
        ticks++;
        Set<PlayerEntity> present = new HashSet<>();
        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            present.add(player);
            update(client, player, WORN.computeIfAbsent(player, ignored -> new Worn()));
        }
        WORN.entrySet().removeIf(entry -> {
            if (present.contains(entry.getKey())) {
                return false;
            }
            stopAll(entry.getKey(), entry.getValue());
            return true;
        });
    }

    private static void update(MinecraftClient client, PlayerEntity player, Worn worn) {
        boolean shown = !player.isInvisible() && !player.isSpectator() && VisualConfig.get().auras();
        boolean firstPerson = player == client.player && client.options.getPerspective().isFirstPerson();
        FxEngine engine = FxEngine.get();
        SummonerArmorTier set = shown ? SummonerArmorGeo.fullSet(player) : null;
        if (player.age % 20 == 0) {
            worn.minions = Math.min(MAX_MINIONS_COUNTED, SummonerArmorGeo.minions(player));
        }
        // The aura.
        Identifier aura = set == null ? null : AURAS.get(set);
        if (worn.aura != null && !worn.aura.equals(aura)) {
            engine.detach(player, worn.aura);
        }
        worn.aura = aura;
        if (aura != null) {
            float boost = 1.0f + PER_MINION * worn.minions;
            FxParams params = FxParams.DEFAULT.withDensity(boost)
                    .withStrength(firstPerson ? 0.0f : boost);
            FxInstance instance = engine.attach(player, aura, params);
            if (instance != null && !instance.params().equals(params)) {
                instance.setParams(params);
            }
        }
        // Bubbles inside the hat's bubble.
        SummonerArmorItem helmet = shown ? piece(player.getEquippedStack(EquipmentSlot.HEAD)) : null;
        Identifier hat = helmet == null || firstPerson ? null : HAT_BUBBLES;
        if (worn.hat != null && hat == null) {
            engine.detach(player, worn.hat, "bubble");
        }
        worn.hat = hat;
        if (hat != null) {
            engine.attach(player, hat, FxParams.DEFAULT.withTint(ACCENTS.get(helmet.getTier())), "bubble");
        }
        // Crystals letting out bubbles.
        for (Map.Entry<EquipmentSlot, String> vent : VENTS.entrySet()) {
            SummonerArmorItem piece = shown ? piece(player.getEquippedStack(vent.getKey())) : null;
            boolean on = piece != null && piece.getTier().ordinal() >= VENT_RANK && !firstPerson;
            if (on) {
                engine.attach(player, INCLUSION_BUBBLES, FxParams.DEFAULT.withTint(ACCENTS.get(piece.getTier())),
                        vent.getValue());
                worn.vents.add(vent.getKey());
            } else if (worn.vents.remove(vent.getKey())) {
                engine.detach(player, INCLUSION_BUBBLES, vent.getValue());
            }
        }
        // The shield, when struck in a full set.
        int hurt = player.hurtTime;
        if (set != null && hurt > worn.lastHurtTime && !firstPerson) {
            float angle = (player.getDamageTiltYaw() + player.getYaw()) * MathHelper.RADIANS_PER_DEGREE;
            FxParams params = FxParams.DEFAULT.withTint(ACCENTS.get(set))
                    .withStrength(0.6f + 0.1f * set.ordinal())
                    .withDirection(MathHelper.cos(angle), 0.15f, MathHelper.sin(angle));
            engine.detach(player, SHIELD, "shield_anchor");
            engine.attach(player, SHIELD, params, "shield_anchor");
        }
        worn.lastHurtTime = hurt;
    }

    /** A minion appeared: if it is a fresh summon beside a summoner in their armour, the summon burst plays. */
    private static void summoned(MinionEntity minion) {
        if (ticks - joinedAt < JOIN_GRACE_TICKS) {
            return;
        }
        PlayerEntity owner = minion.getOwner();
        if (owner == null || owner.squaredDistanceTo(minion) > SUMMON_RANGE * SUMMON_RANGE || owner.isInvisible()) {
            return;
        }
        SummonerArmorItem chest = piece(owner.getEquippedStack(EquipmentSlot.CHEST));
        if (chest == null) {
            return;
        }
        SUMMONS.put(owner.getId(), ticks);
        FxParams params = FxParams.DEFAULT.withTint(ACCENTS.get(chest.getTier()))
                .withDensity(1.0f + 0.2f * chest.getTier().ordinal());
        FxEngine engine = FxEngine.get();
        engine.detach(owner, SUMMON, "chest_vent");
        engine.attach(owner, SUMMON, params, "chest_vent");
    }

    private static void stopAll(PlayerEntity player, Worn worn) {
        FxEngine engine = FxEngine.get();
        if (worn.aura != null) {
            engine.detach(player, worn.aura);
        }
        if (worn.hat != null) {
            engine.detach(player, worn.hat, "bubble");
        }
        for (EquipmentSlot slot : worn.vents) {
            engine.detach(player, INCLUSION_BUBBLES, VENTS.get(slot));
        }
        SUMMONS.remove(player.getId());
    }

    private static @Nullable SummonerArmorItem piece(ItemStack stack) {
        return stack.getItem() instanceof SummonerArmorItem armor ? armor : null;
    }
}
