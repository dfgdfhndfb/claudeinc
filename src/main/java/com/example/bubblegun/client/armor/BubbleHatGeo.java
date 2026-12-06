package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.armor.ModArmor;
import com.example.bubblegun.armor.SummonerArmorItem;
import com.example.bubblegun.armor.SummonerArmorTier;
import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoArmorRenderer;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoParameter;
import com.example.bubblegun.client.geo.GeoPose;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.geo.GeoStates;
import com.example.bubblegun.client.geo.SpringPreset;
import com.example.bubblegun.summon.MinionEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.EnumMap;
import java.util.Map;

/**
 * The summoner helmet's bubble hat on the Bedrock model system: the model {@code geo/bubble_hat.geo.json} hung on
 * the wearer's head under the helmet's own armour layer, breathing and swaying at rest
 * ({@code animation.bubble_hat.idle}), bobbing as the wearer walks ({@code animation.bubble_hat.walk}, weighted by
 * the walking speed), shimmering while minions are out ({@code animation.bubble_hat.minions}, weighted by their
 * number), and on top of that a bubble spring ({@link SpringPreset#BUBBLE}) that leans it back as the wearer
 * speeds up, swings it out of turns of the head and squashes it on jumps and landings. The bubble grows with the
 * armour set and the top set wears a crown.
 */
@Environment(EnvType.CLIENT)
public final class BubbleHatGeo implements GeoArmorRenderer.Animator {

    /** The model, {@code assets/bubblegun/geo/bubble_hat.geo.json}. */
    public static final Identifier MODEL = Identifier.of(BubbleGunMod.MOD_ID, "bubble_hat");
    private static final String IDLE = "animation.bubble_hat.idle";
    private static final String WALK = "animation.bubble_hat.walk";
    private static final String MINIONS = "animation.bubble_hat.minions";
    /** Fade into the idle animation when the hat first shows, seconds. */
    private static final float IDLE_FADE = 0.3f;
    /** The walking bob's weight per block per second of speed (full at a sprint). */
    private static final float WALK_WEIGHT = 0.18f;
    /** The shimmer's weight per minion out (full at five). */
    private static final float MINION_WEIGHT = 0.2f;
    /** How often the minions are counted, ticks, and how far round the wearer, blocks. */
    private static final int MINION_COUNT_TICKS = 20;
    private static final double MINION_RANGE = 32.0;
    /** Bubble size of the first set, and how much bigger every next set's bubble is. */
    private static final float BASE_SIZE = 0.85f;
    private static final float SIZE_STEP = 0.12f;

    private static final Map<SummonerArmorTier, Identifier> TEXTURES = new EnumMap<>(SummonerArmorTier.class);

    static {
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            TEXTURES.put(tier, Identifier.of(BubbleGunMod.MOD_ID,
                    "textures/models/armor/" + tier.id() + "_bubble_hat.png"));
        }
    }

    private BubbleHatGeo() {
    }

    /** Draws every summoner helmet with its bubble hat. Call once from the client entrypoint. */
    public static void register() {
        GeoArmorRenderer renderer = new GeoArmorRenderer(MODEL, BubbleHatGeo::texture, new BubbleHatGeo(), true);
        ItemConvertible[] helmets = ModArmor.all().stream()
                .filter(item -> item instanceof SummonerArmorItem armor && armor.getType() == ArmorItem.Type.HELMET)
                .toArray(ItemConvertible[]::new);
        ArmorRenderer.register(renderer, helmets);
    }

    private static Identifier texture(ItemStack stack) {
        return TEXTURES.get(tier(stack));
    }

    private static SummonerArmorTier tier(ItemStack stack) {
        return stack.getItem() instanceof SummonerArmorItem armor ? armor.getTier() : SummonerArmorTier.values()[0];
    }

    @Override
    public void animate(GeoStates.State state, LivingEntity wearer, ItemStack stack) {
        state.parameters().set(GeoParameter.SET_TIER, tier(stack).ordinal());
        if (wearer.age % MINION_COUNT_TICKS == 0) {
            state.parameters().set(GeoParameter.MINION_COUNT, minions(wearer));
        }
        state.spring("bubble", SpringPreset.BUBBLE);
        AnimationController controller = state.controller();
        GeoAnimation idle = GeoResources.animation(IDLE);
        if (idle != null) {
            controller.play(idle, IDLE_FADE);
        }
        GeoAnimation walk = GeoResources.animation(WALK);
        if (walk != null) {
            controller.layer("walk").play(walk).weightFrom(GeoParameter.MOVE_SPEED, WALK_WEIGHT, 0.0f);
        }
        GeoAnimation shimmer = GeoResources.animation(MINIONS);
        if (shimmer != null) {
            controller.layer("minions").play(shimmer).weightFrom(GeoParameter.MINION_COUNT, MINION_WEIGHT, 0.0f);
        }
    }

    @Override
    public void adjust(GeoPose pose, GeoModel model, LivingEntity wearer, ItemStack stack) {
        SummonerArmorTier tier = tier(stack);
        float size = BASE_SIZE + SIZE_STEP * tier.ordinal();
        pose.scale(model.boneIndex("bubble"), size, size, size);
        pose.setVisible(model.boneIndex("crown"), tier == SummonerArmorTier.BUBBLE_KING);
    }

    /** How many minions a summoner has out near them (0 for anyone else). */
    private static int minions(LivingEntity wearer) {
        if (!(wearer instanceof PlayerEntity player)) {
            return 0;
        }
        return player.getWorld().getEntitiesByClass(MinionEntity.class,
                player.getBoundingBox().expand(MINION_RANGE), minion -> minion.isOwnedBy(player)).size();
    }
}
