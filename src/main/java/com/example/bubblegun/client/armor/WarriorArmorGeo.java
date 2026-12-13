package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.armor.ModArmor;
import com.example.bubblegun.armor.WarriorArmorItem;
import com.example.bubblegun.armor.WarriorArmorTier;
import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoArmorRenderer;
import com.example.bubblegun.client.geo.GeoBone;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoParameter;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.geo.GeoStates;
import com.example.bubblegun.client.geo.SpringPreset;
import com.example.bubblegun.client.warrior.WarriorAnimations;
import com.example.bubblegun.warrior.WarriorMove;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The warrior sets on the Bedrock model system, after the draconic concept: every piece of every set has its own
 * model ({@code geo/warrior/<set>_<piece>.geo.json}, made by {@code tools/warrior_armor}) and texture, drawn on the
 * wearer's body in place of the flat armour layer, wherever armour is drawn (players, armour stands, mobs).
 *
 * <p>Each wearer's pieces play the set's animations ({@code animation.warrior_<set>.*}): {@code idle} always,
 * {@code move} weighted by speed, {@code hurt} on top while hurt, and {@code roar} (the dragon jaw drops open,
 * wings spread, orbs flare) once whenever the wearer uses their weapon's special ability. The helm's orb rides a
 * bubble spring and the crystals growing from the plates shiver on inclusion springs. The bones effects hang on
 * (the helm's orb, the shield anchor, the chest's reactor and vent, the Overload's back vents, a few crystals that
 * let out bubbles) are recorded as they are drawn ({@link WarriorArmorFx}).
 */
@Environment(EnvType.CLIENT)
public final class WarriorArmorGeo implements GeoArmorRenderer.Animator {

    /** The walking swing's weight per block per second of speed (full at a sprint). */
    private static final float MOVE_WEIGHT = 0.18f;
    /** Fade into the idle animation when a piece first shows, seconds. */
    private static final float IDLE_FADE = 0.3f;

    /** The bones recorded for effects, by piece. */
    private static final Map<ArmorItem.Type, Set<String>> ANCHORS = Map.of(
            ArmorItem.Type.HELMET, Set.of("bubble", "inclusion_helmet_0"),
            ArmorItem.Type.CHESTPLATE, Set.of("shield_anchor", "chest_vent", "orb_core", "vent_l", "vent_r",
                    "inclusion_chest_0"),
            ArmorItem.Type.LEGGINGS, Set.of("inclusion_legs_0"),
            ArmorItem.Type.BOOTS, Set.of("inclusion_boots_0"));

