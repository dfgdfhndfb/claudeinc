package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.blower.BubbleShell;
import com.example.bubblegun.client.slash.WeaponSlashes;
import com.example.bubblegun.client.slash.WhipLashes;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;


/**
 * Draws a warrior weapon wherever it appears, from its box model ({@code item_models/<id>.json}, generated with its
 * texture by {@code tools/generate_warrior_assets.py}): the solid {@code body}, the see-through {@code glass} and
 * the full-bright {@code glow}. The weapon lies along -z from the grip at the origin (units: pixels).
 *
 * <p>In hands it also shows the weapon's state: while it charges, a bubble of energy swells around its core; a
 * critical hit flares there; and its swings leave trails following its blade ({@link WeaponSlashes}, golden at
 * Master mastery). Who holds it is passed in {@link #HOLDER} by the held item mixin.
 *
 * <p>A paired weapon (twin blades, gauntlets) has a second half with its own model ({@code off} look), drawn when
 * the weapon is shown in the holder's off hand, and crossed over the first in the inventory. A half that is away
 * from the hand (see {@link #whenAway}) is not drawn there, or is replaced by a stand-in.
 *
 * <p>A whip ({@link #lashed}) shows its handle in hand with its lash hanging from it ({@link WhipLashes}) instead
 * of a swing trail, and a model with the lash coiled up everywhere else.
 */
@Environment(EnvType.CLIENT)
public final class WarriorWeaponRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {

    /** The creature whose weapon is being drawn, if any; set around held-item rendering. */
    public static final ThreadLocal<LivingEntity> HOLDER = new ThreadLocal<>();

    private static final float PIXEL = 1.0f / 16.0f;
    /** Blade anchors of the chainblade at rest, its sickle docked on the handle. */
    private static final String CHAIN_DOCKED_ANCHORS = "serpent_chainblade_docked";

    /**
     * How one weapon looks in motion.
     *
     * @param id       model id: names the geometry, the textures and the blade anchors
     * @param tipZ     distance of the blade's tip from the grip along -z, in pixels
     * @param coreZ    distance of the magic core from the grip along -z, in pixels (charge bubble, flare)
     * @param guiScale size in the inventory
     * @param centerZ  distance of the model's middle from the grip along -z, in pixels (centring in the
     *                 inventory)
     */
    public record Look(String id, float tipZ, float coreZ, float guiScale, float centerZ) {

        /** A look whose model runs from the grip to the tip, so its middle is halfway to the tip. */
        public Look(String id, float tipZ, float coreZ, float guiScale) {
            this(id, tipZ, coreZ, guiScale, tipZ * 0.5f);
        }
    }

    /**
     * Whether a half of a weapon is away from the holder's hand (thrown, or out on its chain), so the hand shows
     * something else.
     */
    @FunctionalInterface
    public interface AwayCheck {

        /** @param offHand the half in the off hand rather than the main hand */
        boolean away(LivingEntity holder, boolean offHand);
    }

    /**
     * Draws a weapon's detailed, animated model in place of its box model (the box model is still its silhouette for
     * swing ghosts): the Tidal Breaker's geo model, with its own animations and Ocean Pressure gauge.
     */
    @FunctionalInterface
    public interface Detailed {

        /**
         * Draws the weapon with its grip at the matrices' origin, along -z (the box models' space).
         *
         * @param holder who holds it, or null where it is not held (inventory, item frame, ground)
         */
        void draw(@Nullable LivingEntity holder, ItemStack stack, MatrixStack matrices,
                  VertexConsumerProvider consumers, int light, float tickDelta);
    }

    private final Look main;
    @Nullable
    private final Look off;
    @Nullable
    private Detailed detailed;
    @Nullable
    private AwayCheck awayCheck;
    @Nullable
    private Look awayLook;
    @Nullable
    private Look restLook;
    @Nullable
    private String dockedId;
    private float dockedZ;
    @Nullable
    private Look iconLook;
    @Nullable
    private WhipLashes.Style lash;
    @Nullable
    private String orbiterModel;
    private int orbiters;
    private float orbitRadius;
    private float orbitZ;
    private float floatBob;
    private float floatSpin;

    /** A renderer for a single weapon. */
    public WarriorWeaponRenderer(Look look) {
        this(look, null);
    }

    /** A renderer for a weapon with an optional second half drawn in the off hand ({@code null} if single). */
    public WarriorWeaponRenderer(Look look, @Nullable Look off) {
        this.main = look;
        this.off = off;
    }

    /**
     * Makes the weapon (a single one) drawn by {@code drawer} everywhere instead of its box model.
     *
     * @return this renderer
     */
    public WarriorWeaponRenderer detailed(Detailed drawer) {
        this.detailed = drawer;
        return this;
    }

