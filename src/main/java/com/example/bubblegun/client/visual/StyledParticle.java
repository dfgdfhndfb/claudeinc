package com.example.bubblegun.client.visual;

import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.TintedParticleEffect;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * One of the mod's styled particles, moved and drawn by its {@link ParticleStyle}: it fades in and out, grows or
 * shrinks along an eased curve, spins its own way, drifts off its path a little, can glow, twinkle, land, shimmer
 * through its sprites, and pop when it dies. Tinted ones take their colour from the effect, each particle a shade
 * lighter or darker so a cloud of them never looks flat.
 */
@Environment(EnvType.CLIENT)
public class StyledParticle extends SpriteBillboardParticle {

    private static final int CYCLE_TICKS = 3;
    private static final int LANDED_TICKS = 3;
    private static final float SHADE_SPREAD = 0.12f;
    private static final float GROUND_SPIN_KEPT = 0.6f;
    /** Slower than this (squared, blocks per tick) a particle keeps its last direction on screen. */
    private static final float MIN_ALIGN_SPEED_SQUARED = 1.0e-8f;

    private final ParticleStyle style;
    private final SpriteProvider sprites;
    private final float baseSize;
    private final float twinklePhase;
    private final int cycleOffset;
    private float spinSpeed;
    private boolean ended;

    protected StyledParticle(ClientWorld world, double x, double y, double z, double velocityX, double velocityY,
                             double velocityZ, SpriteProvider sprites, ParticleStyle style, float sizeScale,
                             float red, float green, float blue) {
        super(world, x, y, z);
        this.style = style;
        this.sprites = sprites;
        // Set directly: the constructor taking a velocity would randomise it.
        this.velocityX = velocityX;
        this.velocityY = velocityY;
        this.velocityZ = velocityZ;
        this.velocityMultiplier = style.drag();
        this.gravityStrength = style.gravity();
        this.collidesWithWorld = style.collides();
        this.maxAge = style.minLife() + random.nextInt(style.maxLife() - style.minLife() + 1);
        this.baseSize = (style.minSize() + random.nextFloat() * (style.maxSize() - style.minSize())) * sizeScale;
        this.scale = baseSize * style.startSize();
        this.spinSpeed = (random.nextFloat() * 2.0f - 1.0f) * style.spin();
        this.angle = style.spin() > 0.0f ? random.nextFloat() * MathHelper.TAU : 0.0f;
        this.prevAngle = angle;
        this.twinklePhase = random.nextFloat() * MathHelper.TAU;
        this.cycleOffset = random.nextInt(16);
        float shade = 1.0f - SHADE_SPREAD / 2.0f + random.nextFloat() * SHADE_SPREAD;
        setColor(Math.min(1.0f, red * shade), Math.min(1.0f, green * shade), Math.min(1.0f, blue * shade));
        pickSprite();
        updateAlpha();
    }

    @Override
    public ParticleTextureSheet getType() {
        return ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        prevAngle = angle;
        if (!ended && age + 1 >= maxAge) {
            ended = true;
            if (style.after() == ParticleStyle.Ending.POP) {
                world.addParticle(BubbleParticles.BUBBLE_POP, x, y, z, 0.0, 0.0, 0.0);
            }
        }
        super.tick();
        if (!isAlive()) {
            return;
        }
        if (onGround) {
            spinSpeed *= GROUND_SPIN_KEPT;
            if (style.after() == ParticleStyle.Ending.LANDS && age < maxAge - LANDED_TICKS) {
                age = maxAge - LANDED_TICKS;
            }
        }
        angle += spinSpeed;
        if (style.jitter() > 0.0f) {
            velocityX += (random.nextFloat() - 0.5f) * 2.0f * style.jitter();
            velocityY += (random.nextFloat() - 0.5f) * 2.0f * style.jitter();
            velocityZ += (random.nextFloat() - 0.5f) * 2.0f * style.jitter();
        }
        pickSprite();
        updateAlpha();
    }

    /** The sprite for this moment, by the style's animation. */
    private void pickSprite() {
        switch (style.animation()) {
            case RANDOM -> {
                if (sprite == null) {
                    setSprite(sprites);
                }
            }
            case OVER_LIFE -> setSpriteForAge(sprites);
            case CYCLE -> setSprite(sprites.getSprite((age / CYCLE_TICKS + cycleOffset) % 4, 3));
        }
    }