    private static final ArmorItem.Type[] PIECES = {ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE,
        ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS};
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
        EquipmentSlot.FEET};

    private static final Map<WarriorArmorTier, Map<ArmorItem.Type, Identifier>> MODELS =
            new EnumMap<>(WarriorArmorTier.class);
    private static final Map<WarriorArmorTier, Map<ArmorItem.Type, Identifier>> TEXTURES =
            new EnumMap<>(WarriorArmorTier.class);

    static {
        for (WarriorArmorTier tier : WarriorArmorTier.values()) {
            Map<ArmorItem.Type, Identifier> models = new EnumMap<>(ArmorItem.Type.class);
            Map<ArmorItem.Type, Identifier> textures = new EnumMap<>(ArmorItem.Type.class);
            for (ArmorItem.Type type : PIECES) {
                String name = tier.id() + "_" + type.getName();
                models.put(type, Identifier.of(BubbleGunMod.MOD_ID, "warrior/" + name));
                textures.put(type, Identifier.of(BubbleGunMod.MOD_ID,
                        "textures/models/armor/warrior/" + name + ".png"));
            }
            MODELS.put(tier, models);
            TEXTURES.put(tier, textures);
        }
    }

    /** The war cry each state has played, by the age (ticks) the wearer's special ability started at. */
    private final Map<GeoStates.State, Float> playedRoars = new WeakHashMap<>();
    /** Spring bones already looked up for each model, so they are found once per model load. */
    private final Map<GeoModel, String[]> springBones = new WeakHashMap<>();

    private WarriorArmorGeo() {
    }

    /** Draws every warrior piece with its set's model. Call once from the client entrypoint. */
    public static void register() {
        WarriorArmorGeo animator = new WarriorArmorGeo();
        GeoArmorRenderer renderer = new GeoArmorRenderer(WarriorArmorGeo::model, WarriorArmorGeo::texture,
                animator, false);
        ItemConvertible[] pieces = ModArmor.all().stream().filter(item -> item instanceof WarriorArmorItem)
                .toArray(ItemConvertible[]::new);
        ArmorRenderer.register(renderer, pieces);
    }

    private static Identifier model(ItemStack stack) {
        WarriorArmorItem piece = piece(stack);
        return MODELS.get(piece == null ? WarriorArmorTier.FOAM_SQUIRE : piece.getTier())
                .get(piece == null ? ArmorItem.Type.HELMET : piece.getType());
    }

    private static Identifier texture(ItemStack stack) {
        WarriorArmorItem piece = piece(stack);
        return TEXTURES.get(piece == null ? WarriorArmorTier.FOAM_SQUIRE : piece.getTier())
                .get(piece == null ? ArmorItem.Type.HELMET : piece.getType());
    }

    private static @Nullable WarriorArmorItem piece(ItemStack stack) {
        return stack.getItem() instanceof WarriorArmorItem armor ? armor : null;
    }

    /**
     * The warrior set a creature wears in full (all four pieces of one set), or null. Unlike the set bonus this
     * works for any creature (armour stands too), on the client.
     */
    public static @Nullable WarriorArmorTier fullSet(LivingEntity wearer) {
        WarriorArmorTier tier = null;
        for (EquipmentSlot slot : SLOTS) {
            if (!(wearer.getEquippedStack(slot).getItem() instanceof WarriorArmorItem piece)) {
                return null;
            }
            if (tier == null) {
                tier = piece.getTier();
            } else if (tier != piece.getTier()) {
                return null;
            }
        }
        return tier;
    }

    /**
     * The age (ticks) at which the wearer's current special ability started, or -1 when they are not using one.
     * The war cry and its burst follow it.
     */
    static float specialStart(LivingEntity wearer) {
        WarriorAnimations.Playing playing = WarriorAnimations.move(wearer, 0.0f);
        return playing != null && playing.move() == WarriorMove.SPECIAL ? playing.startAge() : -1.0f;
    }

    @Override
    public void animate(GeoStates.State state, LivingEntity wearer, ItemStack stack) {
        WarriorArmorItem piece = piece(stack);
        if (piece == null) {
            return;
        }
        WarriorArmorTier tier = piece.getTier();
        state.parameters().set(GeoParameter.SET_TIER, tier.ordinal());
        state.parameters().set(GeoParameter.FULL_SET, fullSet(wearer) == tier ? 1.0f : 0.0f);
        for (String bone : springs(state)) {
            state.spring(bone, bone.equals("bubble") ? SpringPreset.BUBBLE : SpringPreset.INCLUSION);
        }
        String prefix = "animation.warrior_" + tier.id();
        AnimationController controller = state.controller();
        GeoAnimation idle = GeoResources.animation(prefix + ".idle");
        if (idle != null) {
            controller.play(idle, IDLE_FADE);
        }
        GeoAnimation move = GeoResources.animation(prefix + ".move");
        if (move != null) {
            controller.layer("move").play(move).weightFrom(GeoParameter.MOVE_SPEED, MOVE_WEIGHT, 0.0f);
        }
        GeoAnimation hurt = GeoResources.animation(prefix + ".hurt");
        if (hurt != null) {
            controller.layer("hurt").play(hurt).weightFrom(GeoParameter.DAMAGE, 1.0f, 0.0f);
        }
        GeoAnimation roar = GeoResources.animation(prefix + ".roar");
        float started = specialStart(wearer);
        if (roar != null && started >= 0.0f && !Float.valueOf(started).equals(playedRoars.get(state))) {
            playedRoars.put(state, started);
            controller.layer("roar").play(roar).restart().weight(1.0f);
        }
    }

    /** The bones of a state's model that hang on springs: the helm's orb and every inclusion crystal. */
    private String[] springs(GeoStates.State state) {
        GeoModel model = state.controller().model();
        return springBones.computeIfAbsent(model, key -> key.bones().stream().map(GeoBone::name)
                .filter(name -> name.equals("bubble") || (name.startsWith("inclusion_") && !name.endsWith("_twin")))
                .toArray(String[]::new));
    }

    @Override
    public Set<String> anchors(ItemStack stack) {
        WarriorArmorItem piece = piece(stack);
        return piece == null ? Set.of() : ANCHORS.getOrDefault(piece.getType(), Set.of());
    }
}
