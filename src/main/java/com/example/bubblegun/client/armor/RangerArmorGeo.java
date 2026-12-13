package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoArmorRenderer;
import com.example.bubblegun.client.geo.GeoParameter;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.geo.GeoStates;
import com.example.bubblegun.client.ranger.RangerAnimations;
import com.example.bubblegun.client.ranger.RangerInput;
import com.example.bubblegun.ranger.armor.RangerArmor;
import com.example.bubblegun.ranger.armor.RangerArmorItem;
import com.example.bubblegun.ranger.armor.RangerArmorTier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.MinecraftClient;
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
 * The ranger sets on the Bedrock model system: every piece of every set has its own model
 * ({@code geo/ranger_armor/<set>_<piece>.geo.json}, made by {@code tools/ranger_armor}) and texture, drawn on the
 * wearer's body in place of the flat armour layer, wherever armour is drawn (players, armour stands, mobs). The flat
 * layers ({@code textures/models/armor/<set>_layer_*.png}) stay as the armour material's own textures.
 *
 * <p>Each wearer's pieces play the set's animations ({@code animation.ranger_armor.<set>.*}): {@code idle} always,
 * {@code move} weighted by speed, {@code aim} while the wearer aims or draws a ranger weapon (the visor's lens
 * lights up, hood and straps pull tight), {@code fire} once per shot, {@code hurt} on top while hurt. The bones
 * other effects may hang on (the visor, the quiver, the chest's core) are recorded as they are drawn.
 */
@Environment(EnvType.CLIENT)
public final class RangerArmorGeo implements GeoArmorRenderer.Animator {

    /** The walking swing's weight per block per second of speed (full at a sprint). */
    private static final float MOVE_WEIGHT = 0.18f;
    /** Fade into the idle animation when a piece first shows, seconds. */
    private static final float IDLE_FADE = 0.3f;

    /** The bones recorded for effects, by piece. */
    private static final Map<ArmorItem.Type, Set<String>> ANCHORS = Map.of(
            ArmorItem.Type.HELMET, Set.of("visor"),
            ArmorItem.Type.CHESTPLATE, Set.of("shield_anchor", "quiver_vent", "core", "chest_vent"),
            ArmorItem.Type.LEGGINGS, Set.of(),
            ArmorItem.Type.BOOTS, Set.of());

    private static final ArmorItem.Type[] PIECES = {ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE,
        ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS};

    private static final Map<RangerArmorTier, Map<ArmorItem.Type, Identifier>> MODELS =
            new EnumMap<>(RangerArmorTier.class);
    private static final Map<RangerArmorTier, Map<ArmorItem.Type, Identifier>> TEXTURES =
            new EnumMap<>(RangerArmorTier.class);

    static {
        for (RangerArmorTier tier : RangerArmorTier.values()) {
            Map<ArmorItem.Type, Identifier> models = new EnumMap<>(ArmorItem.Type.class);
            Map<ArmorItem.Type, Identifier> textures = new EnumMap<>(ArmorItem.Type.class);
            for (ArmorItem.Type type : PIECES) {
                String name = tier.id() + "_" + type.getName();
                models.put(type, Identifier.of(BubbleGunMod.MOD_ID, "ranger_armor/" + name));
                textures.put(type, Identifier.of(BubbleGunMod.MOD_ID,
                        "textures/models/armor/ranger/" + name + ".png"));
            }
            MODELS.put(tier, models);
            TEXTURES.put(tier, textures);
        }
    }

    /** The shot each state has played, by the age (ticks) the shot was fired at. */
    private final Map<GeoStates.State, Float> playedShots = new WeakHashMap<>();

    private RangerArmorGeo() {
    }

    /** Draws every ranger piece with its set's model. Call once from the client entrypoint. */
    public static void register() {
        RangerArmorGeo animator = new RangerArmorGeo();
        GeoArmorRenderer renderer = new GeoArmorRenderer(RangerArmorGeo::model, RangerArmorGeo::texture, animator,
                false);
        ArmorRenderer.register(renderer, RangerArmor.ALL.toArray(ItemConvertible[]::new));
    }

    private static Identifier model(ItemStack stack) {
        RangerArmorItem piece = piece(stack);
        return MODELS.get(piece == null ? RangerArmorTier.BUBBLE_RANGER : piece.tier())
                .get(piece == null ? ArmorItem.Type.HELMET : piece.getType());
    }

    private static Identifier texture(ItemStack stack) {
        RangerArmorItem piece = piece(stack);
        return TEXTURES.get(piece == null ? RangerArmorTier.BUBBLE_RANGER : piece.tier())
                .get(piece == null ? ArmorItem.Type.HELMET : piece.getType());
    }

    private static @Nullable RangerArmorItem piece(ItemStack stack) {
        return stack.getItem() instanceof RangerArmorItem armor ? armor : null;
    }

    /** Whether the wearer is aiming or drawing a ranger weapon right now (any player in sight, or the local one). */
    private static boolean aiming(LivingEntity wearer) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (wearer == client.player && RangerInput.aiming()) {
            return true;
        }
        return RangerAnimations.charge(wearer, 0.0f) != null;
    }

    /** Whether all four pieces the creature wears are of this ranger set. */
    private static boolean fullSet(LivingEntity wearer, RangerArmorTier tier) {
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET}) {
            if (!(wearer.getEquippedStack(slot).getItem() instanceof RangerArmorItem piece) || piece.tier() != tier) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void animate(GeoStates.State state, LivingEntity wearer, ItemStack stack) {
        RangerArmorItem piece = piece(stack);
        if (piece == null) {
            return;
        }
        RangerArmorTier tier = piece.tier();
        state.parameters().set(GeoParameter.SET_TIER, tier.ordinal());
        state.parameters().set(GeoParameter.FULL_SET, fullSet(wearer, tier) ? 1.0f : 0.0f);
        String prefix = "animation.ranger_armor." + tier.id();
        AnimationController controller = state.controller();
        GeoAnimation idle = GeoResources.animation(prefix + ".idle");
        if (idle != null) {
            controller.play(idle, IDLE_FADE);
        }
        GeoAnimation move = GeoResources.animation(prefix + ".move");
        if (move != null) {
            controller.layer("move").play(move).weightFrom(GeoParameter.MOVE_SPEED, MOVE_WEIGHT, 0.0f);
        }
        GeoAnimation aim = GeoResources.animation(prefix + ".aim");
        if (aim != null) {
            controller.layer("aim").play(aim).weight(aiming(wearer) ? 1.0f : 0.0f);
        }
        GeoAnimation hurt = GeoResources.animation(prefix + ".hurt");
        if (hurt != null) {
            controller.layer("hurt").play(hurt).weightFrom(GeoParameter.DAMAGE, 1.0f, 0.0f);
        }
        GeoAnimation fire = GeoResources.animation(prefix + ".fire");
        RangerAnimations.Played shot = RangerAnimations.shot(wearer, 0.0f);
        if (fire != null && shot != null && !Float.valueOf(shot.age()).equals(playedShots.get(state))) {
            playedShots.put(state, shot.age());
            controller.layer("fire").play(fire).restart().weight(1.0f);
        }
    }

    @Override
    public Set<String> anchors(ItemStack stack) {
        RangerArmorItem piece = piece(stack);
        return piece == null ? Set.of() : ANCHORS.getOrDefault(piece.getType(), Set.of());
    }
}
