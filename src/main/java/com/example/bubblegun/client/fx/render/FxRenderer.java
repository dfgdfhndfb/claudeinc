package com.example.bubblegun.client.fx.render;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxInstance;
import com.example.bubblegun.client.fx.FxSettings;
import com.example.bubblegun.client.fx.ParticlePool;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * Draws the effects: particles (sprites, iridescent bubbles, ribbon trails), flashes and distortion shapes, then
 * runs the post-processing. Particles are drawn in batches, one draw call per texture and blend mode: see-through
 * ones (bubbles, translucent sprites) first, then the ones that add light.
 *
 * <p>With the engine's own shaders (the normal case) bubbles are drawn as thin-film spheres, emissive things also go
 * into the bloom buffer and distortion shapes into the distortion buffer. With an Iris shader pack (or if the
 * shaders failed to load) everything is drawn with the game's plain textured shader: bubbles use a pre-drawn bubble
 * texture, glow becomes a soft halo sprite and distortion becomes faint ripple sprites.
 */
@Environment(EnvType.CLIENT)
public final class FxRenderer {

    private static final Identifier SOFT = Identifier.of("bubblegun", "textures/fx/soft.png");
    private static final Identifier RING = Identifier.of("bubblegun", "textures/fx/ring.png");
    private static final Identifier BUBBLE = Identifier.of("bubblegun", "textures/fx/bubble.png");

    private static final int MATERIAL_ADDITIVE = 0;
    private static final int MATERIAL_EMISSIVE = 1;
    private static final int MATERIAL_IRIDESCENT = 2;
    private static final int MATERIAL_TRANSLUCENT = 3;
    private static final int MATERIAL_SHELL = 4;
    private static final int MATERIAL_SHELL_HEX = 5;
    private static final int SHAPE_SPHERE = 0;
    private static final int SHAPE_CYLINDER = 1;
    private static final int SHAPE_RING = 2;
    private static final int SHAPE_RING_WAVE = 3;
    private static final int MAX_PARAMETER = 32767;
    private static final float HALO_SIZE = 2.6f;
    private static final float HALO_ALPHA = 0.3f;
    /** Soap film thickness of geometry bubbles (projectile shells), nanometres: the engine's bubbles' default. */
    private static final float FILM_THICKNESS = 380.0f;
    private static final Vector3f UP = new Vector3f(0.0f, 1.0f, 0.0f);
    private static final Vector3f EAST = new Vector3f(1.0f, 0.0f, 0.0f);
    private static final Vector3f SOUTH = new Vector3f(0.0f, 0.0f, 1.0f);

    /** Which particles a batch draws. */
    private enum Group {
        /** Bubbles and translucent sprites, blended over the scene. */
        SEE_THROUGH,
        /** Additive and emissive sprites, ribbons and flashes, added to the scene. */
        LIGHT,
        /** Only what glows, for the bloom buffer. */
        GLOW
    }

    /** Geometry sources drawn with the particles ({@link #addGeometry}). */
    private static final List<FxGeometry> GEOMETRY = new CopyOnWriteArrayList<>();

    private final FxPostProcessor post = new FxPostProcessor();
    private final GeometryWriter geometryWriter = new GeometryWriter();
    private final Map<String, Identifier> textures = new HashMap<>();
    private final List<Identifier> batch = new ArrayList<>();
    private final Vector3f right = new Vector3f();
    private final Vector3f up = new Vector3f();
    private final Vector3f flatRight = new Vector3f();
    private final float[] trailA = new float[3];
    private final float[] trailB = new float[3];
    private final float[] aim = new float[3];
    private final Vector3f back = new Vector3f();
    private final BlockPos.Mutable lightCursor = new BlockPos.Mutable();
    private final Supplier<ShaderProgram> particleShader = FxShaders::particle;
    private final Supplier<ShaderProgram> distortionShader = FxShaders::distortion;
    private final Supplier<ShaderProgram> plainShader = GameRenderer::getPositionTexColorProgram;
    private double cameraX;
    private double cameraY;
    private double cameraZ;
    private float rangeSquared;
    private boolean custom;
    private boolean halos;
    private boolean ripples;
    private boolean shaderPack;
    private @Nullable ClientWorld world;

    /** Hands the post-processing to model surfaces' glow layer. */
    /** Adds geometry drawn with the effects from now on (once per source, at start-up). */
    public static void addGeometry(FxGeometry source) {
        if (source != null && !GEOMETRY.contains(source)) {
            GEOMETRY.add(source);
        }
    }

    public FxRenderer() {
        FxFrame.bind(post);
    }

