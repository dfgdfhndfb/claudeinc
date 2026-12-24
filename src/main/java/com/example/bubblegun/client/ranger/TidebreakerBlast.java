package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.fx.render.FxRenderer;
import com.example.bubblegun.client.tide.TideAudio;
import com.example.bubblegun.client.tide.TideDetail;
import com.example.bubblegun.client.tide.logic.CataclysmShapes;
import com.example.bubblegun.client.ultimate.logic.BudgetWriter;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.UltimateShapes;
import com.example.bubblegun.client.vfx.SpecialShapes;
import com.example.bubblegun.client.vfx.VfxProfile;
import com.example.bubblegun.client.vfx.VfxTint;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.ranger.core.CataclysmRing;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.core.RangerSpecs;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * THE OCEAN'S JUDGMENT: the Divine Tidebreaker's bursts, drawn in code under the particles and sounds of its
 * effects profiles. When the spear lands, a huge translucent sphere of water swells round the impact, glowing
 * cracks spreading over it, then bursts: a turquoise-white flash, a sphere of water force, tilted rings of soap film,
 * a radial pressure wave over the ground with foam behind it, large shell fragments and spiralling water streams,
 * and a glow that lingers, under the water of the OCEANIC CATACLYSM ({@link CataclysmShapes}, with the server's
 * secondary blasts heard where and when they go off). Each of the large bubbles it throws bursts the same way,
 * smaller; the small ones pop with a ring.
 *
 * <p>Colours come from the {@code divine_tidebreaker_charged} profile's palette (shell, rim, glow, accent, foam,
 * core, deep). Detail follows the effects quality.
 */
@Environment(EnvType.CLIENT)
public final class TidebreakerBlast implements FxGeometry {

    /** The weapon whose bursts these are. */
    public static final String WEAPON = "divine_tidebreaker";

    private static final TidebreakerBlast INSTANCE = new TidebreakerBlast();
    /** The sphere swells for this long before it bursts, seconds. */
    private static final float SWELL = 0.32f;
    /** A burst is drawn for this long in all, seconds. */
    private static final float MAIN_LIFE = 3.2f;
    private static final float SECONDARY_LIFE = 1.1f;
    private static final float MINI_LIFE = 0.5f;
    /** The cataclysm's sounds: its roar and each secondary blast. */
    private static final float CATACLYSM_VOLUME = 0.85f;
    private static final float SECONDARY_VOLUME = 0.8f;
    /** Bursts and the cataclysm are drawn within this distance of the camera, blocks. */
    private static final double REACH = 128.0;
    /** The most bursts drawn at once; older ones give way. */
    private static final int MAX_BLASTS = 48;
    /** The impact point sits this far above the ground it hit, blocks. */
    private static final double GROUND_DROP = 0.4;
    /** The clock may step back a little (the server corrects the world's time); only this far back drops a burst. */
    private static final float CLOCK_SLACK = 2.0f;

    private enum Size { MAIN, SECONDARY, MINI }

    /** A burst; {@code turn} places the cataclysm's ring of secondary blasts (the spear's only). */
    private record Blast(Size size, Vec3d at, float radius, float begun, long seed, double turn) {
    }

    private final List<Blast> blasts = new ArrayList<>();
    private final BudgetWriter budget = new BudgetWriter();

    private TidebreakerBlast() {
    }

    /** The one instance. */
    public static TidebreakerBlast get() {
        return INSTANCE;
    }

