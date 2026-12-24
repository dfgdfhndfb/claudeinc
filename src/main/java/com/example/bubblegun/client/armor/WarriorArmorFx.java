package com.example.bubblegun.client.armor;

import com.example.bubblegun.armor.WarriorArmorItem;
import com.example.bubblegun.armor.WarriorArmorTier;
import com.example.bubblegun.client.fx.FxInstance;
import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EquipmentSlot;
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
 * The warrior sets' effects on every player in sight, all described in {@code assets/bubblegun/fx/warrior/}:
 * <ul>
 *   <li>a full set wears its aura ({@code aura_<set>}, in the set's own colours): haze round the body, bubbles
 *       circling and popping, glow, richer on every better set. The Sentinel and the
 *       Primordial also hold a field round the chest ({@code field_<set>}): a fortress of hexagonal cells, or a
 *       glassy outer field round a storm of plasma and a blinding core;</li>
 *   <li>the orb on any warrior helm breathes out tiny bubbles ({@code helm_orb});</li>
 *   <li>from the Overload on, the chest's reactor is a singularity bending the light round it
 *       ({@code singularity}); the Overload's back vents jet plasma ({@code plasma_vent});</li>
 *   <li>from the Sentinel on, a few of the crystals growing from the plates let out a bubble now and then
 *       ({@code inclusion_bubbles});</li>
 *   <li>struck in a full set, a shield of soap film flashes round the wearer, rippling out from the side the blow
 *       came from ({@code shield}; with hexagonal cells, {@code shield_fortress}, on the two best sets);</li>
 *   <li>the weapon's special ability is a war cry: bubbles burst from the chest's core with a kick of the field
 *       of view and a flash of the screen's edges, stronger on better sets ({@code roar}), and the armour plays
 *       its {@code roar} animation ({@link WarriorArmorGeo}).</li>
 * </ul>
 * In first person the wearer's own aura keeps its bubbles but not its haze, and nothing that hangs on a bone of
 * their own armour shows (the camera would be inside it). Invisible and spectating players show nothing.
 * Effects follow the bones of the armour as it is drawn ({@link WarriorArmorGeo}); everything goes through
 * BubbleFX, so its quality presets, switches and shader-pack stand-ins apply.
 */
@Environment(EnvType.CLIENT)
public final class WarriorArmorFx {

    private static final Identifier HELM_ORB = fx("helm_orb");
    private static final Identifier INCLUSION_BUBBLES = fx("inclusion_bubbles");
    private static final Identifier SINGULARITY = fx("singularity");
    private static final Identifier PLASMA_VENT = fx("plasma_vent");
    private static final Identifier SHIELD = fx("shield");
    private static final Identifier SHIELD_FORTRESS = fx("shield_fortress");
    private static final Identifier ROAR = fx("roar");
    private static final Map<WarriorArmorTier, Identifier> AURAS = new EnumMap<>(WarriorArmorTier.class);
    private static final Map<WarriorArmorTier, Identifier> FIELDS = new EnumMap<>(WarriorArmorTier.class);
    /** Each set's accent colour (its channels, eyes and membranes), 0xAARRGGBB. */
    private static final Map<WarriorArmorTier, Integer> ACCENTS = new EnumMap<>(WarriorArmorTier.class);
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

    static {
        for (WarriorArmorTier tier : WarriorArmorTier.values()) {
            AURAS.put(tier, fx("aura_" + tier.id()));
        }
        FIELDS.put(WarriorArmorTier.DIAMOND_SURGE, fx("field_diamond_surge"));
        FIELDS.put(WarriorArmorTier.TSUNAMI_LORD, fx("field_tsunami_lord"));
        ACCENTS.put(WarriorArmorTier.FOAM_SQUIRE, 0xFF46D6FF);
        ACCENTS.put(WarriorArmorTier.BRASS_FROTH, 0xFFA668FF);
        ACCENTS.put(WarriorArmorTier.GEYSER_GUARD, 0xFFFF48BE);
        ACCENTS.put(WarriorArmorTier.DIAMOND_SURGE, 0xFF6E8EFF);
        ACCENTS.put(WarriorArmorTier.TSUNAMI_LORD, 0xFFEC70FF);
    }

    /** One effect hung on a player, on one of their armour's bones or (bone null) on the player. */
    private record Attachment(Identifier effect, @Nullable String bone) {
    }

    /** What each player had going at the last tick. */
    private static final class Worn {
        private final Map<Attachment, FxParams> attached = new HashMap<>();
        private int lastHurtTime;
        /** The age the last war cry started at (-1 for none yet), so each plays its burst once. */
        private float lastRoar = -1.0f;
    }

    private static final Map<PlayerEntity, Worn> WORN = new HashMap<>();
    private static @Nullable ClientWorld world;

    private WarriorArmorFx() {
    }

    private static Identifier fx(String name) {
        return Identifier.of("bubblegun", "warrior/" + name);
    }

    /** Watches players. Call once from the client entrypoint. */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(WarriorArmorFx::tick);
    }

    private static void tick(MinecraftClient client) {
        if (client.world != world) {
            world = client.world;
            WORN.clear();
        }
        if (world == null || client.isPaused()) {
            return;
        }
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
        WarriorArmorTier set = shown ? WarriorArmorGeo.fullSet(player) : null;
        Map<Attachment, FxParams> wanted = shown ? wanted(player, set, firstPerson) : Map.of();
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
        // The war cry, once per use of the special ability.
        float roar = WarriorArmorGeo.specialStart(player);
        if (roar >= 0.0f && roar != worn.lastRoar) {
            worn.lastRoar = roar;
            roar(player, firstPerson);
        }
    }

    /** The lasting effects a shown player should have going now, with their settings. */
    private static Map<Attachment, FxParams> wanted(PlayerEntity player, @Nullable WarriorArmorTier set,
                                                   boolean firstPerson) {
        Map<Attachment, FxParams> wanted = new HashMap<>();
        if (set != null) {
            wanted.put(new Attachment(AURAS.get(set), null), FxParams.DEFAULT
                    .withStrength(firstPerson ? 0.0f : 1.0f));
            Identifier field = FIELDS.get(set);
            if (field != null && !firstPerson) {
                wanted.put(new Attachment(field, "shield_anchor"), FxParams.DEFAULT.withTint(ACCENTS.get(set)));
            }
        }
        if (firstPerson) {
            return wanted;
        }
        WarriorArmorItem helmet = piece(player.getEquippedStack(EquipmentSlot.HEAD));
        if (helmet != null) {
            wanted.put(new Attachment(HELM_ORB, "bubble"), FxParams.DEFAULT.withTint(ACCENTS.get(helmet.getTier())));
        }
        WarriorArmorItem chest = piece(player.getEquippedStack(EquipmentSlot.CHEST));
        if (chest != null && chest.getTier().ordinal() >= SINGULARITY_RANK) {
            int accent = ACCENTS.get(chest.getTier());
            wanted.put(new Attachment(SINGULARITY, "orb_core"), FxParams.DEFAULT.withTint(accent));
            if (chest.getTier() == WarriorArmorTier.GEYSER_GUARD) {
                for (String vent : PLASMA_VENTS) {
                    wanted.put(new Attachment(PLASMA_VENT, vent), FxParams.DEFAULT.withTint(accent));
                }
            }
        }
        for (Map.Entry<EquipmentSlot, String> vent : VENTS.entrySet()) {
            WarriorArmorItem piece = piece(player.getEquippedStack(vent.getKey()));
            if (piece != null && piece.getTier().ordinal() >= VENT_RANK) {
                wanted.put(new Attachment(INCLUSION_BUBBLES, vent.getValue()),
                        FxParams.DEFAULT.withTint(ACCENTS.get(piece.getTier())));
            }
        }
        return wanted;
    }

    /**
     * The war cry's burst from the chest's core of a warrior in their chestplate, stronger on better sets. In first
     * person only its screen kick and flash play (the burst would start inside the camera).
     */
    private static void roar(PlayerEntity player, boolean firstPerson) {
        WarriorArmorItem chest = piece(player.getEquippedStack(EquipmentSlot.CHEST));
        if (chest == null || player.isInvisible() || player.isSpectator() || !VisualConfig.get().auras()) {
            return;
        }
        int rank = chest.getTier().ordinal();
        FxParams params = FxParams.DEFAULT.withTint(ACCENTS.get(chest.getTier()))
                .withDensity(firstPerson ? 0.0f : 1.0f + 0.2f * rank)
                .withStrength(0.5f + 0.125f * rank);
        FxEngine engine = FxEngine.get();
        engine.detach(player, ROAR, "chest_vent");
        engine.attach(player, ROAR, params, "chest_vent");
    }

    private static void stopAll(PlayerEntity player, Worn worn) {
        FxEngine engine = FxEngine.get();
        for (Attachment attachment : worn.attached.keySet()) {
            engine.detach(player, attachment.effect(), attachment.bone());
        }
        worn.attached.clear();
    }

    private static @Nullable WarriorArmorItem piece(ItemStack stack) {
        return stack.getItem() instanceof WarriorArmorItem armor ? armor : null;
    }
}