    /** Opacity: faded in and out at the ends of the life, flickering if the style twinkles. */
    private void updateAlpha() {
        float life = MathHelper.clamp(age / (float) maxAge, 0.0f, 1.0f);
        float fade = 1.0f;
        if (style.fadeIn() > 0.0f && life < style.fadeIn()) {
            fade = life / style.fadeIn();
        }
        if (style.fadeOut() > 0.0f && life > 1.0f - style.fadeOut()) {
            fade = Math.min(fade, (1.0f - life) / style.fadeOut());
        }
        float flicker = 1.0f - style.twinkle() * (0.5f + 0.5f * MathHelper.sin(age * 1.3f + twinklePhase));
        setAlpha(MathHelper.clamp(style.alpha() * fade * flicker, 0.0f, 1.0f));
    }

    @Override
    public void buildGeometry(VertexConsumer buffer, Camera camera, float tickDelta) {
        if (style.aligned()) {
            alignToFlight(camera);
        }
        super.buildGeometry(buffer, camera, tickDelta);
    }

    /** Turns the sprite so its +x runs along the particle's flight as seen from the camera. */
    private void alignToFlight(Camera camera) {
        Vector3f flight = new Vector3f((float) velocityX, (float) velocityY, (float) velocityZ);
        if (flight.lengthSquared() < MIN_ALIGN_SPEED_SQUARED) {
            return;
        }
        camera.getRotation().conjugate(new Quaternionf()).transform(flight);
        if (flight.x * flight.x + flight.y * flight.y < MIN_ALIGN_SPEED_SQUARED) {
            return;
        }
        angle = (float) Math.atan2(flight.y, flight.x);
        prevAngle = angle;
    }

    @Override
    public float getSize(float tickDelta) {
        float life = MathHelper.clamp((age + tickDelta) / maxAge, 0.0f, 1.0f);
        float eased = 1.0f - (1.0f - life) * (1.0f - life);
        return baseSize * MathHelper.lerp(eased, style.startSize(), style.endSize());
    }

    @Override
    protected int getBrightness(float tickDelta) {
        return style.emissive() && VisualConfig.get().glow() ? LightmapTextureManager.MAX_LIGHT_COORDINATE
                : super.getBrightness(tickDelta);
    }

    /** Makes plain styled particles (their sprites carry their own colours). */
    @Environment(EnvType.CLIENT)
    public static final class Factory implements ParticleFactory<SimpleParticleType> {

        private final SpriteProvider sprites;
        private final ParticleStyle style;

        public Factory(SpriteProvider sprites, ParticleStyle style) {
            this.sprites = sprites;
            this.style = style;
        }

        @Override
        @Nullable
        public Particle createParticle(SimpleParticleType type, ClientWorld world, double x, double y, double z,
                                       double velocityX, double velocityY, double velocityZ) {
            if (!VisualConfig.get().showParticle(world.getRandom())) {
                return null;
            }
            return new StyledParticle(world, x, y, z, velocityX, velocityY, velocityZ, sprites, style, 1.0f, 1.0f,
                    1.0f, 1.0f);
        }
    }

    /** Makes tinted styled particles, in the effect's colour and size. */
    @Environment(EnvType.CLIENT)
    public static final class TintedFactory implements ParticleFactory<TintedParticleEffect> {

        private final SpriteProvider sprites;
        private final ParticleStyle style;

        public TintedFactory(SpriteProvider sprites, ParticleStyle style) {
            this.sprites = sprites;
            this.style = style;
        }

        @Override
        @Nullable
        public Particle createParticle(TintedParticleEffect effect, ClientWorld world, double x, double y, double z,
                                       double velocityX, double velocityY, double velocityZ) {
            if (!VisualConfig.get().showParticle(world.getRandom())) {
                return null;
            }
            return new StyledParticle(world, x, y, z, velocityX, velocityY, velocityZ, sprites, style,
                    effect.scale(), effect.red(), effect.green(), effect.blue());
        }
    }
}