    /** Hooks it into the effects renderer. Call once from the ranger's client entrypoint. */
    public static void register() {
        FxRenderer.addGeometry(INSTANCE);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(INSTANCE.blasts::clear));
    }

    /**
     * A Tidebreaker projectile burst (an explosion, as the server said): the spear's judgment, a large bubble's
     * smaller burst or a small bubble's pop, by its look. Other weapons' projectiles are ignored.
     */
    public void onBurst(RangerProjectileEntity projectile, Vec3d at) {
        // The prismatic tide's small blast is TideBowVfx's.
        if (!WEAPON.equals(projectile.weaponId()) || projectile.visual() == ProjectileVisual.PRISMATIC_TIDE) {
            return;
        }
        float explosionRadius = RangerSpecs.find(WEAPON).map(spec -> spec.fullChargeTraits().explosionRadius())
                .orElse(5.5f);
        Size size = projectile.visual() == ProjectileVisual.TIDEBREAKER_SPEAR ? Size.MAIN
                : projectile.visual() == ProjectileVisual.GIANT_BUBBLE ? Size.SECONDARY : Size.MINI;
        float radius = switch (size) {
            case MAIN -> Math.max(3.0f, explosionRadius);
            case SECONDARY -> Math.max(1.6f, explosionRadius * 0.45f);
            case MINI -> 0.9f;
        };
        if (blasts.size() >= MAX_BLASTS) {
            blasts.remove(0);
        }
        double turn = CataclysmRing.turn(at.x, at.y, at.z);
        blasts.add(new Blast(size, at, radius, VfxDirector.get().now(), projectile.getId() * 0x9E3779B97F4A7C15L,
                turn));
        if (size == Size.MAIN) {
            cataclysmSounds(at, turn);
        }
    }

    /** The cataclysm's roar now and each secondary blast's where and when the server sets it off. */
    private static void cataclysmSounds(Vec3d at, double turn) {
        TideAudio.play("bow.cataclysm", at, CATACLYSM_VOLUME, 1.0f);
        for (int blast = 0; blast < CataclysmRing.BLASTS; blast++) {
            double angle = CataclysmRing.angle(turn, blast);
            Vec3d point = at.add(Math.cos(angle) * CataclysmRing.RADIUS, 0.5, Math.sin(angle) * CataclysmRing.RADIUS);
            TideAudio.later("bow.cataclysm_secondary", point, SECONDARY_VOLUME, 1.0f + 0.06f * blast,
                    CataclysmRing.blastDelayTicks(blast));
        }
    }

    /** How many bursts are drawn now. */
    public int count() {
        return blasts.size();
    }

    @Override
    public boolean hasGeometry() {
        if (blasts.isEmpty()) {
            return false;
        }
        float now = VfxDirector.get().now();
        blasts.removeIf(blast -> now - blast.begun > life(blast.size) || now < blast.begun - CLOCK_SLACK);
        return !blasts.isEmpty();
    }

    @Override
    public void emit(FxGeometry.Writer writer) {
        float now = VfxDirector.get().now();
        FxQuality quality = FxEngine.get().settings().quality();
        VfxProfile profile = VfxDirector.get().profile(WEAPON + "_charged");
        int[] palette = {
            color(profile, "shell", 0xFF5FE8F0), color(profile, "rim", 0xFF9A7BFF),
            color(profile, "glow", 0xFFE6FFFF), color(profile, "accent", 0xFFFF6FD8),
            color(profile, "foam", 0xFFF4FBFF), color(profile, "core", 0xFF2AC8FF),
            color(profile, "deep", 0xFF0B2E6B)};
        for (Blast blast : blasts) {
            float since = Math.max(0.0f, now - blast.begun);
            switch (blast.size) {
                case MAIN -> {
                    main(writer, blast, since, palette, quality);
                    cataclysm(writer, blast, since, now);
                }
                case SECONDARY -> secondary(writer, blast, since, palette, quality);
                case MINI -> mini(writer, blast, since, palette);
            }
        }
    }

    /** The spear's burst. */
    private static void main(FxGeometry.Writer writer, Blast blast, float since, int[] palette, FxQuality quality) {
        Vec3d at = blast.at;
        float r = blast.radius;
        int shell = palette[0];
        int rim = palette[1];
        int glow = palette[2];
        int accent = palette[3];
        int foam = palette[4];
        int core = palette[5];
        int deep = palette[6];
        if (since < SWELL) {
            // The sphere swells, its film straining, cracks spreading until it cannot hold.
            float share = since / SWELL;
            double grow = 1.0 - (1.0 - share) * (1.0 - share);
            double radius = r * (0.25 + 0.65 * grow);
            UltimateShapes.shell(writer, at.x, at.y, at.z, radius, since * 4.0, since, share, 1.0f,
                    new int[]{shell, rim, glow, accent}, blast.seed, 1.0f);
            UltimateShapes.core(writer, at.x, at.y, at.z, radius * 0.25, since, glow, core, blast.seed, 1.0f);
            // Dense deep water inside the film, so it reads as an ocean held in, not glass.
            if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
                writer.glow(at.x, at.y, at.z, (float) (radius * 1.6), SpecialShapes.fade(deep, 0.45f),
                        FxEffect.Material.TRANSLUCENT, 0.0f);
            }
            return;
        }
        float after = since - SWELL;
        // The flash.
        if (after < 0.3f) {
            float flash = 1.0f - after / 0.3f;
            SpecialShapes.orb(writer, at.x, at.y, at.z, r * 1.6f * (0.7f + flash), SpecialShapes.fade(glow, flash));
        }
        // The sphere of water force.
        float sphere = after / 0.8f;
        if (sphere < 1.0f) {
            UltimateShapes.sphereWave(writer, at.x, at.y, at.z, r * (0.9 + 1.5 * Math.sqrt(sphere)), sphere, shell,
                    after * 2.0);
        }
        // Tilted rings of soap film flung outwards.
        int rings = quality == FxQuality.LOW ? 2 : 4;
        for (int ring = 0; ring < rings; ring++) {
            float share = (after - ring * 0.06f) / 1.0f;
            if (share < 0.0f || share >= 1.0f) {
                continue;
            }
            double tilt = UltimateShapes.noise(blast.seed, ring) * Math.PI;
            double turn = UltimateShapes.noise(blast.seed, ring + 9) * Math.PI * 2.0;
            double ax = Math.sin(tilt) * Math.cos(turn);
            double ay = Math.cos(tilt);
            double az = Math.sin(tilt) * Math.sin(turn);
            double radius = r * (1.0 + 1.2 * (1.0 - (1.0 - share) * (1.0 - share)));
            int color = SpecialShapes.fade(SpecialShapes.rainbow(ring * 0.25 + after * 0.3), (1.0f - share) * 0.9f);
            SpecialShapes.ring(writer, at.x, at.y, at.z, ax, ay, az, radius, (float) (0.12 + 0.1 * (1.0 - share)),
                    color, after * 3.0 + ring, 1.0);
        }
        // The radial pressure wave over the ground, foam rolling behind it.
        double ground = at.y - 0.4;
        float wave = after / 1.1f;
        if (wave < 1.0f) {
            UltimateShapes.shockRing(writer, at.x, ground, at.z, r * 3.0 * (1.0 - (1.0 - wave) * (1.0 - wave)), wave,
                    0.5f, SpecialShapes.fade(accent, 0.9f), after);
        }
        float rolling = after / 1.8f;
        if (rolling < 1.0f && writer.accepts(FxEffect.Material.ADDITIVE)) {
            UltimateShapes.softRing(writer, at.x, ground + 0.4, at.z, r * 2.2 * Math.sqrt(rolling),
                    (float) (1.8 * (1.0 - rolling) + 0.4), SpecialShapes.fade(foam, 0.35f * (1.0f - rolling)));
        }
        // Large shell fragments.
        if (after < 2.0f) {
            int count = switch (quality) {
                case LOW -> 10;
                case MEDIUM -> 16;
                case HIGH -> 24;
                case ULTRA -> 34;
            };
            UltimateShapes.fragments(writer, at.x, at.y, at.z, count, after, 13.0, r * 0.3, blast.seed + 3,
                    1.0f - after / 2.0f);
        }
        // Spiralling streams of water.
        if (after < 1.4f) {
            spirals(writer, at, r, after, quality == FxQuality.LOW ? 3 : 5, shell, glow, blast.seed);
        }
        // The lingering glow.
        float ember = Math.max(0.0f, 1.0f - after / (MAIN_LIFE - SWELL));
        SpecialShapes.orb(writer, at.x, at.y, at.z, r * 0.35f * ember, SpecialShapes.fade(shell, 0.6f * ember));
        SpecialShapes.ring(writer, at.x, ground + 0.08, at.z, 0.0, 1.0, 0.0, r * 0.9, 0.06f,
                SpecialShapes.fade(rim, 0.6f * ember), after, 1.0);
    }

    /**
     * OCEANIC CATACLYSM, the water of the spear's landing ({@link CataclysmShapes}: compression, cracks, jets, the
     * shock wave, the column, big and small bubbles, the server's three secondary blasts on their ring, foam),
     * over the ground under the impact, within the quality, the visual intensity and the distance.
     */
    private void cataclysm(FxGeometry.Writer writer, Blast blast, float since, float now) {
        ExpansionDetail detail = TideDetail.at(blast.at, REACH);
        if (detail == null) {
            return;
        }
        Vec3d at = blast.at;
        CataclysmShapes.draw(budget.start(writer, detail.budget()), at.x, at.y - GROUND_DROP, at.z, blast.radius,
                blast.turn, since, now, detail, blast.seed, 1.0f);
    }

    /** A large bubble's burst: the same story, smaller and quicker. */
    private static void secondary(FxGeometry.Writer writer, Blast blast, float since, int[] palette,
                                  FxQuality quality) {
        Vec3d at = blast.at;
        float r = blast.radius;
        if (since < 0.12f) {
            float flash = 1.0f - since / 0.12f;
            SpecialShapes.orb(writer, at.x, at.y, at.z, r * 1.2f, SpecialShapes.fade(palette[2], flash));
        }
        float sphere = since / 0.45f;
        if (sphere < 1.0f) {
            UltimateShapes.sphereWave(writer, at.x, at.y, at.z, r * (0.6 + Math.sqrt(sphere)), sphere, palette[0],
                    since * 3.0);
        }
        for (int ring = 0; ring < 2; ring++) {
            float share = (since - ring * 0.05f) / 0.6f;
            if (share >= 0.0f && share < 1.0f) {
                double tilt = UltimateShapes.noise(blast.seed, ring) * Math.PI;
                SpecialShapes.ring(writer, at.x, at.y, at.z, Math.sin(tilt), Math.cos(tilt), 0.3, r * (0.8 + share),
                        0.07f, SpecialShapes.fade(SpecialShapes.rainbow(ring * 0.4 + since), 1.0f - share), since * 4.0,
                        1.0);
            }
        }
        float wave = since / 0.7f;
        if (wave < 1.0f) {
            UltimateShapes.shockRing(writer, at.x, at.y - 0.3, at.z, r * 2.0 * Math.sqrt(wave), wave, 0.25f,
                    palette[3], since);
        }
        if (since < 1.0f && quality != FxQuality.LOW) {
            UltimateShapes.fragments(writer, at.x, at.y, at.z, 8, since, 8.0, r * 0.3, blast.seed + 1,
                    1.0f - since);
        }
    }

    /** A small bubble's pop: a ring of foam and a glint. */
    private static void mini(FxGeometry.Writer writer, Blast blast, float since, int[] palette) {
        float pop = since / MINI_LIFE;
        if (pop >= 1.0f) {
            return;
        }
        Vec3d at = blast.at;
        UltimateShapes.shockRing(writer, at.x, at.y, at.z, 0.3 + pop * blast.radius * 1.4, pop, 0.1f, palette[0],
                since);
        if (pop < 0.3f) {
            SpecialShapes.orb(writer, at.x, at.y, at.z, 0.45f, SpecialShapes.fade(palette[2], 1.0f - pop / 0.3f));
        }
    }

    /** Streams of water spiralling up and out of the burst. */
    private static void spirals(FxGeometry.Writer writer, Vec3d at, float r, float after, int arms, int color,
                                int tip, long seed) {
        if (!writer.accepts(FxEffect.Material.EMISSIVE)) {
            return;
        }
        float life = 1.0f - after / 1.4f;
        int points = 10;
        for (int arm = 0; arm < arms; arm++) {
            double base = arm * Math.PI * 2.0 / arms + UltimateShapes.noise(seed, arm + 30);
            double previousX = at.x;
            double previousY = at.y;
            double previousZ = at.z;
            for (int point = 1; point <= points; point++) {
                double t = point / (double) points;
                double reach = r * (0.3 + 1.7 * after) * t;
                double angle = base + t * 3.2 + after * 2.0;
                double x = at.x + Math.cos(angle) * reach;
                double y = at.y + t * r * (0.4 + 1.4 * after);
                double z = at.z + Math.sin(angle) * reach;
                float width = (float) (0.32 * (1.0 - t) + 0.05) * life;
                int shade = SpecialShapes.fade(SpecialShapes.mix(color, tip, (float) t), life * 0.85f);
                writer.segment(previousX, previousY, previousZ, width, shade, x, y, z, width * 0.8f, shade,
                        FxEffect.Material.EMISSIVE, UltimateShapes.GLOW);
                previousX = x;
                previousY = y;
                previousZ = z;
            }
        }
    }

    private static float life(Size size) {
        return switch (size) {
            case MAIN -> Math.max(MAIN_LIFE, (float) CataclysmShapes.LENGTH);
            case SECONDARY -> SECONDARY_LIFE;
            case MINI -> MINI_LIFE;
        };
    }

    private static int color(VfxProfile profile, String key, int fallback) {
        return profile.color(new VfxTint(key, fallback));
    }
}
