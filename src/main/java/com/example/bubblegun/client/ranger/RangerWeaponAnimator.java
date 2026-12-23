package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.AnimationParameters;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoArmorRenderer;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoParameter;
import com.example.bubblegun.client.geo.GeoPose;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.geo.GeoStates;
import com.example.bubblegun.client.geo.LoopMode;
import com.example.bubblegun.ranger.core.FireController;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.core.WeaponCategory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Animates a ranger weapon's mechanisms (its model's {@code animation.ranger.<id>.*}, DESIGN.md section 6) for
 * whoever holds it, from what the weapon does ({@link RangerAnimations}) and its parameters: {@code idle} always;
 * {@code draw} (bows) or {@code charge} scrubbed frame by frame by the draw or charge reached, and over a bow's draw
 * its {@code draw_hold} loop if it has one, faded in over the last fifth of the draw; {@code fire},
 * {@code fire_charged} and {@code critical} on shots; {@code reload} (or {@code reload_empty}, or a crossbow's
 * {@code cock}) stretched to the reload's length; {@code inspect}, {@code mode_switch}, {@code special}, {@code jam},
 * {@code empty} and {@code equip} as they happen; {@code sprint} while sprinting. An animation a model lacks is
 * skipped. The weapon's position in the hand, its recoil and aim are not animated here: {@link RangerFirstPerson}
 * and {@link RangerPoses} do those.
 *
 * <p>The models' own conventions (DESIGN.md section 6.1): a bow's {@code draw} stays bound to the draw while the
 * bow is in hand (0 is the string at rest with no arrow); a crossbow's shots hold their spent last frame until
 * {@code cock} or {@code reload} starts, which drops the shot's layer (a crossbow with more bolts loaded cocks
 * itself once the spent pose is reached); a revolver's cylinder ({@code cylinder}) keeps the turn of every shot
 * and dry click, the code carrying the total between them.
 */
@Environment(EnvType.CLIENT)
public final class RangerWeaponAnimator implements GeoArmorRenderer.Animator {

    /** The bones recorded where they are drawn, for effects and the arms. */
    public static final Set<String> ANCHORS = Set.of(RangerFx.MUZZLE, RangerFx.EJECT, "grip_r", "grip_l");
    private static final float IDLE_FADE = 0.2f;
    /** Bones a bow's draw reveals stage by stage, hidden whenever it is not in hand. */
    private static final String STAGE_PREFIX = "stage_";
    /** Bones a bow's special unfolds, hidden but while the special plays. */
    private static final String UNFOLD_PREFIX = "unfold_";
    /**
     * A bow's {@code draw_hold} loop (what it does while held at full draw) weighs nothing below this much draw and
     * fully at a full draw: its weight is {@code (draw - HOLD_FROM) / (1 - HOLD_FROM)}.
     */
    private static final float HOLD_FROM = 0.8f;
    private static final float HOLD_WEIGHT_SCALE = 1.0f / (1.0f - HOLD_FROM);
    private static final float HOLD_WEIGHT_OFFSET = -HOLD_FROM * HOLD_WEIGHT_SCALE;
    private static final float SECONDS_PER_TICK = 0.05f;

    /** One chamber of a revolver's cylinder, radians (its shot animation turns it this far, about z). */
    private static final float CHAMBER_TURN = (float) Math.toRadians(-60.0);
    private static final float FULL_TURN = (float) (Math.PI * 2.0);
    private static final float TICKS_PER_SECOND = 20.0f;

    /** The shot and action each state last started, by their start ages, so each plays once. */
    private final Map<GeoStates.State, Float> startedShots = new WeakHashMap<>();
    /** How many chamber turns each state's cylinder has made (shots and dry clicks started). */
    private final Map<GeoStates.State, Integer> chamberTurns = new WeakHashMap<>();
    private final Map<GeoStates.State, Float> startedCriticals = new WeakHashMap<>();
    private final Map<GeoStates.State, Float> startedActions = new WeakHashMap<>();

    @Override
    public void animate(GeoStates.State state, LivingEntity holder, ItemStack stack) {
        RangerHeld.Weapon weapon = RangerHeld.of(stack);
        if (weapon == null) {
            return;
        }
        float tickDelta = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true);
        String id = weapon.id();
        AnimationController controller = state.controller();
        AnimationParameters parameters = state.parameters();
        boolean held = RangerHeld.held(holder) == weapon;
        setParameters(parameters, weapon, holder, held, tickDelta);

