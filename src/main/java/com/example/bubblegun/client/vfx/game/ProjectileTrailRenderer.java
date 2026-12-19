package com.example.bubblegun.client.vfx.game;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.vfx.EffectPool;
import com.example.bubblegun.client.vfx.PerformanceManager;
import com.example.bubblegun.client.vfx.TrailGeometry;
import com.example.bubblegun.client.vfx.TrailPath;
import com.example.bubblegun.client.vfx.VfxProfile;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws projectile trails from their profiles' layers ({@link TrailGeometry}), and the shells round flying
 * projectiles, in the effects engine's passes, so they glow and blend like its particles. Each trail keeps its
 * projectile's path in a pooled {@link TrailPath}; once the projectile is gone its layers fade out at their own pace
 * and the path goes back to the pool. How many trails draw at once, how smooth they are and how much detail far ones
 * keep come from the quality setting's budget.
 */
@Environment(EnvType.CLIENT)
public final class ProjectileTrailRenderer implements FxGeometry {

    /** Paths kept for reuse. */
    private static final int POOL_CAPACITY = 192;
    /** Shots of others within this distance count as nearby (more room in the budget), blocks. */
    private static final double NEARBY = 24.0;

    private static final ProjectileTrailRenderer INSTANCE = new ProjectileTrailRenderer();

    private final List<Trail> trails = new ArrayList<>();
    private final EffectPool<TrailPath> paths = new EffectPool<>("trail paths", () -> new TrailPath(64),
            path -> path.reset(path.capacity()), POOL_CAPACITY);
    private final Adapter adapter = new Adapter();
    private float now;

    /** One projectile's trail. */
    private static final class Trail {
        @Nullable
        private Entity projectile;
        private VfxProfile profile = VfxProfile.EMPTY;
        @Nullable
        private TrailPath path;
        private float scale;
        private PerformanceManager.Priority priority = PerformanceManager.Priority.FAR;
        private boolean alive;
        private float endedAt;
        private double headX;
        private double headY;
        private double headZ;
    }

    private ProjectileTrailRenderer() {
    }

    /** The renderer. */
    public static ProjectileTrailRenderer get() {
        return INSTANCE;
    }

