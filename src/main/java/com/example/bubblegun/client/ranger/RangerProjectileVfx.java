package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.fx.BubbleFX;
import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.tide.TideBowVfx;
import com.example.bubblegun.client.vfx.PerformanceManager;
import com.example.bubblegun.client.vfx.VfxCue;
import com.example.bubblegun.client.vfx.VfxPhase;
import com.example.bubblegun.client.vfx.VfxProfile;
import com.example.bubblegun.client.vfx.game.ProjectileTrailRenderer;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.client.vfx.game.VfxSubject;
import com.example.bubblegun.ranger.core.ImpactKind;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
import com.example.bubblegun.ranger.net.RangerImpactPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Dresses ranger projectiles from their visual profiles (docs/ranger/VFX.md): a projectile of a weapon with a
 * profile (or of a look with a base profile) gets its layered trail, its trail emitters and its flight phase when
 * it appears, and the phases of what the server says it did ({@link RangerImpactPayload}) where it did it. Projectiles
 * with no profile keep the older trails and bursts of {@link RangerEntityFx}.
 */
@Environment(EnvType.CLIENT)
public final class RangerProjectileVfx {

    /** Projectiles dressed from a profile (their bursts come from the server's reports, not their removal). */
    private static final Set<RangerProjectileEntity> DRESSED = Collections.newSetFromMap(new WeakHashMap<>());

    /** The suffix of a weapon's full-charge profile. */
    public static final String CHARGED = "_charged";

    private RangerProjectileVfx() {
    }

    /** The base profile of a projectile look. */
    public static String baseOf(ProjectileVisual visual) {
        return "base/" + switch (visual) {
            case FOAM_BOLT -> "bolt";
            case MINI_BUBBLE -> "bubble";
            case RAIL_BUBBLE -> "rail";
            case SINGULARITY_ORB -> "singularity";
            case TIDEBREAKER_SPEAR -> "harpoon";
            case BUBBLE_LANCE -> "gate_lance";
            case PRISMATIC_ORB -> "gate_prism";
            case ABYSSAL_SPHERE -> "gate_abyss";
            case FOAM_BOMB -> "gate_foam";
            case HOMING_BUBBLE -> "gate_homing";
            case CLUSTER_BUBBLE -> "gate_cluster";
            case TIDE_ARROW -> "tide_arrow";
            case PRISMATIC_TIDE -> "prismatic_tide";
            case ABYSSAL_PIERCE -> "abyssal_pierce";
            default -> visual.name().toLowerCase(Locale.ROOT);
        };
    }

    /**
     * A projectile's profile: its weapon's for its look ({@code <weapon>/<look>}: a split's mini bubbles, a portal's
     * spear), else its weapon's full charge's ({@code <weapon>_charged}) for a full charge, else its weapon's, else
     * its look's base, else null.
     */
    @Nullable
    public static VfxProfile profileOf(RangerProjectileEntity projectile) {
        VfxDirector director = VfxDirector.get();
        String forLook = projectile.weaponId() + "/" + projectile.visual().name().toLowerCase(Locale.ROOT);
        if (director.has(forLook)) {
            return director.profile(forLook);
        }
        String charged = projectile.weaponId() + CHARGED;
        if (RangerShotLooks.fullCharge(projectile) && director.has(charged)) {
            return director.profile(charged);
        }
        if (director.has(projectile.weaponId())) {
            return director.profile(projectile.weaponId());
        }
        String base = baseOf(projectile.visual());
        return director.has(base) ? director.profile(base) : null;
    }

    /**
     * Dresses a projectile that just appeared, if it has a profile.
     *
     * @param scale its drawn size (its scale with its weapon's and charge's looks)
     * @return whether it was dressed (the older trail must then be left off)
     */
    public static boolean start(RangerProjectileEntity projectile, float scale) {
        VfxProfile profile = profileOf(projectile);
        if (profile == null) {
            return false;
        }
        PerformanceManager.Priority priority = ProjectileTrailRenderer.priorityOf(projectile);
        ProjectileTrailRenderer.get().start(projectile, profile, scale, priority);
        for (VfxCue emitter : profile.trail().emitters()) {
            Identifier id = emitter.fx() == null ? null : Identifier.tryParse(emitter.fx());
            if (id != null && emitter.playsAt(FxEngine.get().settings().quality())) {
                BubbleFX.attachAura(projectile, id, FxParams.DEFAULT.withScale(emitter.scale() * scale)
                        .withTint(profile.color(emitter.tint())), RangerProjectileRenderer.TAIL);
            }
        }
        VfxDirector.get().start(profile, VfxPhase.FLIGHT, new VfxSubject(projectile, projectile.getPos(), null,
                null, projectile.getVelocity(), 1.0f, projectile.power(), priority, projectile.getOwner(), null));
        DRESSED.add(projectile);
        return true;
    }

    /** Whether a projectile is dressed from a profile (its burst then comes from the server's report). */
    public static boolean dressed(Entity projectile) {
        return projectile instanceof RangerProjectileEntity ranger && DRESSED.contains(ranger);
    }

    /** Plays what the server says a projectile did. */
    public static void onImpact(MinecraftClient client, RangerImpactPayload payload) {
        if (client.world == null) {
            return;
        }
        Entity entity = client.world.getEntityById(payload.projectile());
        if (!(entity instanceof RangerProjectileEntity projectile)) {
            return;
        }
        VfxProfile profile = profileOf(projectile);
        if (profile == null) {
            return;
        }
        ImpactKind kind = payload.impactKind();
        Entity target = payload.target() >= 0 ? client.world.getEntityById(payload.target()) : null;
        Vec3d at = new Vec3d(payload.x(), payload.y(), payload.z());
        Vec3d direction = new Vec3d(payload.dirX(), payload.dirY(), payload.dirZ());
        PerformanceManager.Priority priority = ProjectileTrailRenderer.priorityOf(projectile);
        VfxSubject subject = new VfxSubject(kind.fliesOn() ? projectile : null, at, target, null, direction,
                payload.targetSize() > 0.0f ? payload.targetSize() : 1.0f, projectile.power(), priority,
                projectile.getOwner(), null);
        VfxDirector director = VfxDirector.get();
        director.start(profile, VfxPhase.of(kind), subject);
        if (payload.has(RangerImpactPayload.EXPLODED) && kind != ImpactKind.EXPLODE) {
            director.start(profile, VfxPhase.EXPLODE, subject);
        }
        if (payload.has(RangerImpactPayload.EXPLODED)) {
            TidebreakerBlast.get().onBurst(projectile, at);
        }
        TideBowVfx.get().onImpact(projectile, at, direction, payload.has(RangerImpactPayload.EXPLODED));
        if (payload.has(RangerImpactPayload.SPLIT) && kind != ImpactKind.SPLIT) {
            director.start(profile, VfxPhase.SPLIT, subject);
        }
        if (!kind.fliesOn()) {
            director.start(profile, VfxPhase.RESIDUE, subject);
        }
    }

    /** Forgets everything (a world change). */
    public static void clear() {
        DRESSED.clear();
    }
}
