package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.AnimationParameters;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoArmorRenderer;
import com.example.bubblegun.client.geo.GeoParameter;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.geo.GeoStates;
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
 * {@code draw} (bows) or {@code charge} scrubbed frame by frame by the draw or charge reached; {@code fire},
 * {@code fire_charged} and {@code critical} on shots; {@code reload} (or {@code reload_empty}, or a crossbow's
 * {@code cock}) stretched to the reload's length; {@code inspect}, {@code mode_switch}, {@code special}, {@code jam},
 * {@code empty} and {@code equip} as they happen; {@code sprint} while sprinting. An animation a model lacks is
 * skipped. The weapon's position in the hand, its recoil and aim are not animated here: {@link RangerFirstPerson}
 * and {@link RangerPoses} do those.
 */
@Environment(EnvType.CLIENT)
public final class RangerWeaponAnimator implements GeoArmorRenderer.Animator {

    /** The bones recorded where they are drawn, for effects and the arms. */
    public static final Set<String> ANCHORS = Set.of(RangerFx.MUZZLE, RangerFx.EJECT, "grip_r", "grip_l");
    private static final float IDLE_FADE = 0.2f;
    private static final float SECONDS_PER_TICK = 0.05f;

    /** The shot and action each state last started, by their start ages, so each plays once. */
    private final Map<GeoStates.State, Float> startedShots = new WeakHashMap<>();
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
            return;
        }
        boolean bow = weapon.entry().category() == WeaponCategory.BOW;
        GeoAnimation pull = animation(id, bow ? "draw" : "charge");
        if (pull != null && RangerAnimations.charge(holder, tickDelta) != null) {
            controller.layer("pull").play(pull).timeFrom(bow ? GeoParameter.DRAW : GeoParameter.CHARGE,
                    pull.length()).weight(1.0f);
        } else {
            controller.layer("pull").stop();
        }

        RangerAnimations.Played shot = RangerAnimations.shot(holder, tickDelta);
        if (shot != null && !Float.valueOf(shot.age()).equals(startedShots.get(state))) {
            startedShots.put(state, shot.age());
            GeoAnimation fire = shot.event() == RangerEvent.FIRE_CHARGED && shot.power() >= 0.999f
                    ? first(id, "fire_charged", "fire") : animation(id, "fire");
            if (fire != null) {
                controller.layer("fire").play(fire).restart().weight(1.0f);
            }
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
        }
        GeoAnimation sprint = animation(id, "sprint");
        if (sprint != null) {
            controller.layer("sprint").play(sprint).weight(holder.isSprinting() ? 1.0f : 0.0f);
        }
    }

    @Override
    public Set<String> anchors(ItemStack stack) {
        return RangerHeld.of(stack) == null ? Set.of() : ANCHORS;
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
