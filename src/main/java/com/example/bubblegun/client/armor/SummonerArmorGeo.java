package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.armor.ModArmor;
import com.example.bubblegun.armor.SummonerArmorItem;
import com.example.bubblegun.armor.SummonerArmorTier;
import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoArmorRenderer;
import com.example.bubblegun.client.geo.GeoBone;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoParameter;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.geo.GeoStates;
import com.example.bubblegun.client.geo.SpringPreset;
import com.example.bubblegun.summon.MinionEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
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
 * The summoner sets on the Bedrock model system: every piece of every set has its own model
 * ({@code geo/summoner/<set>_<piece>.geo.json}, made by {@code tools/summoner_armor}) and texture, drawn on the
 * wearer's body in place of the flat armour layer, wherever armour is drawn (players, armour stands, mobs).
 *
 * <p>Each wearer's pieces play the set's animations ({@code animation.summoner_<set>.*}): {@code idle} always,
 * {@code move} weighted by speed, {@code hurt} on top while hurt, and {@code summon} once whenever the wearer
 * summons ({@link SummonerArmorFx}). The helm's orb rides a bubble spring and the crystals growing from the
 * plates shiver on inclusion springs. The bones effects hang on (the helm's orb, the shield anchor, the chest's
 * reactor and vent, the Overload's back vents, a few crystals that let out bubbles) are recorded as they are
 * drawn.
 */
@Environment(EnvType.CLIENT)
public final class SummonerArmorGeo implements GeoArmorRenderer.Animator {

    /** The walking swing's weight per block per second of speed (full at a sprint). */
    private static final float MOVE_WEIGHT = 0.18f;
    /** Fade into the idle animation when a piece first shows, seconds. */
    private static final float IDLE_FADE = 0.3f;
    /** How often the minions are counted, ticks, and how far round the wearer, blocks. */
    private static final int MINION_COUNT_TICKS = 20;
    private static final double MINION_RANGE = 32.0;

    /** The bones recorded for effects, by piece. */
    private static final Map<ArmorItem.Type, Set<String>> ANCHORS = Map.of(
            ArmorItem.Type.HELMET, Set.of("bubble", "inclusion_helmet_0"),
            ArmorItem.Type.CHESTPLATE, Set.of("shield_anchor", "chest_vent", "orb_core", "vent_l", "vent_r",
                    "inclusion_chest_0"),
            ArmorItem.Type.LEGGINGS, Set.of("inclusion_legs_0"),
            ArmorItem.Type.BOOTS, Set.of("inclusion_boots_0"));

    private static final Map<SummonerArmorTier, Map<ArmorItem.Type, Identifier>> MODELS =
            new EnumMap<>(SummonerArmorTier.class);
    private static final Map<SummonerArmorTier, Map<ArmorItem.Type, Identifier>> TEXTURES =
            new EnumMap<>(SummonerArmorTier.class);

    static {
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            Map<ArmorItem.Type, Identifier> models = new EnumMap<>(ArmorItem.Type.class);
            Map<ArmorItem.Type, Identifier> textures = new EnumMap<>(ArmorItem.Type.class);
            for (ArmorItem.Type type : new ArmorItem.Type[] {ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE,
                ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS}) {
                String name = tier.id() + "_" + type.getName();
                models.put(type, Identifier.of(BubbleGunMod.MOD_ID, "summoner/" + name));
                textures.put(type, Identifier.of(BubbleGunMod.MOD_ID,
                        "textures/models/armor/summoner/" + name + ".png"));
            }
            MODELS.put(tier, models);
            TEXTURES.put(tier, textures);
        }
    }

    /** The summon each state has played, by the summon's tick. */
    private final Map<GeoStates.State, Long> playedSummons = new WeakHashMap<>();
    /** Spring bones already looked up for each model, so they are found once per model load. */
    private final Map<GeoModel, String[]> springBones = new WeakHashMap<>();

    private SummonerArmorGeo() {
    }

    /** Draws every summoner piece with its set's model. Call once from the client entrypoint. */
    public static void register() {
        SummonerArmorGeo animator = new SummonerArmorGeo();
        GeoArmorRenderer renderer = new GeoArmorRenderer(SummonerArmorGeo::model, SummonerArmorGeo::texture,
                animator, false);
        ItemConvertible[] pieces = ModArmor.all().stream().filter(item -> item instanceof SummonerArmorItem)
                .toArray(ItemConvertible[]::new);
        ArmorRenderer.register(renderer, pieces);
    }

    private static Identifier model(ItemStack stack) {
        SummonerArmorItem piece = piece(stack);
        return MODELS.get(piece == null ? SummonerArmorTier.FOAM : piece.getTier())
                .get(piece == null ? ArmorItem.Type.HELMET : piece.getType());
    }

    private static Identifier texture(ItemStack stack) {
        SummonerArmorItem piece = piece(stack);
        return TEXTURES.get(piece == null ? SummonerArmorTier.FOAM : piece.getTier())
                .get(piece == null ? ArmorItem.Type.HELMET : piece.getType());
    }

    private static @Nullable SummonerArmorItem piece(ItemStack stack) {
        return stack.getItem() instanceof SummonerArmorItem armor ? armor : null;
    }

    /**
     * The summoner set a creature wears in full (all four pieces of one set), or null. Unlike the set bonus this
     * works for any creature (armour stands too), on the client.
     */
    public static @Nullable SummonerArmorTier fullSet(LivingEntity wearer) {
        SummonerArmorTier tier = null;
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET}) {
            if (!(wearer.getEquippedStack(slot).getItem() instanceof SummonerArmorItem piece)) {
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

    @Override
    public void animate(GeoStates.State state, LivingEntity wearer, ItemStack stack) {
        SummonerArmorItem piece = piece(stack);
        if (piece == null) {
            return;
        }
        SummonerArmorTier tier = piece.getTier();
        state.parameters().set(GeoParameter.SET_TIER, tier.ordinal());
        state.parameters().set(GeoParameter.FULL_SET, fullSet(wearer) == tier ? 1.0f : 0.0f);
        if (wearer.age % MINION_COUNT_TICKS == 0) {
            state.parameters().set(GeoParameter.MINION_COUNT, minions(wearer));
        }
        for (String bone : springs(state)) {
            state.spring(bone, bone.equals("bubble") ? SpringPreset.BUBBLE : SpringPreset.INCLUSION);
        }
        String prefix = "animation.summoner_" + tier.id();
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
        GeoAnimation summon = GeoResources.animation(prefix + ".summon");
        long summoned = SummonerArmorFx.lastSummon(wearer);
        if (summon != null && summoned >= 0 && !Long.valueOf(summoned).equals(playedSummons.get(state))) {
            playedSummons.put(state, summoned);
            controller.layer("summon").play(summon).restart().weight(1.0f);
        }
    }

    /** The bones of a state's model that hang on springs: the bubble and every inclusion crystal. */
    private String[] springs(GeoStates.State state) {
        GeoModel model = state.controller().model();
        return springBones.computeIfAbsent(model, key -> key.bones().stream().map(GeoBone::name)
                .filter(name -> name.equals("bubble") || (name.startsWith("inclusion_") && !name.endsWith("_twin")))
                .toArray(String[]::new));
    }

    @Override
    public Set<String> anchors(ItemStack stack) {
        SummonerArmorItem piece = piece(stack);
        return piece == null ? Set.of() : ANCHORS.getOrDefault(piece.getType(), Set.of());
    }

    /** How many minions a summoner has out near them (0 for anyone else). */
    static int minions(LivingEntity wearer) {
        if (!(wearer instanceof PlayerEntity player)) {
            return 0;
        }
        return player.getWorld().getEntitiesByClass(MinionEntity.class,
                player.getBoundingBox().expand(MINION_RANGE), minion -> minion.isOwnedBy(player)).size();
    }
}