    /**
     * Makes a hand whose half is away show {@code standIn} instead (a chain's handle without its blade), or nothing
     * if it is null (a thrown chakram).
     *
     * @return this renderer
     */
    public WarriorWeaponRenderer whenAway(AwayCheck check, @Nullable Look standIn) {
        this.awayCheck = check;
        this.awayLook = standIn;
        return this;
    }

    /**
     * Makes the weapon look different in the hand while no move plays: {@code standIn} with the model
     * {@code dockedId} attached {@code dockedZ} pixels along it (a chainblade with its blade docked on the handle,
     * the chain wound away). Any move shows the whole weapon again.
     *
     * @return this renderer
     */
    public WarriorWeaponRenderer restingAs(Look standIn, String dockedId, float dockedZ) {
        this.restLook = standIn;
        this.dockedId = dockedId;
        this.dockedZ = dockedZ;
        return this;
    }

    /**
     * Makes the weapon a whip: its lash ({@code style}) hangs from the handle in hand, and {@code icon} (the handle
     * with the lash coiled) is shown in the inventory, in frames and on the ground.
     *
     * @return this renderer
     */
    public WarriorWeaponRenderer lashed(Look icon, WhipLashes.Style style) {
        this.iconLook = icon;
        this.lash = style;
        return this;
    }

    /**
     * Makes {@code count} copies of {@code model} float round the weapon in hand ({@link HeldOrbiters}).
     *
     * @param radius how far from the weapon's line they circle, pixels
     * @param along  where along the weapon (its model z), pixels
     * @return this renderer
     */
    public WarriorWeaponRenderer orbiting(String model, int count, float radius, float along) {
        this.orbiterModel = model;
        this.orbiters = count;
        this.orbitRadius = radius;
        this.orbitZ = along;
        return this;
    }

