package com.example.bubblegun.client.fx.render;

import com.example.bubblegun.BubbleGunMod;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Post-processing for one frame, in four steps.
 * <ol>
 *   <li>{@link #prepareFrame}, before the world is drawn: the bloom and distortion buffers are made ready and
 *       cleared.</li>
 *   <li>While the world is drawn, glowing model surfaces (armour channels) are drawn into the bloom buffer too, by
 *       their glow render layer ({@link #beginGeometryBloom}), against the depth drawn so far.</li>
 *   <li>{@link #begin}, after the world: the buffers get the finished scene's depth, so walls hide glows and
 *       ripples behind them; the particle renderer draws emissive things into the bloom buffer
 *       ({@link #beginBloom}) and distortion shapes into the distortion buffer ({@link #beginDistortion}).</li>
 *   <li>{@link #finish}: the bloom buffer is blurred by halving it several times and doubling it back up (a dual
 *       filter), the scene is copied, and one final pass draws the copy back, pushed by the distortion, with the
 *       glow added and the screen pulses (colour split, dark edges) on top.</li>
 * </ol>
 * Frames where nothing glows, bends or pulses skip the final pass entirely.
 *
 * <p>If the graphics driver refuses the depth copy (another mod changed the main framebuffer's format), the error is
 * logged once and post-processing stays off for the session; effects keep drawing with their stand-ins.
 */
@Environment(EnvType.CLIENT)
public final class FxPostProcessor {

    /** The largest push the distortion buffer stores, as a share of the screen (matches fx_distortion.fsh). */
    public static final float MAX_OFFSET = 0.08f;
    /** How strongly the blurred glow is added, before dividing by the number of blur levels it sums. */
    public static final float BLOOM_STRENGTH = 1.6f;

    private static final int MAX_ERRORS_DRAINED = 16;

    private final FxTargets targets = new FxTargets();
    private @Nullable Framebuffer main;
    private boolean broken;
    private boolean frameOpen;
    private boolean bloomActive;
    private boolean distortionActive;
    private boolean bloomDrawn;
    private boolean distortionDrawn;
    private int bloomPasses;

    /** Whether post-processing gave up for this session after a driver error. */
    public boolean broken() {
        return broken;
    }

    /**
     * Opens a frame before the world is drawn: the buffers are made ready at the screen's size and cleared, so
     * model surfaces drawn with the world can glow into the bloom buffer ({@link #beginGeometryBloom}).
     *
     * @param scene      the main framebuffer
     * @param bloom      whether bloom is wanted
     * @param passes     how many blur levels bloom uses
     * @param distortion whether distortion is wanted
     * @return whether post-processing runs this frame
     */
    public boolean prepareFrame(Framebuffer scene, boolean bloom, int passes, boolean distortion) {
        main = scene;
        bloomDrawn = false;
        distortionDrawn = false;
        frameOpen = false;
        int width = scene.textureWidth;
        int height = scene.textureHeight;
        boolean usable = !broken && FxShaders.postReady() && width > 0 && height > 0;
        bloomActive = usable && bloom && passes > 0;
        distortionActive = usable && distortion;
        if (!usable) {
            return false;
        }
        bloomPasses = passes;
        targets.prepare(width, height, bloomActive, passes, distortionActive);
        SimpleFramebuffer bloomTarget = targets.bloom();
        if (bloomTarget != null) {
            bloomTarget.clear(MinecraftClient.IS_SYSTEM_MAC);
        }
        SimpleFramebuffer distortionTarget = targets.distortion();
        if (distortionTarget != null) {
            distortionTarget.clear(MinecraftClient.IS_SYSTEM_MAC);
        }
        frameOpen = true;
        scene.beginWrite(false);
        return true;
    }

    /**
     * Starts the effects' own drawing after the world: opens the frame if {@link #prepareFrame} did not, and gives
     * the bloom and distortion buffers the finished scene's depth (keeping what model surfaces already drew).
     *
     * @param scene      the main framebuffer
     * @param bloom      whether bloom is wanted
     * @param passes     how many blur levels bloom uses
     * @param distortion whether distortion is wanted
     * @return whether post-processing runs this frame (if not, nothing should be drawn into its buffers)
     */
    public boolean begin(Framebuffer scene, boolean bloom, int passes, boolean distortion) {
        boolean sameSize = targets.sceneCopyMatches(scene.textureWidth, scene.textureHeight);
        // Normally the frame was opened before the world was drawn; if not (or the window changed size since),
        // nothing has glowed into the buffers yet, so opening it now loses nothing.
        if ((!frameOpen || main != scene || !sameSize) && !prepareFrame(scene, bloom, passes, distortion)) {
            return false;
        }
        drainErrors();
        SimpleFramebuffer bloomTarget = targets.bloom();
        if (bloomTarget != null) {
            bloomTarget.copyDepthFrom(scene);
        }
        SimpleFramebuffer distortionTarget = targets.distortion();
        if (distortionTarget != null) {
            distortionTarget.copyDepthFrom(scene);
        }
        checkDriver();
        scene.beginWrite(false);
        return !broken;
    }

    /**
     * Points drawing at the bloom buffer for model surfaces drawn with the world (the glow render layer's start).
     * Outside an open frame (a model drawn in a menu, or bloom off) colour writes are switched off instead, so
     * the glow pass draws nothing.
     *
     * @return whether the bloom buffer is bound (if not, {@link #endGeometryBloom} turns colour writes back on)
     */
    public boolean beginGeometryBloom() {
        SimpleFramebuffer bloomTarget = targets.bloom();
        Framebuffer scene = main;
        if (!frameOpen || !bloomActive || bloomTarget == null || scene == null || broken) {
            RenderSystem.colorMask(false, false, false, false);
            return false;
        }
        drainErrors();
        bloomTarget.copyDepthFrom(scene);
        checkDriver();
        if (broken) {
            RenderSystem.colorMask(false, false, false, false);
            return false;
        }
        bloomTarget.beginWrite(false);
        bloomDrawn = true;
        return true;
    }

    /** Ends {@link #beginGeometryBloom}: points drawing back at the scene, or turns colour writes back on. */
    public void endGeometryBloom(boolean bound) {
        if (!bound) {
            RenderSystem.colorMask(true, true, true, true);
            return;
        }
        if (main != null) {
            main.beginWrite(false);
        }
    }

    /** Logs and gives up for the session if the driver refused a depth copy. */
    private void checkDriver() {
        int error = GL11.glGetError();
        if (error != GL11.GL_NO_ERROR) {
            BubbleGunMod.LOGGER.error("Bubble Gun effects: the graphics driver refused to copy the scene's depth "
                    + "(GL error {}); post-processing is off until the game restarts", error);
            broken = true;
            release();
            bloomActive = false;
            distortionActive = false;
            frameOpen = false;
        }
    }

    /** Whether model surfaces glowed into the bloom buffer this frame, so the final pass is needed. */
    public boolean glowWaiting() {
        return frameOpen && bloomDrawn;
    }

    /** Closes a frame that drew nothing (nothing to blur or composite). */
    public void cancelFrame() {
        frameOpen = false;
        bloomDrawn = false;
    }

    /** Whether bloom runs this frame. */
    public boolean bloomActive() {
        return bloomActive;
    }

    /** Whether distortion runs this frame. */
    public boolean distortionActive() {
        return distortionActive;
    }

    /** Points drawing at the bloom buffer. Only call when {@link #bloomActive()}. */
    public void beginBloom() {
        SimpleFramebuffer bloomTarget = targets.bloom();
        if (bloomTarget == null) {
            throw new IllegalStateException("bloom is not running this frame");
        }
        bloomTarget.beginWrite(false);
        bloomDrawn = true;
    }

    /** Points drawing at the distortion buffer. Only call when {@link #distortionActive()}. */
    public void beginDistortion() {
        SimpleFramebuffer distortionTarget = targets.distortion();
        if (distortionTarget == null) {
            throw new IllegalStateException("distortion is not running this frame");
        }
        distortionTarget.beginWrite(false);
        distortionDrawn = true;
    }

    /** Points drawing back at the scene. */
    public void beginScene() {
        if (main != null) {
            main.beginWrite(false);
        }
    }

    /**
     * Ends the frame: blurs the glow and draws the final pass, if anything needs it. Leaves the scene's framebuffer
     * bound with the usual state (depth test and writes on, blending off).
     *
     * @param aberration how far colours split now (0..1)
     * @param vignette   how dark the edges are now (0..1)
     */
    public void finish(float aberration, float vignette) {
        boolean open = frameOpen;
        frameOpen = false;
        Framebuffer scene = main;
        if (scene == null) {
            return;
        }
        ShaderProgram composite = FxShaders.composite();
        boolean pulse = aberration > 0.0f || vignette > 0.0f;
        boolean glow = bloomActive && bloomDrawn;
        boolean bend = distortionActive && distortionDrawn;
        if (!open || broken || composite == null || !targets.allocated() || !(glow || bend || pulse)) {
            scene.beginWrite(false);
            return;
        }
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        SimpleFramebuffer blurred = glow ? blur() : null;
        SimpleFramebuffer copy = targets.sceneCopy();
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, scene.fbo);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.fbo);
        GlStateManager._glBlitFrameBuffer(0, 0, scene.textureWidth, scene.textureHeight, 0, 0, copy.textureWidth,
                copy.textureHeight, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        scene.beginWrite(true);
        RenderSystem.disableBlend();
        SimpleFramebuffer distortionTarget = targets.distortion();
        RenderSystem.setShaderTexture(0, copy.getColorAttachment());
        RenderSystem.setShaderTexture(1, blurred != null ? blurred.getColorAttachment() : copy.getColorAttachment());
        RenderSystem.setShaderTexture(2, bend && distortionTarget != null ? distortionTarget.getColorAttachment()
                : copy.getColorAttachment());
        set(composite, "BloomStrength", blurred != null ? BLOOM_STRENGTH / Math.max(1, bloomPasses) : 0.0f);
        set(composite, "DistortionScale", bend ? MAX_OFFSET : 0.0f);
        set(composite, "Aberration", clamp(aberration));
        set(composite, "Vignette", clamp(vignette));
        fullscreen(composite);
        restore(scene);
    }

    /** Frees every buffer; they are made again when next needed. */
    public void release() {
        frameOpen = false;
        targets.close();
    }

    /** Blurs the bloom buffer down its levels and back up; returns the half-size level holding the glow. */
    private @Nullable SimpleFramebuffer blur() {
        ShaderProgram down = FxShaders.downsample();
        ShaderProgram up = FxShaders.upsample();
        SimpleFramebuffer source = targets.bloom();
        SimpleFramebuffer[] levels = targets.levels();
        if (down == null || up == null || source == null || levels.length == 0) {
            return null;
        }
        RenderSystem.disableBlend();
        Framebuffer previous = source;
        for (SimpleFramebuffer level : levels) {
            level.beginWrite(true);
            RenderSystem.setShaderTexture(0, previous.getColorAttachment());
            set(down, "TexelSize", 1.0f / previous.textureWidth, 1.0f / previous.textureHeight);
            fullscreen(down);
            previous = level;
        }
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE);
        for (int index = levels.length - 1; index > 0; index--) {
            SimpleFramebuffer smaller = levels[index];
            levels[index - 1].beginWrite(true);
            RenderSystem.setShaderTexture(0, smaller.getColorAttachment());
            set(up, "TexelSize", 1.0f / smaller.textureWidth, 1.0f / smaller.textureHeight);
            fullscreen(up);
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        return levels[0];
    }

    private static void restore(Framebuffer scene) {
        RenderSystem.setShaderTexture(1, 0);
        RenderSystem.setShaderTexture(2, 0);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        scene.beginWrite(true);
    }

    /** Draws a quad over the whole target with {@code program}. */
    private static void fullscreen(ShaderProgram program) {
        RenderSystem.setShader(() -> program);
        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS,
                VertexFormats.POSITION_TEXTURE);
        buffer.vertex(-1.0f, -1.0f, 0.0f).texture(0.0f, 0.0f);
        buffer.vertex(1.0f, -1.0f, 0.0f).texture(1.0f, 0.0f);
        buffer.vertex(1.0f, 1.0f, 0.0f).texture(1.0f, 1.0f);
        buffer.vertex(-1.0f, 1.0f, 0.0f).texture(0.0f, 1.0f);
        BufferRenderer.drawWithGlobalProgram(buffer.end());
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

    private static float clamp(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, Math.min(1.0f, value)) : 0.0f;
    }

    /** Clears errors left by earlier rendering: they are not ours to report, and would spoil the check. */
    private static void drainErrors() {
        int drained = 0;
        while (drained < MAX_ERRORS_DRAINED && GL11.glGetError() != GL11.GL_NO_ERROR) {
            drained++;
        }
    }
}