    /** Whose a projectile is, for the budget: the player's own, someone's nearby, or far away. */
    public static PerformanceManager.Priority priorityOf(Entity projectile) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (projectile instanceof ProjectileEntity owned
                && owned.getOwner() != null && owned.getOwner() == client.player) {
            return PerformanceManager.Priority.OWN;
        }
        if (client.gameRenderer != null
                && projectile.squaredDistanceTo(client.gameRenderer.getCamera().getPos()) <= NEARBY * NEARBY) {
            return PerformanceManager.Priority.NEARBY;
        }
        return PerformanceManager.Priority.FAR;
    }

    /**
     * Starts drawing a projectile's trail (nothing if its profile has no trail layers, or the budget is full of
     * more important trails).
     *
     * @param scale the projectile's size
     */
    public void start(Entity projectile, VfxProfile profile, float scale, PerformanceManager.Priority priority) {
        if (profile.trail().layers().isEmpty() || tracking(projectile)) {
            return;
        }
        PerformanceManager performance = VfxDirector.get().performance();
        PerformanceManager.Admission admission = performance.admit(priority, trails.size(),
                performance.budget().trails(), lowestPriority());
        if (admission == PerformanceManager.Admission.REFUSE) {
            return;
        }
        if (admission == PerformanceManager.Admission.EVICT_LOWEST) {
            evictLowest();
        }
        Trail trail = new Trail();
        trail.projectile = projectile;
        trail.profile = profile;
        trail.path = paths.acquire();
        trail.path.reset(performance.budget().trailPoints());
        trail.scale = Float.isFinite(scale) && scale > 0.0f ? scale : 1.0f;
        trail.priority = priority;
        trail.alive = true;
        Vec3d position = projectile.getPos();
        trail.headX = position.x;
        trail.headY = position.y;
        trail.headZ = position.z;
        trail.path.add(position.x, position.y, position.z, now);
        trails.add(trail);
    }

    /** Records where every flying projectile is and lets go of trails that have faded; call once a frame. */
    public void frame(float clock, float tickDelta) {
        now = clock;
        for (int index = trails.size() - 1; index >= 0; index--) {
            Trail trail = trails.get(index);
            TrailPath path = trail.path;
            if (path == null) {
                trails.remove(index);
                continue;
            }
            Entity projectile = trail.projectile;
            if (trail.alive && (projectile == null || projectile.isRemoved())) {
                trail.alive = false;
                trail.endedAt = now;
                trail.projectile = null;
            }
            if (trail.alive && projectile != null) {
                Vec3d head = projectile.getLerpedPos(tickDelta);
                trail.headX = head.x;
                trail.headY = head.y;
                trail.headZ = head.z;
                path.add(head.x, head.y, head.z, now);
            }
            float keep = Math.max(trail.profile.trail().length(), TrailGeometry.lingers(trail.profile.trail()));
            path.trim(now, keep);
            if (!trail.alive && now - trail.endedAt > TrailGeometry.lingers(trail.profile.trail())) {
                release(index);
            }
        }
    }

    @Override
    public boolean hasGeometry() {
        return !trails.isEmpty();
    }

    @Override
    public void emit(FxGeometry.Writer writer) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.gameRenderer == null) {
            return;
        }
        Vec3d camera = client.gameRenderer.getCamera().getPos();
        FxQuality quality = FxEngine.get().settings().quality();
        PerformanceManager performance = VfxDirector.get().performance();
        adapter.target = writer;
        for (Trail trail : trails) {
            TrailPath path = trail.path;
            if (path == null || path.size() == 0) {
                continue;
            }
            float distance = (float) Math.sqrt(squaredDistance(camera, trail));
            PerformanceManager.Detail detail = performance.detail(distance, trail.priority);
            TrailGeometry.Frame frame = trail.alive
                    ? new TrailGeometry.Frame(now, trail.headX, trail.headY, trail.headZ, trail.scale, detail,
                    quality, performance.budget().afterimages())
                    : new TrailGeometry.Frame(now, Double.NaN, Double.NaN, Double.NaN, trail.scale, detail, quality,
                    performance.budget().afterimages());
            TrailGeometry.draw(path, trail.profile, frame, adapter);
            if (trail.alive && detail != PerformanceManager.Detail.MINIMAL) {
                shells(writer, trail);
            }
        }
        adapter.target = null;
    }

    /**
     * The profile's shells round a flying projectile: films shimmer like the engine's bubbles, the rest glow; each
     * swells with its pulse and wobbles at its own rate, so layered shells never move as one.
     */
    private void shells(FxGeometry.Writer writer, Trail trail) {
        List<VfxProfile.Shell> shells = trail.profile.shells();
        for (int index = 0; index < shells.size(); index++) {
            VfxProfile.Shell shell = shells.get(index);
            if (!writer.accepts(shell.material())) {
                continue;
            }
            double phase = Math.PI * 2.0 * shell.hertz() * now;
            double swell = 1.0 + shell.pulse() * Math.sin(phase) + shell.wobble() * Math.sin(phase * 1.7 + index);
            float size = (float) (shell.radius() * 2.0 * trail.scale * Math.max(0.2, swell));
            int color = TrailGeometry.fadeColor(trail.profile.color(shell.tint(), now), shell.alpha());
            if (shell.material() == FxEffect.Material.IRIDESCENT) {
                writer.bubble(trail.headX, trail.headY, trail.headZ, size, color, (index * 0.37f + 0.1f) % 1.0f);
            } else {
                writer.glow(trail.headX, trail.headY, trail.headZ, size, color, shell.material(),
                        TrailGeometry.GLOW);
            }
        }
    }

    /** Stops every trail (a world change); every path goes back to the pool. */
    public void clear() {
        for (int index = trails.size() - 1; index >= 0; index--) {
            release(index);
        }
    }

    /** Trails drawn now (flying and fading). */
    public int count() {
        return trails.size();
    }

    /** The pooled paths. */
    public EffectPool<TrailPath> paths() {
        return paths;
    }

    private boolean tracking(Entity projectile) {
        for (Trail trail : trails) {
            if (trail.projectile == projectile) {
                return true;
            }
        }
        return false;
    }

    private void release(int index) {
        Trail trail = trails.remove(index);
        if (trail.path != null) {
            paths.release(trail.path);
            trail.path = null;
        }
        trail.projectile = null;
    }

    private PerformanceManager.Priority lowestPriority() {
        PerformanceManager.Priority lowest = PerformanceManager.Priority.SPECIAL;
        for (Trail trail : trails) {
            if (trail.priority.ordinal() < lowest.ordinal()) {
                lowest = trail.priority;
            }
        }
        return lowest;
    }

    /** Lets go of the oldest trail of the lowest priority (a fading one first). */
    private void evictLowest() {
        PerformanceManager.Priority lowest = lowestPriority();
        int choice = -1;
        for (int index = 0; index < trails.size(); index++) {
            Trail trail = trails.get(index);
            if (trail.priority == lowest && (choice < 0 || !trail.alive)) {
                choice = index;
                if (!trail.alive) {
                    break;
                }
            }
        }
        if (choice >= 0) {
            release(choice);
        }
    }

    private static double squaredDistance(Vec3d camera, Trail trail) {
        double dx = trail.headX - camera.x;
        double dy = trail.headY - camera.y;
        double dz = trail.headZ - camera.z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Passes the trail geometry on to the effects engine's writer. */
    private static final class Adapter implements TrailGeometry.Writer {
        @Nullable
        private FxGeometry.Writer target;

        @Override
        public void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by,
                            double bz, float widthB, int colorB, FxEffect.Material material, float glow) {
            FxGeometry.Writer writer = target;
            if (writer != null && writer.accepts(material)) {
                writer.segment(ax, ay, az, widthA, colorA, bx, by, bz, widthB, colorB, material, glow);
            }
        }

        @Override
        public void glow(double x, double y, double z, float size, int color, FxEffect.Material material,
                         float glow) {
            FxGeometry.Writer writer = target;
            if (writer != null && writer.accepts(material)) {
                writer.glow(x, y, z, size, color, material, glow);
            }
        }
    }
}