    /**
     * Opens the frame before the world is drawn (the {@code START} world render event), so glowing model surfaces
     * can draw into the bloom buffer while the world is drawn.
     *
     * @param settings the player's settings
     * @param time     running seconds, for the surfaces' shimmer and waves
     */
    public void startFrame(FxSettings settings, float time) {
        FxFrame.worldStarted();
        FxShaders.setSurfaceTime(time);
        MinecraftClient client = MinecraftClient.getInstance();
        boolean pack = FxCompat.shaderPackActive();
        if (pack != shaderPack) {
            shaderPack = pack;
            post.release();
        }
        if (client.world == null || pack || !settings.bloom()) {
            return;
        }
        post.prepareFrame(client.getFramebuffer(), true, settings.quality().bloomPasses(),
                settings.distortionActive());
    }

    /** Marks the end of the world's drawing (the {@code END} world render event). */
    public void endFrame() {
        FxFrame.worldEnded();
    }

    /**
     * Draws a frame's effects. Call after the world is drawn, with the camera's view already applied to the
     * model-view matrix (the {@code LAST} world render event).
     *
     * @param camera     the camera
     * @param pool       the particles
     * @param instances  the playing effects
     * @param settings   the player's settings
     * @param time       running seconds, for shader animation
     * @param aberration how far colours split now (0..1)
     * @param vignette   how dark the edges are now (0..1)
     */
    public void render(Camera camera, ParticlePool pool, List<FxInstance> instances, FxSettings settings,
                       float time, float aberration, float vignette) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld currentWorld = client.world;
        if (currentWorld == null) {
            return;
        }
        world = currentWorld;
        boolean pack = FxCompat.shaderPackActive();
        if (pack != shaderPack) {
            shaderPack = pack;
            post.release();
        }
        boolean pulse = aberration > 0.0f || vignette > 0.0f;
        boolean particles = settings.particles() && pool.size() > 0;
        if (!particles && instances.isEmpty() && !pulse && !post.glowWaiting() && !anyGeometry()) {
            post.cancelFrame();
            return;
        }
        Framebuffer scene = client.getFramebuffer();
        Vec3d position = camera.getPos();
        cameraX = position.x;
        cameraY = position.y;
        cameraZ = position.z;
        float range = settings.quality().range();
        rangeSquared = range * range;
        Quaternionf rotation = camera.getRotation();
        right.set(1.0f, 0.0f, 0.0f).rotate(rotation);
        up.set(0.0f, 1.0f, 0.0f).rotate(rotation);
        right.cross(up, back);
        flatRight.set(right.x, 0.0f, right.z);
        if (flatRight.lengthSquared() < 1.0e-6f) {
            flatRight.set(1.0f, 0.0f, 0.0f);
        }
        flatRight.normalize();

        boolean wantPost = !pack && (settings.bloom() || settings.distortionActive() || pulse);
        boolean postRunning = wantPost
                && post.begin(scene, settings.bloom(), settings.quality().bloomPasses(), settings.distortionActive());
        if (!wantPost) {
            post.release();
        }
        custom = !pack && FxShaders.particle() != null;
        halos = settings.bloom() && !post.bloomActive();
        ripples = settings.distortion() && (pack || post.broken());