    /**
     * Makes the weapon float in hand rather than rest in the fist: it bobs along its length by {@code bob} pixels
     * and turns round it at {@code spin} radians per tick.
     *
     * @return this renderer
     */
    public WarriorWeaponRenderer floating(float bob, float spin) {
        this.floatBob = bob;
        this.floatSpin = spin;
        return this;
    }

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light, int overlay) {
        LivingEntity holder = HOLDER.get();
        boolean handMode = mode.isFirstPerson() || mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND;
        if (holder == null || !handMode) {
            matrices.push();
            matrices.translate(0.5f, 0.5f, 0.5f);
            if (off != null) {
                matrices.push();
                showDiagonally(matrices, mode, off, true);
                WarriorModels.draw(off.id(), matrices, consumers, light, overlay);
                matrices.pop();
            }
            Look shown = iconLook != null ? iconLook : main;
            showDiagonally(matrices, mode, shown, false);
            if (detailed != null && shown == main) {
                detailed.draw(null, stack, matrices, consumers, light,
                        MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true));
            } else {
                WarriorModels.draw(shown.id(), matrices, consumers, light, overlay);
            }
            matrices.pop();
            return;
        }
        boolean leftMode = mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.FIRST_PERSON_LEFT_HAND;
        boolean offHand = leftMode == (holder.getMainArm() == Arm.RIGHT);
        boolean offHalf = offHand && off != null;
        Look look = offHalf ? off : main;
        boolean away = awayCheck != null && awayCheck.away(holder, offHalf);
        if (away) {
            if (awayLook == null) {
                return;
            }
            look = awayLook;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        float tickDelta = client.getRenderTickCounter().getTickDelta(true);
        boolean docked = restLook != null && dockedId != null && look == main
                && WarriorAnimations.move(holder, tickDelta) == null;
        if (docked) {
            look = restLook;
        }
        matrices.push();
        matrices.translate(0.5f, 0.5f, 0.5f);
        if (!mode.isFirstPerson()) {
            holdInFist(matrices, holder, offHalf);
        }
        float age = holder.age + tickDelta;
        if (floatBob != 0.0f || floatSpin != 0.0f) {
            matrices.push();
            matrices.translate(0.0f, 0.0f, MathHelper.sin(age * 0.1f) * floatBob * PIXEL);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotation(age * floatSpin));
            WarriorModels.draw(look.id(), matrices, consumers, light, overlay);
            matrices.pop();
        } else if (detailed != null && look == main) {
            detailed.draw(holder, stack, matrices, consumers, light, tickDelta);
        } else {
            WarriorModels.draw(look.id(), matrices, consumers, light, overlay);
        }
        if (orbiterModel != null && orbiters > 0) {
            HeldOrbiters.draw(orbiterModel, orbiters, orbitRadius, orbitZ, age, matrices, consumers);
        }
        if (docked) {
            matrices.push();
            matrices.translate(0.0f, 0.0f, -dockedZ * PIXEL);
            WarriorModels.draw(dockedId, matrices, consumers, light, overlay);
            matrices.pop();
        }
        float time = (holder.age + tickDelta) / 20.0f;
        VertexConsumer film = consumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
        float charge = WarriorAnimations.charge(holder, tickDelta);
        if (WarriorAnimations.charging(holder, tickDelta) && charge > 0.05f) {
            coreBubble(matrices, film, look, 0.12f + 0.3f * charge, 0.5f + 1.5f * charge,
                    charge >= 1.0f ? 1.0f : 0.6f, time);
        }
        WarriorAnimations.Playing flash = WarriorAnimations.flash(holder, tickDelta);
        if (flash != null && flash.move() == WarriorMove.CRIT) {
            float progress = flash.elapsed(holder, tickDelta) / 10.0f;
            coreBubble(matrices, film, look, 0.2f + 0.4f * progress, 3.0f, 1.5f * (1.0f - progress), time);
        }
        WarriorAnimations.Playing move = WarriorAnimations.move(holder, tickDelta);
        if (move != null && move.move() == WarriorMove.EQUIP) {
            float progress = move.elapsed(holder, tickDelta) / 16.0f;
            coreBubble(matrices, film, look, 0.1f + 0.35f * progress, 2.0f, 1.2f * (1.0f - progress), time);
        }
        if (lash != null) {
            WhipLashes.held(holder, lash, mode.isFirstPerson(), light, matrices, consumers);
        } else if (!away) {
            // A blade out on its chain leaves its own trail (ChainBladeRenderer); the handle left in hand none.
            slash(stack, holder, look, docked, offHalf, mode.isFirstPerson(), matrices, consumers);
        }
        matrices.pop();
    }

    /** Records the weapon for its swing trails and draws them. */
    private void slash(ItemStack stack, LivingEntity holder, Look look, boolean docked, boolean offHalf,
                       boolean firstPerson, MatrixStack matrices, VertexConsumerProvider consumers) {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean master = holder == client.player && WarriorMastery.level(WarriorInput.state().experience())
                >= WarriorMastery.MAX_LEVEL;
        String itemId = Registries.ITEM.getId(stack.getItem()).getPath();
        String anchors = docked ? CHAIN_DOCKED_ANCHORS : look.id();
        String dockedModel = docked ? dockedId : null;
        float dockedOffset = dockedZ * PIXEL;
        WeaponSlashes.held(holder, itemId, anchors, offHalf, firstPerson, master, matrices, consumers,
                (ghostMatrices, ghostConsumers, color) -> {
                    WarriorModels.drawGhost(look.id(), ghostMatrices, ghostConsumers, color);
                    if (dockedModel != null) {
                        ghostMatrices.push();
                        ghostMatrices.translate(0.0f, 0.0f, -dockedOffset);
                        WarriorModels.drawGhost(dockedModel, ghostMatrices, ghostConsumers, color);
                        ghostMatrices.pop();
                    }
                });
    }

    /** In third person: the grip ends up in the fist, turned as the holder's pose says. */
    private static void holdInFist(MatrixStack matrices, LivingEntity holder, boolean offHand) {
        matrices.translate(0.0f, -0.1125f, 0.084f);
        float[] grip = WarriorPoses.grip(holder, offHand);
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(grip[0]));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(grip[1]));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(grip[2]));
    }

    /**
     * Along the diagonal of the slot (or of the item frame, or on the ground), tip to the upper right (to the upper
     * left if {@code mirrored}, for a pair's second half), centred on the weapon's middle.
     */
    private static void showDiagonally(MatrixStack matrices, ModelTransformationMode mode, Look look,
                                       boolean mirrored) {
        float scale = switch (mode) {
            case FIXED -> look.guiScale() * 1.15f;
            case GROUND, HEAD -> look.guiScale() * 1.3f;
            default -> look.guiScale();
        };
        matrices.scale(scale, scale, scale);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(mirrored ? 45.0f : -45.0f));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0f));
        matrices.translate(0.0f, 0.0f, look.centerZ() * PIXEL);
    }

    /** A glowing bubble of energy around the weapon's core. */
    private static void coreBubble(MatrixStack matrices, VertexConsumer buffer, Look look, float radius,
                                   float shimmer, float alpha, float time) {
        if (alpha <= 0.0f) {
            return;
        }
        matrices.push();
        matrices.translate(0.0f, 0.0f, -look.coreZ() * PIXEL);
        Vector3f camera = new Matrix4f(matrices.peek().getPositionMatrix()).invert().transformPosition(new Vector3f());
        BubbleShell.Look bubble = new BubbleShell.Look(time, 0.03f, 0.02f, shimmer, alpha,
                new Vector3f(0.6f, 0.85f, 1.0f), 0.0f, true);
        BubbleShell.sphere(matrices.peek(), buffer, LightmapTextureManager.MAX_LIGHT_COORDINATE, camera,
                BubbleShell.Shape.round(radius), bubble, 10, 0.0f, 5);
        matrices.pop();
    }
}