        GeoAnimation idle = animation(id, "idle");
        if (idle != null) {
            controller.play(idle, IDLE_FADE);
        }
        if (!held) {
            controller.layer("pull").stop();
            controller.layer("pull_hold").stop();
            return;
        }
        boolean bow = weapon.entry().category() == WeaponCategory.BOW;
        GeoAnimation pull = animation(id, bow ? "draw" : "charge");
        if (pull != null && (bow || RangerAnimations.charge(holder, tickDelta) != null)) {
            controller.layer("pull").play(pull).timeFrom(bow ? GeoParameter.DRAW : GeoParameter.CHARGE,
                    pull.length()).weight(1.0f);
        } else {
            controller.layer("pull").stop();
        }
        GeoAnimation hold = bow ? animation(id, "draw_hold") : null;
        if (hold != null) {
            controller.layer("pull_hold").play(hold).weightFrom(GeoParameter.DRAW, HOLD_WEIGHT_SCALE,
                    HOLD_WEIGHT_OFFSET);
        } else {
            controller.layer("pull_hold").stop();
        }

        RangerAnimations.Played shot = RangerAnimations.shot(holder, tickDelta);
        if (shot != null && !Float.valueOf(shot.age()).equals(startedShots.get(state))) {
            startedShots.put(state, shot.age());
            GeoAnimation fire = shot.event() == RangerEvent.FIRE_CHARGED && shot.power() >= 0.999f
                    ? first(id, "fire_charged", "fire") : animation(id, "fire");
            if (fire != null) {
                controller.layer("fire").play(fire).restart().weight(1.0f);
            }
            chamberTurns.merge(state, 1, Integer::sum);
        }
        RangerAnimations.Played critical = RangerAnimations.critical(holder, tickDelta);
        if (critical != null && !Float.valueOf(critical.age()).equals(startedCriticals.get(state))) {
            startedCriticals.put(state, critical.age());
            GeoAnimation flare = animation(id, "critical");
            if (flare != null) {
                controller.layer("critical").play(flare).restart().weight(1.0f);
            }
        }
        RangerAnimations.Played action = RangerAnimations.action(holder, tickDelta);
        if (action != null && !Float.valueOf(action.age()).equals(startedActions.get(state))) {
            startedActions.put(state, action.age());
            startAction(controller, weapon, action);
            if (action.event() == RangerEvent.EMPTY) {
                chamberTurns.merge(state, 1, Integer::sum);
            }
        } else if (action == null && weapon.entry().category() == WeaponCategory.CROSSBOW) {
            cockWhenSpent(controller, weapon, holder, startedShots.get(state), tickDelta);
        }
        GeoAnimation sprint = animation(id, "sprint");
        if (sprint != null) {
            controller.layer("sprint").play(sprint).weight(holder.isSprinting() ? 1.0f : 0.0f);
        }
    }

    @Override
    public void adjust(GeoPose pose, GeoModel model, LivingEntity wearer, ItemStack stack) {
        GeoStates.State shown = GeoStates.of(wearer, model);
        boolean held = RangerHeld.held(wearer) == RangerHeld.of(stack);
        // Draw stages are shown by the draw while the bow is in hand; the special's structure only by the special.
        hideRevealed(pose, model, !held, !held || !isSpecial(shown.controller()));
        int cylinder = model.boneIndex("cylinder");
        if (cylinder < 0) {
            return;
        }
        AnimationController controller = shown.controller();
        int turns = chamberTurns.getOrDefault(shown, 0);
        // The turn an animation is making now is its own; the code carries those already made.
        boolean turning = controller.layer("fire").animation() != null || isEmptyClick(controller);
        int made = Math.max(0, turning ? turns - 1 : turns);
        pose.rotate(cylinder, 0.0f, 0.0f, (made * CHAMBER_TURN) % FULL_TURN);
    }

    @Override
    public void still(GeoPose pose, GeoModel model, ItemStack stack) {
        hideRevealed(pose, model, true, true);
    }

    /**
     * Hides the parts only an animation reveals: a bow's draw stages ({@link #STAGE_PREFIX}) and the structure its
     * special unfolds ({@link #UNFOLD_PREFIX}), each when asked.
     */
    private static void hideRevealed(GeoPose pose, GeoModel model, boolean stages, boolean unfolded) {
        if (!stages && !unfolded) {
            return;
        }
        for (int index = 0; index < model.boneCount(); index++) {
            String name = model.bone(index).name();
            if (stages && name.startsWith(STAGE_PREFIX) || unfolded && name.startsWith(UNFOLD_PREFIX)) {
                pose.setVisible(index, false);
            }
        }
    }

    /** Whether the action layer plays a special. */
    private static boolean isSpecial(AnimationController controller) {
        GeoAnimation playing = controller.layer("action").animation();
        return playing != null && playing.name().endsWith(".special");
    }

    @Override
    public Set<String> anchors(ItemStack stack) {
        return RangerHeld.of(stack) == null ? Set.of() : ANCHORS;
    }

    /** Whether the action layer is playing a dry click (which turns a revolver's cylinder). */
    private static boolean isEmptyClick(AnimationController controller) {
        GeoAnimation playing = controller.layer("action").animation();
        return playing != null && playing.name().endsWith(".empty");
    }

    /**
     * A crossbow with bolts still loaded cocks itself once its shot has reached its spent pose: the shot's layer is
     * dropped and {@code cock} plays (a crossbow left empty waits for its reload instead).
     */
    private static void cockWhenSpent(AnimationController controller, RangerHeld.Weapon weapon, LivingEntity holder,
                                      @Nullable Float shotAge, float tickDelta) {
        GeoAnimation spent = controller.layer("fire").animation();
        if (spent == null || shotAge == null || spent.loop() != LoopMode.HOLD_ON_LAST_FRAME) {
            return;
        }
        float elapsed = (holder.age + tickDelta - shotAge) / TICKS_PER_SECOND;
        if (elapsed < spent.length()) {
            return;
        }
        FireController local = holder == MinecraftClient.getInstance().player ? RangerInput.controller() : null;
        boolean loaded = local != null ? local.magazine() > 0 && !local.reloading() : weapon.spec().magazine() > 1;
        if (!loaded) {
            return;
        }
        GeoAnimation cock = animation(weapon.id(), "cock");
        controller.layer("fire").stop();
        controller.layer("critical").stop();
        if (cock != null) {
            controller.layer("action").play(cock).restart().weight(1.0f).speed(1.0f);
        }
    }

    /** Starts the animation of an action, stretched to its length when it has one (a reload). */
    private static void startAction(AnimationController controller, RangerHeld.Weapon weapon,
                                    RangerAnimations.Played action) {
        String id = weapon.id();
        GeoAnimation animation = switch (action.event()) {
            case RELOAD_START -> {
                if (weapon.entry().category() == WeaponCategory.CROSSBOW) {
                    yield first(id, "cock", "reload");
                }
                yield action.variant() == 1 ? first(id, "reload_empty", "reload") : animation(id, "reload");
            }
            case INSPECT -> animation(id, "inspect");
            case MODE_SWITCH, AMMO_SWITCH -> animation(id, "mode_switch");
            case SPECIAL -> first(id, "special", "fire_charged");
            case JAM -> animation(id, "jam");
            case EMPTY -> animation(id, "empty");
            case EQUIP -> animation(id, "equip");
            default -> null;
        };
        if (action.event() == RangerEvent.RELOAD_START && weapon.entry().category() == WeaponCategory.CROSSBOW) {
            // A crossbow's spent shot pose holds until it is cocked or reloaded.
            controller.layer("fire").stop();
            controller.layer("critical").stop();
        }
        AnimationController.Layer layer = controller.layer("action");
        if (animation == null) {
            layer.stop();
            return;
        }
        float seconds = action.length() * SECONDS_PER_TICK;
        boolean stretched = action.event() == RangerEvent.RELOAD_START && animation.length() > 0.0f && seconds > 0.0f;
        layer.play(animation).restart().weight(1.0f).speed(stretched ? animation.length() / seconds : 1.0f);
    }

    private static void setParameters(AnimationParameters parameters, RangerHeld.Weapon weapon,
                                      LivingEntity holder, boolean held, float tickDelta) {
        float charge = held ? RangerAnimations.chargeProgress(holder, tickDelta) : 0.0f;
        parameters.set(GeoParameter.DRAW, charge);
        parameters.set(GeoParameter.CHARGE, charge);
        RangerAnimations.Played reload = held ? RangerAnimations.action(holder, RangerEvent.RELOAD_START, tickDelta)
                : null;
        parameters.set(GeoParameter.RELOAD, reload == null ? 0.0f : reload.progress(holder, tickDelta));
        boolean local = holder == MinecraftClient.getInstance().player && held;
        FireController controller = local ? RangerInput.controller() : null;
        if (controller != null) {
            parameters.set(GeoParameter.MAGAZINE, controller.magazine() / (float) Math.max(1,
                    controller.magazineSize()));
            parameters.set(GeoParameter.MODE, controller.modeIndex());
            parameters.set(GeoParameter.AIM, RangerView.aim(tickDelta));
            parameters.set(GeoParameter.ENERGY, RangerInput.state().energy());
        } else {
            parameters.set(GeoParameter.MAGAZINE, 1.0f);
            parameters.set(GeoParameter.AIM, 0.0f);
        }
    }

    /** The first of two animations the weapon has, or null if it has neither. */
    @Nullable
    private static GeoAnimation first(String id, String preferred, String fallback) {
        GeoAnimation animation = animation(id, preferred);
        return animation != null ? animation : animation(id, fallback);
    }

    @Nullable
    private static GeoAnimation animation(String id, String name) {
        return GeoResources.animation(RangerModels.animation(id, name));
    }
}
