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
 *       circling and popping, glow; it grows stronger and denser with every minion out. The Sentinel and the
 *       Primordial also hold a field round the chest ({@code field_<set>}): a fortress of hexagonal cells, or a
 *       glassy outer field round a storm of plasma and a blinding core;</li>
 *   <li>the orb on any summoner helm breathes out tiny bubbles ({@code helm_orb});</li>
 *   <li>from the Overload on, the chest's reactor is a singularity bending the light round it
 *       ({@code singularity}); the Overload's back vents jet plasma ({@code plasma_vent});</li>
 *   <li>from the Sentinel on, a few of the crystals growing from the plates let out a bubble now and then
 *       ({@code inclusion_bubbles});</li>
 *   <li>struck in a full set, a shield of soap film flashes round the wearer, rippling out from the side the blow
 *       came from ({@code shield}; with hexagonal cells, {@code shield_fortress}, on the two best sets);</li>
 *   <li>summoning bursts bubbles from the chest's core with a kick of the field of view and a flash of the
 *       screen's edges, stronger on better sets ({@code summon}), and the armour plays its summon animation.</li>
 * </ul>
 * In first person the wearer's own aura keeps its bubbles but not its haze, and nothing that hangs on a bone of
 * their own armour shows (the camera would be inside it). Invisible and spectating players show nothing.
 * Effects follow the bones of the armour as it is drawn ({@link SummonerArmorGeo}); everything goes through
 * BubbleFX, so its quality presets, switches and shader-pack stand-ins apply.
 */
@Environment(EnvType.CLIENT)
public final class SummonerArmorFx {

    private static final Identifier HELM_ORB = fx("helm_orb");
    private static final Identifier INCLUSION_BUBBLES = fx("inclusion_bubbles");
    private static final Identifier SINGULARITY = fx("singularity");
    private static final Identifier PLASMA_VENT = fx("plasma_vent");
    private static final Identifier SHIELD = fx("shield");
    private static final Identifier SHIELD_FORTRESS = fx("shield_fortress");
    private static final Identifier SUMMON = fx("summon");
    private static final Map<SummonerArmorTier, Identifier> AURAS = new EnumMap<>(SummonerArmorTier.class);
    private static final Map<SummonerArmorTier, Identifier> FIELDS = new EnumMap<>(SummonerArmorTier.class);
    /** Each set's accent colour (its channels, eyes and membranes), 0xAARRGGBB. */
    private static final Map<SummonerArmorTier, Integer> ACCENTS = new EnumMap<>(SummonerArmorTier.class);
    /** The crystals that let out bubbles, by the piece they grow on. */
    private static final Map<EquipmentSlot, String> VENTS = Map.of(EquipmentSlot.HEAD, "inclusion_helmet_0",
            EquipmentSlot.CHEST, "inclusion_chest_0", EquipmentSlot.LEGS, "inclusion_legs_0",
            EquipmentSlot.FEET, "inclusion_boots_0");
    /** The Overload's plasma vents on its back. */
    private static final String[] PLASMA_VENTS = {"vent_l", "vent_r"};
    /** From this set on (rank), inclusions let out bubbles. */
    private static final int VENT_RANK = 3;
    /** From this set on (rank), the chest's reactor is a singularity. */
    private static final int SINGULARITY_RANK = 2;
    /** From this set on (rank), the shield has hexagonal cells. */
    private static final int FORTRESS_RANK = 3;
    /** How much stronger and denser the aura gets per minion out, and the most minions that count. */
    private static final float PER_MINION = 0.12f;
    private static final int MAX_MINIONS_COUNTED = 8;
    /** Summons are new minions this close to their owner, blocks. */
    private static final double SUMMON_RANGE = 4.0;
    /** After joining a world, minions loading in are old ones, not summons, for this many ticks. */
    private static final int JOIN_GRACE_TICKS = 60;

