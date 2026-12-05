package com.example.bubblegun.visual;

import com.example.bubblegun.ModSounds;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;

/**
 * The finishing touch of a kill with one of the mod's weapons: the fallen creature's spirit lifts away as soap
 * bubbles inside a spiral of motes and a ring of light in the weapon's colour, with the weapon family's own
 * flourish (sparks for blades, a ring of foam for blunt weapons, runes for magic, bubbles, foam) and a soft
 * chime. Legendary weapons add a rainbow. The creatures' own deaths stay as they are; this plays on top.
 */
public final class KillFx {

    private static final float RING_SCALE = 2.6f;
    private static final float VOLUME = 0.5f;
    private static final int RAINBOW_POINTS = 12;

    private KillFx() {
    }

    /** Listens for deaths. Call once from the common entrypoint. */
    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register(KillFx::onDeath);
    }

    private static void onDeath(LivingEntity entity, DamageSource source) {
        if (!(entity.getWorld() instanceof ServerWorld world) || !(source.getAttacker() instanceof PlayerEntity player)
                || player == entity) {
            return;
        }
        WeaponVisuals.Look look = WeaponVisuals.of(player.getMainHandStack());
        if (look == null) {
            return;
        }
        play(world, entity, look);
    }

    /** Shows a kill of {@code entity} with a weapon of the given look. */
    public static void play(ServerWorld world, LivingEntity entity, WeaponVisuals.Look look) {
        Vec3d feet = entity.getPos();
        Vec3d center = feet.add(0.0, entity.getHeight() * 0.5, 0.0);
        double width = Math.max(0.3, entity.getWidth());
        VisualFx.burst(world, center, BubbleParticles.IRIDESCENT_BUBBLE, 5, width * 0.4, 0.03);
        VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(look.accent(), RING_SCALE), 1, 0.0, 0.0);
        VisualFx.spiral(world, feet, width * 0.6, entity.getHeight() * 1.2,
                BubbleParticles.ENERGY_MOTE.of(look.accent()), 10);
        switch (look.family()) {
            case BLADE -> VisualFx.burst(world, center, BubbleParticles.MAGIC_SPARK.of(look.secondary()), 8,
                    width * 0.3, 0.2);
            case BLUNT -> VisualFx.ring(world, feet.add(0.0, 0.1, 0.0), width * 0.5, BubbleParticles.FOAM_PUFF, 8,
                    0.08);
            case MAGIC -> VisualFx.ring(world, feet.add(0.0, 0.1, 0.0), width * 0.9,
                    BubbleParticles.RUNE.of(look.accent()), 6, 0.0);
            case BUBBLE -> {
                VisualFx.burst(world, center, BubbleParticles.GLOWING_BUBBLE.of(look.accent()), 8, width * 0.3,
                        0.05);
                VisualFx.burst(world, center, BubbleParticles.BUBBLE_POP, 3, width * 0.3, 0.0);
            }
            case FOAM -> {
                VisualFx.burst(world, center, BubbleParticles.FOAM_FLAKE, 10, width * 0.3, 0.12);
                VisualFx.burst(world, center, BubbleParticles.SOAP_DROPLET, 6, width * 0.2, 0.2);
            }
        }
        if (look.legendary()) {
            int points = VisualConfig.get().count(RAINBOW_POINTS);
            for (int i = 0; i < points; i++) {
                double angle = Math.PI * 2.0 * i / points;
                Vec3d out = new Vec3d(Math.cos(angle), 0.0, Math.sin(angle));
                VisualFx.launch(world, center.add(out.multiply(width * 0.5)),
                        BubbleParticles.MAGIC_SPARK.of(VisualPalette.rainbow(i / (float) points)),
                        out.multiply(0.18).add(0.0, 0.05, 0.0));
            }
        }
        world.playSound(null, center.x, center.y, center.z, ModSounds.FX_KILL, SoundCategory.PLAYERS, VOLUME,
                0.95f + world.getRandom().nextFloat() * 0.1f);
    }
}