        scene.beginWrite(false);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        setParticleUniforms(time, 0.0f);
        RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);
        drawGroup(Group.SEE_THROUGH, pool, instances, settings.particles());
        RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
        drawGroup(Group.LIGHT, pool, instances, settings.particles());

        if (post.bloomActive() && custom) {
            post.beginBloom();
            RenderSystem.blendFunc(GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE);
            setParticleUniforms(time, 1.0f);
            drawGroup(Group.GLOW, pool, instances, settings.particles());
            setParticleUniforms(time, 0.0f);
            post.beginScene();
        }
        ShaderProgram distortion = FxShaders.distortion();
        if (post.distortionActive() && distortion != null) {
            post.beginDistortion();
            RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE,
                    GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE);
            set(distortion, "FxTime", time);
            set(distortion, "ScreenSize", scene.textureWidth, scene.textureHeight);
            drawDistortions(instances);
            post.beginScene();
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        if (postRunning) {
            post.finish(aberration, vignette);
        }
        RenderSystem.setShaderTexture(0, 0);
    }

    /** Whether post-processing gave up for this session after a driver error. */
    public boolean postBroken() {
        return post.broken();
    }

    /** Frees the post-processing buffers (the game is closing, or effects were switched off). */
    public void release() {
        post.release();
    }

    // ---------------------------------------------------------------------------------------------------------
    // Particles
    // ---------------------------------------------------------------------------------------------------------

    private void drawGroup(Group group, ParticlePool pool, List<FxInstance> instances, boolean particles) {
        batch.clear();
        if (particles) {
            for (int slot = 0; slot < pool.size(); slot++) {
                FxEffect.Particle particle = pool.definition(slot);
                if (in(group, particle.look().material()) && !batch.contains(texture(particle))) {
                    batch.add(texture(particle));
                }
            }
        }
        boolean flashes = group != Group.SEE_THROUGH && anyFlash(instances);
        boolean soft = flashes || (group == Group.LIGHT && halos) || (group == Group.SEE_THROUGH && ripples);
        if (soft && !batch.contains(SOFT)) {
            batch.add(SOFT);
        }
        if (group == Group.SEE_THROUGH && ripples && !batch.contains(RING)) {
            batch.add(RING);
        }
        for (Identifier texture : batch) {
            boolean softBatch = texture.equals(SOFT);
            boolean ringBatch = texture.equals(RING);
            BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, format());
            if (particles) {
                for (int slot = 0; slot < pool.size(); slot++) {
                    FxEffect.Particle particle = pool.definition(slot);
                    FxEffect.Material material = particle.look().material();
                    if (in(group, material) && texture(particle).equals(texture)) {
                        if (particle.kind() == FxEffect.Kind.RIBBON) {
                            ribbon(buffer, pool, slot, group);
                        } else {
                            sprite(buffer, pool, slot, group, 1.0f, 1.0f);
                        }
                    }
                    if (softBatch && group == Group.LIGHT && halos && material == FxEffect.Material.EMISSIVE
                            && particle.kind() != FxEffect.Kind.RIBBON) {
                        sprite(buffer, pool, slot, group, HALO_SIZE, HALO_ALPHA);
                    }
                }
            }
            if (softBatch && flashes) {
                for (FxInstance instance : instances) {
                    flash(buffer, instance, group);
                }
            }
            if (group == Group.SEE_THROUGH && ripples && (softBatch || ringBatch)) {
                for (FxInstance instance : instances) {
                    ripples(buffer, instance, ringBatch);
                }
            }
            draw(buffer, texture, custom ? particleShader : plainShader);
        }
        drawGeometry(group);
    }

    private static boolean anyGeometry() {
        for (FxGeometry source : GEOMETRY) {
            if (source.hasGeometry()) {
                return true;
            }
        }
        return false;
    }

    /** Draws the registered geometry of this pass's materials with the soft texture. */
    private void drawGeometry(Group group) {
        if (!anyGeometry()) {
            return;
        }
        for (boolean films : new boolean[] {false, true}) {
            if (films && !in(group, FxEffect.Material.IRIDESCENT)) {
                continue;
            }
            BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, format());
            geometryWriter.begin(group, buffer, films);
            for (FxGeometry source : GEOMETRY) {
                if (source.hasGeometry()) {
                    source.emit(geometryWriter);
                }
            }
            geometryWriter.end();
            draw(buffer, films ? BUBBLE : SOFT, custom ? particleShader : plainShader);
        }
    }

    /** Writes geometry pieces of one pass into its buffer, camera-relative, beyond the range left out. */
    private final class GeometryWriter implements FxGeometry.Writer {
        private Group group = Group.LIGHT;
        private @Nullable BufferBuilder buffer;
        /** Whether this pass writes soap films (bubble texture) rather than soft shapes. */
        private boolean films;

        void begin(Group pass, BufferBuilder target, boolean filmPass) {
            group = pass;
            buffer = target;
            films = filmPass;
        }

        void end() {
            buffer = null;
        }

        /** How much of its size and opacity geometry keeps this far (camera-relative) from the camera. */
        private float near(float x, float y, float z) {
            return ScreenGuard.near((float) Math.sqrt(x * x + y * y + z * z));
        }

        @Override
        public boolean accepts(FxEffect.Material material) {
            return buffer != null && in(group, material) && (!films || material == FxEffect.Material.IRIDESCENT);
        }

        @Override
        public void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by,
                            double bz, float widthB, int colorB, FxEffect.Material material, float glow) {
            BufferBuilder target = buffer;
            if (target == null || films || !in(group, material)) {
                return;
            }
            float x0 = (float) (ax - cameraX);
            float y0 = (float) (ay - cameraY);
            float z0 = (float) (az - cameraZ);
            float x1 = (float) (bx - cameraX);
            float y1 = (float) (by - cameraY);
            float z1 = (float) (bz - cameraZ);
            if (x0 * x0 + y0 * y0 + z0 * z0 > rangeSquared) {
                return;
            }
            float dx = x1 - x0;
            float dy = y1 - y0;
            float dz = z1 - z0;
            float sx = dy * z0 - dz * y0;
            float sy = dz * x0 - dx * z0;
            float sz = dx * y0 - dy * x0;
            float length = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (!(length > 1.0e-6f)) {
                return;
            }
            float nearA = near(x0, y0, z0);
            float nearB = near(x1, y1, z1);
            float wa = Math.max(0.0f, widthA) * nearA * 0.5f / length;
            float wb = Math.max(0.0f, widthB) * nearB * 0.5f / length;
            int fadedA = withAlpha(colorA, ((colorA >>> 24) / 255.0f) * nearA);
            int fadedB = withAlpha(colorB, ((colorB >>> 24) / 255.0f) * nearB);
            int kind = material(material);
            int strength = parameter(glow * 100.0f);
            vertex(target, x0 - sx * wa, y0 - sy * wa, z0 - sz * wa, 0.0f, 0.5f, fadedA, kind, strength, 0, 0, 0.0f);
            vertex(target, x0 + sx * wa, y0 + sy * wa, z0 + sz * wa, 1.0f, 0.5f, fadedA, kind, strength, 0, 0, 0.0f);
            vertex(target, x1 + sx * wb, y1 + sy * wb, z1 + sz * wb, 1.0f, 0.5f, fadedB, kind, strength, 0, 0, 0.0f);
            vertex(target, x1 - sx * wb, y1 - sy * wb, z1 - sz * wb, 0.0f, 0.5f, fadedB, kind, strength, 0, 0, 0.0f);
        }

        @Override
        public void glow(double x, double y, double z, float size, int color, FxEffect.Material material,
                         float glow) {
            BufferBuilder target = buffer;
            if (target == null || films || !in(group, material)) {
                return;
            }
            float rx = (float) (x - cameraX);
            float ry = (float) (y - cameraY);
            float rz = (float) (z - cameraZ);
            if (rx * rx + ry * ry + rz * rz > rangeSquared) {
                return;
            }
            float distance = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
            float keep = ScreenGuard.near(distance);
            float half = Math.max(0.0f, size) * keep * 0.5f;
            float opacity = keep * ScreenGuard.cover(half, distance);
            quad(target, rx, ry, rz, half, withAlpha(color, ((color >>> 24) / 255.0f) * opacity), material(material),
                    parameter(glow * 100.0f));
        }

        @Override
        public void bubble(double x, double y, double z, float size, int color, float seed) {
            BufferBuilder target = buffer;
            if (target == null || !films || !in(group, FxEffect.Material.IRIDESCENT) || !(size > 0.0f)
                    || (color >>> 24) == 0) {
                return;
            }
            float rx = (float) (x - cameraX);
            float ry = (float) (y - cameraY);
            float rz = (float) (z - cameraZ);
            if (rx * rx + ry * ry + rz * rz > rangeSquared) {
                return;
            }
            float keep = near(rx, ry, rz);
            float half = size * keep * 0.5f;
            color = withAlpha(color, ((color >>> 24) / 255.0f) * keep);
            int kind = material(FxEffect.Material.IRIDESCENT);
            int thickness = parameter(FILM_THICKNESS);
            int shimmer = parameter(100.0f);
            float tilt = Float.isFinite(seed) ? seed * 2.0f - 1.0f : 0.0f;
            float ux = right.x * half;
            float uy = right.y * half;
            float uz = right.z * half;
            float vx = up.x * half;
            float vy = up.y * half;
            float vz = up.z * half;
            vertex(target, rx - ux - vx, ry - uy - vy, rz - uz - vz, 0.0f, 1.0f, color, kind, 0, thickness, shimmer,
                    tilt, 0.0f, 0.0f);
            vertex(target, rx + ux - vx, ry + uy - vy, rz + uz - vz, 1.0f, 1.0f, color, kind, 0, thickness, shimmer,
                    tilt, 0.0f, 0.0f);
            vertex(target, rx + ux + vx, ry + uy + vy, rz + uz + vz, 1.0f, 0.0f, color, kind, 0, thickness, shimmer,
                    tilt, 0.0f, 0.0f);
            vertex(target, rx - ux + vx, ry - uy + vy, rz - uz + vz, 0.0f, 0.0f, color, kind, 0, thickness, shimmer,
                    tilt, 0.0f, 0.0f);
        }
    }

    private static boolean in(Group group, FxEffect.Material material) {
        return switch (group) {
            case SEE_THROUGH -> material == FxEffect.Material.IRIDESCENT || material == FxEffect.Material.TRANSLUCENT;
            case LIGHT -> material == FxEffect.Material.ADDITIVE || material == FxEffect.Material.EMISSIVE;
            case GLOW -> material == FxEffect.Material.EMISSIVE;
        };
    }

    private Identifier texture(FxEffect.Particle particle) {
        if (particle.look().material() == FxEffect.Material.IRIDESCENT) {
            // The bubble shader draws the film itself; the plain shader needs the pre-drawn bubble.
            return custom ? SOFT : BUBBLE;
        }
        return textures.computeIfAbsent(particle.look().texture(), FxRenderer::parseTexture);
    }

    private static Identifier parseTexture(String name) {
        Identifier id = Identifier.tryParse(name);
        return id != null ? id : SOFT;
    }

    private static boolean anyFlash(List<FxInstance> instances) {
        for (FxInstance instance : instances) {
            if (instance.flashProgress() >= 0.0f) {
                return true;
            }
        }
        return false;
    }

    /** A camera-facing quad for one particle; {@code grow} and {@code fade} make its halo. */
    private void sprite(BufferBuilder buffer, ParticlePool pool, int slot, Group group, float grow, float fade) {
        FxEffect.Particle particle = pool.definition(slot);
        FxEffect.Look look = particle.look();
        float t = pool.progress(slot);
        float half = look.size().at(t) * pool.scale(slot) * 0.5f * grow;
        if (!(half > 0.0f)) {
            return;
        }
        float x = (float) (pool.worldX(slot) - cameraX);
        float y = (float) (pool.worldY(slot) - cameraY);
        float z = (float) (pool.worldZ(slot) - cameraZ);
        if (x * x + y * y + z * z > rangeSquared) {
            return;
        }
        int color = multiply(look.color().argbAt(t), pool.tint(slot));
        float alpha = ((color >>> 24) / 255.0f) * look.alpha().at(t) * pool.fadeAlpha(slot) * fade;
        if (particle.kind() != FxEffect.Kind.SHELL) {
            // A flash, a puff of foam or a blast at the player's own muzzle must not white out the view. Shells are
            // left alone: a shield round the player is meant to wrap the view.
            alpha *= ScreenGuard.cover(half, (float) Math.sqrt(x * x + y * y + z * z));
        }
        if (alpha < 0.004f) {
            return;
        }
        if (group == Group.SEE_THROUGH) {
            color = darken(color, brightness(pool.worldX(slot), pool.worldY(slot), pool.worldZ(slot)));
        }
        color = withAlpha(color, alpha);
        boolean round = particle.kind() == FxEffect.Kind.BUBBLE || particle.kind() == FxEffect.Kind.SHELL;
        float angle = round || fade < 1.0f ? 0.0f : pool.angle(slot);
        float cos = (float) Math.cos(angle) * half;
        float sin = (float) Math.sin(angle) * half;
        float rx = right.x * cos + up.x * sin;
        float ry = right.y * cos + up.y * sin;
        float rz = right.z * cos + up.z * sin;
        float ux = up.x * cos - right.x * sin;
        float uy = up.y * cos - right.y * sin;
        float uz = up.z * cos - right.z * sin;
        int material = fade < 1.0f ? MATERIAL_ADDITIVE : material(look.material());
        int glow = parameter(look.glow() * 100.0f);
        int thickness = parameter(look.thickness());
        int shimmer = parameter(look.shimmer() * 100.0f);
        float normalX = pool.seed(slot) * 2.0f - 1.0f;
        float normalY = 0.0f;
        float normalZ = 0.0f;
        if (particle.kind() == FxEffect.Kind.SHELL && fade >= 1.0f && custom) {
            // A shield: the w slot carries its progress, the normal where its ripple starts, in view space.
            material = look.pattern() == FxEffect.Pattern.HEX ? MATERIAL_SHELL_HEX : MATERIAL_SHELL;
            shimmer = parameter(t * 1000.0f);
            pool.direction(slot, aim);
            normalX = aim[0] * right.x + aim[1] * right.y + aim[2] * right.z;
            normalY = aim[0] * up.x + aim[1] * up.y + aim[2] * up.z;
            normalZ = aim[0] * back.x + aim[1] * back.y + aim[2] * back.z;
        }
        vertex(buffer, x - rx - ux, y - ry - uy, z - rz - uz, 0.0f, 1.0f, color, material, glow, thickness, shimmer,
                normalX, normalY, normalZ);
        vertex(buffer, x + rx - ux, y + ry - uy, z + rz - uz, 1.0f, 1.0f, color, material, glow, thickness, shimmer,
                normalX, normalY, normalZ);
        vertex(buffer, x + rx + ux, y + ry + uy, z + rz + uz, 1.0f, 0.0f, color, material, glow, thickness, shimmer,
                normalX, normalY, normalZ);
        vertex(buffer, x - rx + ux, y - ry + uy, z - rz + uz, 0.0f, 0.0f, color, material, glow, thickness, shimmer,
                normalX, normalY, normalZ);
    }

    /** A strip through the particle's trail, narrowing and fading towards the tail. */
    private void ribbon(BufferBuilder buffer, ParticlePool pool, int slot, Group group) {
        int points = pool.trailLength(slot);
        if (points < 2) {
            return;
        }
        FxEffect.Particle particle = pool.definition(slot);
        FxEffect.Look look = particle.look();
        float t = pool.progress(slot);
        int color = multiply(look.color().argbAt(t), pool.tint(slot));
        float alpha = ((color >>> 24) / 255.0f) * look.alpha().at(t) * pool.fadeAlpha(slot);
        float width = particle.ribbonWidth() * pool.scale(slot) * 0.5f;
        if (alpha < 0.004f || !(width > 0.0f)) {
            return;
        }
        int material = material(look.material());
        int glow = parameter(look.glow() * 100.0f);
        float last = points - 1;
        pool.trailPoint(slot, 0, trailA, 0);
        for (int index = 0; index < points - 1; index++) {
            pool.trailPoint(slot, index + 1, trailB, 0);
            float ax = (float) (trailA[0] - cameraX);
            float ay = (float) (trailA[1] - cameraY);
            float az = (float) (trailA[2] - cameraZ);
            float bx = (float) (trailB[0] - cameraX);
            float by = (float) (trailB[1] - cameraY);
            float bz = (float) (trailB[2] - cameraZ);
            // Sideways: across the segment and across the line of sight.
            float dx = bx - ax;
            float dy = by - ay;
            float dz = bz - az;
            float sx = dy * az - dz * ay;
            float sy = dz * ax - dx * az;
            float sz = dx * ay - dy * ax;
            float length = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (length > 1.0e-6f && ax * ax + ay * ay + az * az <= rangeSquared) {
                float near = 1.0f - index / last;
                float far = 1.0f - (index + 1) / last;
                // Close to the camera a ribbon narrows and fades, or a spiral at the muzzle would sweep the view.
                float keepA = ScreenGuard.near((float) Math.sqrt(ax * ax + ay * ay + az * az));
                float keepB = ScreenGuard.near((float) Math.sqrt(bx * bx + by * by + bz * bz));
                float wa = width * near * keepA / length;
                float wb = width * far * keepB / length;
                int colorA = withAlpha(color, alpha * near * keepA);
                int colorB = withAlpha(color, alpha * far * keepB);
                float va = index / last;
                float vb = (index + 1) / last;
                vertex(buffer, ax - sx * wa, ay - sy * wa, az - sz * wa, 0.0f, va, colorA, material, glow, 0, 0, 0.0f);
                vertex(buffer, ax + sx * wa, ay + sy * wa, az + sz * wa, 1.0f, va, colorA, material, glow, 0, 0, 0.0f);
                vertex(buffer, bx + sx * wb, by + sy * wb, bz + sz * wb, 1.0f, vb, colorB, material, glow, 0, 0, 0.0f);
                vertex(buffer, bx - sx * wb, by - sy * wb, bz - sz * wb, 0.0f, vb, colorB, material, glow, 0, 0, 0.0f);
            }
            trailA[0] = trailB[0];
            trailA[1] = trailB[1];
            trailA[2] = trailB[2];
        }
    }

    /** An effect's flash: a large soft glowing quad, and its halo when bloom cannot run. */
    private void flash(BufferBuilder buffer, FxInstance instance, Group group) {
        FxEffect.Flash flash = instance.effect().flash();
        float progress = instance.flashProgress();
        if (flash == null || progress < 0.0f) {
            return;
        }
        float x = instance.x() - (float) cameraX;
        float y = instance.y() - (float) cameraY;
        float z = instance.z() - (float) cameraZ;
        if (x * x + y * y + z * z > rangeSquared) {
            return;
        }
        float scale = instance.params().scale();
        int color = multiply(flash.color().argbAt(progress), instance.params().tint());
        float half = flash.size().at(progress) * scale * 0.5f;
        // A flash at the player's own muzzle would otherwise fill the view: it keeps the light a normal one adds.
        float distance = (float) Math.sqrt(x * x + y * y + z * z);
        float opacity = (color >>> 24) / 255.0f;
        if (group == Group.LIGHT && halos) {
            quad(buffer, x, y, z, half * HALO_SIZE,
                    withAlpha(color, opacity * HALO_ALPHA * ScreenGuard.cover(half * HALO_SIZE, distance)),
                    MATERIAL_ADDITIVE, 100);
        }
        quad(buffer, x, y, z, half, withAlpha(color, opacity * ScreenGuard.cover(half, distance)), MATERIAL_EMISSIVE,
                parameter(flash.glow() * 100.0f));
    }

    /** Stand-ins for distortion when it cannot run: faint rings for waves, a faint haze for spheres. */
    private void ripples(BufferBuilder buffer, FxInstance instance, boolean rings) {
        List<FxEffect.Distortion> distortions = instance.effect().distortions();
        for (int index = 0; index < distortions.size(); index++) {
            FxEffect.Distortion distortion = distortions.get(index);
            float progress = instance.distortionProgress(index);
            boolean ring = distortion.shape() == FxEffect.DistortionShape.RING
                    || distortion.shape() == FxEffect.DistortionShape.RING_WAVE;
            if (progress < 0.0f || ring != rings || distortion.shape() == FxEffect.DistortionShape.CYLINDER) {
                continue;
            }
            float scale = instance.params().scale();
            float strength = distortion.strength().at(progress) * instance.params().strength();
            float alpha = Math.min(0.35f, strength * 2.0f) * (1.0f - progress);
            float half = distortion.radius().at(progress) * scale;
            if (alpha < 0.004f || !(half > 0.0f)) {
                continue;
            }
            float x = instance.x() + distortion.offset(0) * scale - (float) cameraX;
            float y = instance.y() + distortion.offset(1) * scale - (float) cameraY;
            float z = instance.z() + distortion.offset(2) * scale - (float) cameraZ;
            float size = ring ? half + distortion.width() * scale * 0.5f : half;
            float guarded = alpha * ScreenGuard.cover(size, (float) Math.sqrt(x * x + y * y + z * z));
            quad(buffer, x, y, z, size, withAlpha(0xFFFFFFFF, guarded), MATERIAL_TRANSLUCENT, 100);
        }
    }

    // ---------------------------------------------------------------------------------------------------------
    // Distortion
    // ---------------------------------------------------------------------------------------------------------

    private void drawDistortions(List<FxInstance> instances) {
        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS,
                VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
        for (FxInstance instance : instances) {
            List<FxEffect.Distortion> distortions = instance.effect().distortions();
            for (int index = 0; index < distortions.size(); index++) {
                float progress = instance.distortionProgress(index);
                if (progress >= 0.0f) {
                    distortion(buffer, instance, distortions.get(index), progress);
                }
            }
        }
        draw(buffer, SOFT, distortionShader);
    }

    private void distortion(BufferBuilder buffer, FxInstance instance, FxEffect.Distortion distortion,
                            float progress) {
        float scale = instance.params().scale();
        float radius = distortion.radius().at(progress) * scale;
        float strength = distortion.strength().at(progress) * instance.params().strength();
        if (!(radius > 0.0f) || !(strength > 0.0f)) {
            return;
        }
        float x = instance.x() + distortion.offset(0) * scale - (float) cameraX;
        float y = instance.y() + distortion.offset(1) * scale - (float) cameraY;
        float z = instance.z() + distortion.offset(2) * scale - (float) cameraZ;
        if (x * x + y * y + z * z > rangeSquared) {
            return;
        }
        float band = distortion.width() * scale * 0.5f;
        // A ripple at the player's own muzzle spans the whole view and would bend all of it: keep it a ripple.
        strength *= ScreenGuard.cover(radius + band, (float) Math.sqrt(x * x + y * y + z * z));
        int power = parameter(strength * 10000.0f);
        if (power == 0) {
            return;
        }
        int noise = Math.round(Math.max(0.0f, Math.min(1.0f, distortion.noise())) * 255.0f);
        int color = 0xFF000000 | (noise << 16);
        // A fixed number per playing effect, so neighbouring distortions shimmer out of step.
        float seed = Math.floorMod(System.identityHashCode(instance), 1000) / 500.0f - 1.0f;
        switch (distortion.shape()) {
            case SPHERE -> facing(buffer, x, y, z, radius, radius, right, up, color, power, SHAPE_SPHERE, 0, 0, seed);
            case CYLINDER -> facing(buffer, x, y, z, radius, Math.max(band, 0.05f), flatRight, UP, color, power,
                    SHAPE_CYLINDER, 0, 0, seed);
            case RING_WAVE -> {
                float half = radius + band;
                facing(buffer, x, y, z, half, half, right, up, color, power, SHAPE_RING_WAVE,
                        parameter(radius / half * 1000.0f), parameter(band / half * 1000.0f), seed);
            }
            case RING -> {
                float half = radius + band;
                facing(buffer, x, y, z, half, half, EAST, SOUTH, color, power, SHAPE_RING,
                        parameter(radius / half * 1000.0f), parameter(band / half * 1000.0f), seed);
            }
        }
    }

    /** A quad centred on a point, spanning {@code across} along one axis and {@code along} the other. */
    private static void facing(BufferBuilder buffer, float x, float y, float z, float across, float along,
                               Vector3f axisA, Vector3f axisB, int color, int power, int shape, int centre,
                               int halfWidth, float seed) {
        float ax = axisA.x * across;
        float ay = axisA.y * across;
        float az = axisA.z * across;
        float bx = axisB.x * along;
        float by = axisB.y * along;
        float bz = axisB.z * along;
        distortionVertex(buffer, x - ax - bx, y - ay - by, z - az - bz, 0.0f, 0.0f, color, power, shape, centre,
                halfWidth, seed);
        distortionVertex(buffer, x + ax - bx, y + ay - by, z + az - bz, 1.0f, 0.0f, color, power, shape, centre,
                halfWidth, seed);
        distortionVertex(buffer, x + ax + bx, y + ay + by, z + az + bz, 1.0f, 1.0f, color, power, shape, centre,
                halfWidth, seed);
        distortionVertex(buffer, x - ax + bx, y - ay + by, z - az + bz, 0.0f, 1.0f, color, power, shape, centre,
                halfWidth, seed);
    }

    private static void distortionVertex(BufferBuilder buffer, float x, float y, float z, float u, float v,
                                         int color, int power, int shape, int centre, int halfWidth, float seed) {
        buffer.vertex(x, y, z).color(color).texture(u, v).overlay(power, shape).light(centre, halfWidth)
                .normal(seed, 0.0f, 0.0f);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Vertices
    // ---------------------------------------------------------------------------------------------------------

    private VertexFormat format() {
        return custom ? VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL
                : VertexFormats.POSITION_TEXTURE_COLOR;
    }

    /** A camera-facing square with no spin. */
    private void quad(BufferBuilder buffer, float x, float y, float z, float half, int color, int material,
                      int glow) {
        if (!(half > 0.0f) || (color >>> 24) == 0) {
            return;
        }
        float rx = right.x * half;
        float ry = right.y * half;
        float rz = right.z * half;
        float ux = up.x * half;
        float uy = up.y * half;
        float uz = up.z * half;
        vertex(buffer, x - rx - ux, y - ry - uy, z - rz - uz, 0.0f, 1.0f, color, material, glow, 0, 0, 0.0f);
        vertex(buffer, x + rx - ux, y + ry - uy, z + rz - uz, 1.0f, 1.0f, color, material, glow, 0, 0, 0.0f);
        vertex(buffer, x + rx + ux, y + ry + uy, z + rz + uz, 1.0f, 0.0f, color, material, glow, 0, 0, 0.0f);
        vertex(buffer, x - rx + ux, y - ry + uy, z - rz + uz, 0.0f, 0.0f, color, material, glow, 0, 0, 0.0f);
    }

    private void vertex(BufferBuilder buffer, float x, float y, float z, float u, float v, int color, int material,
                        int glow, int thickness, int shimmer, float seed) {
        vertex(buffer, x, y, z, u, v, color, material, glow, thickness, shimmer, seed, 0.0f, 0.0f);
    }

    private void vertex(BufferBuilder buffer, float x, float y, float z, float u, float v, int color, int material,
                        int glow, int thickness, int shimmer, float normalX, float normalY, float normalZ) {
        if (custom) {
            buffer.vertex(x, y, z).color(color).texture(u, v).overlay(material, glow).light(thickness, shimmer)
                    .normal(normalX, normalY, normalZ);
        } else {
            buffer.vertex(x, y, z).texture(u, v).color(color);
        }
    }

    private static void draw(BufferBuilder buffer, Identifier texture, Supplier<ShaderProgram> shader) {
        BuiltBuffer built = buffer.endNullable();
        if (built == null) {
            return;
        }
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(shader);
        BufferRenderer.drawWithGlobalProgram(built);
    }

    private void setParticleUniforms(float time, float pass) {
        ShaderProgram program = FxShaders.particle();
        if (program != null) {
            set(program, "FxTime", time);
            set(program, "FxPass", pass);
        }
    }

    private static void set(ShaderProgram program, String name, float value) {
        GlUniform uniform = program.getUniform(name);
        if (uniform != null) {
            uniform.set(value);
        }
    }

    private static void set(ShaderProgram program, String name, float x, float y) {
        GlUniform uniform = program.getUniform(name);
        if (uniform != null) {
            uniform.set(x, y);
        }
    }

    private static int material(FxEffect.Material material) {
        return switch (material) {
            case ADDITIVE -> MATERIAL_ADDITIVE;
            case EMISSIVE -> MATERIAL_EMISSIVE;
            case IRIDESCENT -> MATERIAL_IRIDESCENT;
            case TRANSLUCENT -> MATERIAL_TRANSLUCENT;
        };
    }

    private static int parameter(float value) {
        if (!Float.isFinite(value)) {
            return 0;
        }
        return Math.max(0, Math.min(MAX_PARAMETER, Math.round(value)));
    }

    /** How lit a point is, 0.15..1, from the block and sky light there. */
    private float brightness(float x, float y, float z) {
        ClientWorld current = world;
        if (current == null) {
            return 1.0f;
        }
        lightCursor.set(x, y, z);
        int packed = WorldRenderer.getLightmapCoordinates(current, lightCursor);
        float block = LightmapTextureManager.getBlockLightCoordinates(packed) / 15.0f;
        float daylight = 1.0f - current.getAmbientDarkness() / 11.0f * 0.85f;
        float sky = LightmapTextureManager.getSkyLightCoordinates(packed) / 15.0f * daylight;
        return 0.15f + 0.85f * Math.max(block, sky);
    }

    /** Multiplies two 0xAARRGGBB colours channel by channel. */
    private static int multiply(int first, int second) {
        if (second == 0xFFFFFFFF) {
            return first;
        }
        int alpha = ((first >>> 24) * (second >>> 24) + 127) / 255;
        int red = (((first >> 16) & 0xFF) * ((second >> 16) & 0xFF) + 127) / 255;
        int green = (((first >> 8) & 0xFF) * ((second >> 8) & 0xFF) + 127) / 255;
        int blue = ((first & 0xFF) * (second & 0xFF) + 127) / 255;
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private static int darken(int color, float amount) {
        int red = Math.round(((color >> 16) & 0xFF) * amount);
        int green = Math.round(((color >> 8) & 0xFF) * amount);
        int blue = Math.round((color & 0xFF) * amount);
        return (color & 0xFF000000) | (red << 16) | (green << 8) | blue;
    }

    private static int withAlpha(int color, float alpha) {
        int value = Math.round(Math.max(0.0f, Math.min(1.0f, alpha)) * 255.0f);
        return (value << 24) | (color & 0xFFFFFF);
    }
}