    static {
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            AURAS.put(tier, fx("aura_" + tier.id()));
        }
        FIELDS.put(SummonerArmorTier.RAINBOW, fx("field_rainbow"));
        FIELDS.put(SummonerArmorTier.BUBBLE_KING, fx("field_bubble_king"));
        ACCENTS.put(SummonerArmorTier.FOAM, 0xFF46D6FF);
        ACCENTS.put(SummonerArmorTier.JELLY, 0xFFA668FF);
        ACCENTS.put(SummonerArmorTier.PEARL, 0xFFFF48BE);
        ACCENTS.put(SummonerArmorTier.RAINBOW, 0xFF6E8EFF);
        ACCENTS.put(SummonerArmorTier.BUBBLE_KING, 0xFFEC70FF);
    }

    /** One effect hung on a player, on one of their armour's bones or (bone null) on the player. */
    private record Attachment(Identifier effect, @Nullable String bone) {
    }

    /** What each player had going at the last tick. */
    private static final class Worn {
        private final Map<Attachment, FxParams> attached = new HashMap<>();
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
        SummonerArmorTier set = shown ? SummonerArmorGeo.fullSet(player) : null;
        if (player.age % 20 == 0) {
            worn.minions = Math.min(MAX_MINIONS_COUNTED, SummonerArmorGeo.minions(player));
        }
        Map<Attachment, FxParams> wanted = shown ? wanted(player, set, firstPerson, worn.minions) : Map.of();
        FxEngine engine = FxEngine.get();
        for (Attachment old : worn.attached.keySet()) {
            if (!wanted.containsKey(old)) {
                engine.detach(player, old.effect(), old.bone());
            }
        }
        worn.attached.clear();
        for (Map.Entry<Attachment, FxParams> entry : wanted.entrySet()) {
            Attachment attachment = entry.getKey();
            FxInstance instance = engine.attach(player, attachment.effect(), entry.getValue(), attachment.bone());
            if (instance != null && !instance.params().equals(entry.getValue())) {
                instance.setParams(entry.getValue());
            }
            worn.attached.put(attachment, entry.getValue());
        }
        // The shield, when struck in a full set.
        int hurt = player.hurtTime;
        if (set != null && hurt > worn.lastHurtTime && !firstPerson) {
            float angle = (player.getDamageTiltYaw() + player.getYaw()) * MathHelper.RADIANS_PER_DEGREE;
            FxParams params = FxParams.DEFAULT.withTint(ACCENTS.get(set))
                    .withStrength(0.6f + 0.1f * set.ordinal())
                    .withDirection(MathHelper.cos(angle), 0.15f, MathHelper.sin(angle));
            Identifier shield = set.ordinal() >= FORTRESS_RANK ? SHIELD_FORTRESS : SHIELD;
            engine.detach(player, shield, "shield_anchor");
            engine.attach(player, shield, params, "shield_anchor");
        }
        worn.lastHurtTime = hurt;
    }

    /** The lasting effects a shown player should have going now, with their settings. */
    private static Map<Attachment, FxParams> wanted(PlayerEntity player, @Nullable SummonerArmorTier set,
                                                   boolean firstPerson, int minions) {
        Map<Attachment, FxParams> wanted = new HashMap<>();
        if (set != null) {
            float boost = 1.0f + PER_MINION * minions;
            wanted.put(new Attachment(AURAS.get(set), null), FxParams.DEFAULT.withDensity(boost)
                    .withStrength(firstPerson ? 0.0f : boost));
            Identifier field = FIELDS.get(set);
            if (field != null && !firstPerson) {
                wanted.put(new Attachment(field, "shield_anchor"), FxParams.DEFAULT.withTint(ACCENTS.get(set))
                        .withDensity(boost));
            }
        }
        if (firstPerson) {
            return wanted;
        }
        SummonerArmorItem helmet = piece(player.getEquippedStack(EquipmentSlot.HEAD));
        if (helmet != null) {
            wanted.put(new Attachment(HELM_ORB, "bubble"), FxParams.DEFAULT.withTint(ACCENTS.get(helmet.getTier())));
        }
        SummonerArmorItem chest = piece(player.getEquippedStack(EquipmentSlot.CHEST));
        if (chest != null && chest.getTier().ordinal() >= SINGULARITY_RANK) {
            int accent = ACCENTS.get(chest.getTier());
            wanted.put(new Attachment(SINGULARITY, "orb_core"), FxParams.DEFAULT.withTint(accent));
            if (chest.getTier() == SummonerArmorTier.PEARL) {
                for (String vent : PLASMA_VENTS) {
                    wanted.put(new Attachment(PLASMA_VENT, vent), FxParams.DEFAULT.withTint(accent));
                }
            }
        }
        for (Map.Entry<EquipmentSlot, String> vent : VENTS.entrySet()) {
            SummonerArmorItem piece = piece(player.getEquippedStack(vent.getKey()));
            if (piece != null && piece.getTier().ordinal() >= VENT_RANK) {
                wanted.put(new Attachment(INCLUSION_BUBBLES, vent.getValue()),
                        FxParams.DEFAULT.withTint(ACCENTS.get(piece.getTier())));
            }
        }
        return wanted;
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
        int rank = chest.getTier().ordinal();
        FxParams params = FxParams.DEFAULT.withTint(ACCENTS.get(chest.getTier()))
                .withDensity(1.0f + 0.2f * rank)
                .withStrength(0.5f + 0.125f * rank);
        FxEngine engine = FxEngine.get();
        engine.detach(owner, SUMMON, "chest_vent");
        engine.attach(owner, SUMMON, params, "chest_vent");
    }

    private static void stopAll(PlayerEntity player, Worn worn) {
        FxEngine engine = FxEngine.get();
        for (Attachment attachment : worn.attached.keySet()) {
            engine.detach(player, attachment.effect(), attachment.bone());
        }
        worn.attached.clear();
        SUMMONS.remove(player.getId());
    }

    private static @Nullable SummonerArmorItem piece(ItemStack stack) {
        return stack.getItem() instanceof SummonerArmorItem armor ? armor : null;
    }
}
