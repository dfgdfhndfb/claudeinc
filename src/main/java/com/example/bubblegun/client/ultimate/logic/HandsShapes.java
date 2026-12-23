package com.example.bubblegun.client.ultimate.logic;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.ultimate.core.HandsTimeline;

/**
 * Hands of the Abyss's liquid look (the hands themselves are models): the dark circles under the chosen foes (a
 * pool of ink with a wobbling surface, bubbles turning round its rim, the silhouette of a hand rising under it and
 * long fingers of water forming over it), the liquid round each hand (foam at its base, bubbles rising inside it,
 * drips running off its fingers), the splash of its emergence and of a slam, the spray of a throw, the big bubbles
 * it dissolves into when it breaks, and the final clutch (a great pool, fingers of water rising round it, a shock
 * wave of water at the crush, fingers bursting into big bubbles, streams of foam, a puddle and the hands sinking).
 *
 * <p>Pure: every shape is a function of the timeline's numbers, a seed and a time. The tunable numbers are in the
 * table below.
 */
public final class HandsShapes {

    /** A dark circle: its pool, wobbling surface and turning bubbles (0.7 rad/s). */
    public static final LayerSpec CIRCLE = new LayerSpec(1.2f, 1.0f, 0.7f, 0.7f, 1.3f, Colors.LILAC, 1.0f, 8.0f);
    /** The fingers of water forming over a circle before its hand rises: 1.3 radii tall. */
    public static final LayerSpec FINGERS = new LayerSpec(1.0f, 1.3f, 0.0f, 0.65f, 1.2f, Colors.MAGENTA, 0.5f,
            5.0f);
    /** The liquid round a hand: foam at its base, bubbles rising inside at 1.5 blocks/s, drips. */
    public static final LayerSpec LIQUID = new LayerSpec(1.0f, 1.0f, 1.5f, 0.6f, 1.0f, Colors.VIOLET, 0.45f, 2.0f);
    /** A splash (emergence, slam): 0.9 s. */
    public static final LayerSpec SPLASH = new LayerSpec(0.9f, 1.0f, 0.0f, 0.7f, 1.0f, Colors.VIOLET, 1.0f, 1.0f);
    /** The spray of a throw: 0.7 s, 10 blocks/s. */
    public static final LayerSpec SPRAY = new LayerSpec(0.7f, 1.0f, 10.0f, 0.7f, 1.0f, Colors.LILAC, 1.0f, 12.0f);
    /** A hand dissolving into big bubbles: 2.2 s. */
    public static final LayerSpec DISSOLVE = new LayerSpec(2.2f, 0.9f, 4.0f, 0.85f, 1.0f, Colors.LILAC, 1.0f, 3.0f);
    /** The clutch's great pool and rising fingers. */
    public static final LayerSpec CLUTCH = new LayerSpec(1.0f, 1.0f, 0.5f, 0.65f, 1.3f, Colors.MAGENTA, 1.0f, 0.0f);
    /** The crush: a shock wave of water out to its radius in 1.1 s. */
    public static final LayerSpec CRUSH = new LayerSpec(1.1f, 0.45f, 0.0f, 0.75f, 1.4f, Colors.VIOLET, 1.0f,
            1.2f);

    private static final double TAU = Math.PI * 2.0;
    /** The hands' foam: pale violet. */
    private static final int FOAM_TINT = 0xFFC8C0F0;

    private HandsShapes() {
    }

    // ------------------------------------------------------------------------------------------- Circles.

    /**
     * A dark circle under a foe.
     *
     * @param open  how far it has opened, 0..1
     * @param rise  how close its hand is to rising, 0..1 (the silhouette darkens, the fingers of water form)
     * @param yaw   the way the hand's silhouette points, radians
     */
    public static void circle(FxGeometry.Writer writer, double x, double y, double z, double radius, double open,
                              double rise, double yaw, double time, ExpansionDetail detail, long seed, float fade) {
        double grow = ease(open);
        float left = fade * (float) grow;
        if (!(left > 0.0f) || !(radius > 0.2)) {
            return;
        }
        double reach = radius * grow;
        float alpha = detail.alpha(CIRCLE.alpha() * left);
        WaterShapes.pool(writer, x, y + 0.04, z, reach, Colors.INK, alpha * 1.1f, detail.count(5, 2));
        // The surface heaves: rings that wobble and travel out, a rim that never sits still.
        WaterShapes.ripples(writer, x, y + 0.06, z, WaterShapes.Plane.GROUND, reach, detail.count(3, 1), time, 1.6,
                0.06, Colors.LILAC, alpha * 0.8f, seed);
        WaterShapes.line(writer, WaterShapes.ring(x, y + 0.07, z, WaterShapes.Plane.GROUND, reach, reach * 0.05, 5,
                        time * 2.4, time * 0.5, 1.0), WaterShapes.ringSteps(reach), (float) Math.max(0.06,
                        radius * 0.04), Colors.alpha(Colors.MAGENTA, alpha), Colors.alpha(Colors.LILAC, alpha),
                FxEffect.Material.EMISSIVE, CIRCLE.intensity());
        for (int arm = 0; arm < 2; arm++) {
            WaterShapes.line(writer, WaterShapes.spiral(x, y + 0.06, z, WaterShapes.Plane.GROUND, reach * 0.1,
                            reach * 0.85, 0.9, -time * 1.1 + arm * Math.PI), 16, 0.07f,
                    Colors.alpha(Colors.VIOLET, alpha * 0.2f), Colors.alpha(Colors.LILAC, alpha * 0.7f),
                    FxEffect.Material.EMISSIVE, 1.0f);
        }
        // Bubbles turning round its rim, rising a little and sinking again.
        if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
            int bubbles = detail.count((int) CIRCLE.childRate(), 3);
            for (int bubble = 0; bubble < bubbles; bubble++) {
                double angle = time * CIRCLE.speed() + bubble * TAU / bubbles;
                double bob = Math.max(0.0, Math.sin(time * 2.0 + bubble * 1.3)) * 0.5;
                writer.bubble(x + Math.cos(angle) * reach * 0.85, y + 0.2 + bob, z + Math.sin(angle) * reach * 0.85,
                        (float) (radius * (0.12 + 0.08 * UltimateShapes.noise(seed, bubble))),
                        Colors.alpha(Colors.LILAC, alpha), bubble);
            }
        }
        silhouette(writer, x, y + 0.05, z, reach, rise, yaw, detail, left);
        if (rise > 0.4) {
            fingers(writer, x, y, z, reach, (rise - 0.4) / 0.6, yaw, time, detail, seed, fade);
        }
    }

    /** The dark silhouette of a hand under the surface, clearer as it nears: a palm and five spread fingers. */
    private static void silhouette(FxGeometry.Writer writer, double x, double y, double z, double radius,
                                   double rise, double yaw, ExpansionDetail detail, float fade) {
        float dark = detail.alpha((float) (0.25 + 0.5 * Math.max(0.0, Math.min(1.0, rise))) * fade);
        if (!writer.accepts(FxEffect.Material.TRANSLUCENT) || !(dark > 0.0f)) {
            return;
        }
        double palm = radius * 0.28;
        writer.glow(x, y, z, (float) (palm * 2.4), Colors.alpha(Colors.INK, dark), FxEffect.Material.TRANSLUCENT,
                0.0f);
        for (int finger = 0; finger < 5; finger++) {
            double angle = yaw + (finger - 2) * 0.42 + (finger == 0 ? -0.35 : 0.0);
            double length = radius * (finger == 0 ? 0.5 : finger == 2 ? 0.78 : 0.68);
            writer.segment(x + Math.cos(angle) * palm * 0.6, y, z + Math.sin(angle) * palm * 0.6,
                    (float) (radius * 0.16), Colors.alpha(Colors.INK, dark), x + Math.cos(angle) * length, y,
                    z + Math.sin(angle) * length, (float) (radius * 0.09), Colors.alpha(Colors.VIOLET, dark * 0.6f),
                    FxEffect.Material.TRANSLUCENT, 0.0f);
        }
    }

    /**
     * Long fingers of water forming over a circle, {@code grow} (0..1) of the way: five tendrils rising from the
     * pool and curling inward, drops falling from their tips.
     */
    public static void fingers(FxGeometry.Writer writer, double x, double y, double z, double radius, double grow,
                               double yaw, double time, ExpansionDetail detail, long seed, float fade) {
        double share = ease(grow);
        if (!(share > 0.0) || !(fade > 0.0f)) {
            return;
        }
        int count = detail.count((int) FINGERS.childRate(), 3);
        double height = radius * FINGERS.scale() * share;
        for (int finger = 0; finger < count; finger++) {
            double angle = yaw + (finger - (count - 1) / 2.0) * 0.55;
            double base = radius * FINGERS.radius();
            double bx = x + Math.cos(angle) * base;
            double bz = z + Math.sin(angle) * base;
            double sway = Math.sin(time * 2.0 + finger) * 0.15;
            WaterShapes.Path path = (t, out) -> {
                double inward = base * 0.6 * t * t;
                out[0] = bx - Math.cos(angle) * inward + sway * t;
                out[1] = y + height * t * (1.0 - 0.15 * t);
                out[2] = bz - Math.sin(angle) * inward;
            };
            WaterShapes.band(writer, path, 10, (float) Math.max(0.15, radius * 0.16), Colors.INK, Colors.MAGENTA,
                    detail.alpha(FINGERS.alpha() * fade), true, 0.6f);
            double[] tip = new double[3];
            path.point(0.9, tip);
            double fall = (time * 1.6 + finger * 0.31) % 1.0;
            if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
                writer.glow(tip[0], tip[1] - fall * fall * height * 0.9, tip[2], 0.18f,
                        Colors.alpha(Colors.LILAC, detail.alpha(0.7f * fade * (float) (1.0 - fall))),
                        FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
    }

    // --------------------------------------------------------------------------------------------- Hands.

    /**
     * The liquid round a standing hand, from its base on the ground to its top (its fingertips): a ring of foam
     * at its base, bubbles rising inside it, drips running off its fingers and down its sides.
     *
     * @param width the hand's width, blocks
     */
    public static void liquid(FxGeometry.Writer writer, double bx, double by, double bz, double tx, double ty,
                              double tz, double width, double time, ExpansionDetail detail, long seed, float fade) {
        double height = ty - by;
        if (!(height > 0.2) || !(fade > 0.0f) || !(width > 0.1)) {
            return;
        }
        float alpha = detail.alpha(LIQUID.alpha() * fade);
        double reach = width * 0.75;
        WaterShapes.foamTinted(writer, WaterShapes.ring(bx, by + 0.1, bz, WaterShapes.Plane.GROUND, reach,
                        reach * 0.08, 4, time * 2.0, 0.0, 1.0), detail.count(10, 4), width * 0.45, width * 0.25,
                FOAM_TINT, alpha, time, seed);
        WaterShapes.ripples(writer, bx, by + 0.05, bz, WaterShapes.Plane.GROUND, width * 1.6, detail.count(2, 1),
                time, 1.2, 0.05, Colors.LILAC, alpha * 0.7f, seed + 1);
        // Bubbles rising inside the hand, following its lean from base to top.
        if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
            int bubbles = detail.count((int) Math.ceil(height * LIQUID.childRate()), 2);
            for (int bubble = 0; bubble < bubbles; bubble++) {
                double climb = time * LIQUID.speed() / height + UltimateShapes.noise(seed, bubble);
                double share = climb - Math.floor(climb);
                double angle = UltimateShapes.noise(seed, bubble + 30) * TAU + share * 3.0;
                double reachIn = width * LIQUID.radius() * Math.sqrt(UltimateShapes.noise(seed, bubble + 60));
                float fadeIn = (float) Math.min(1.0, Math.min(share * 5.0, (1.0 - share) * 5.0));
                writer.bubble(bx + (tx - bx) * share + Math.cos(angle) * reachIn, by + height * share,
                        bz + (tz - bz) * share + Math.sin(angle) * reachIn,
                        (float) (width * (0.08 + 0.1 * UltimateShapes.noise(seed, bubble + 90))),
                        Colors.alpha(Colors.LILAC, alpha * fadeIn), bubble);
            }
        }
        // Drips running off the fingertips, down the outside and onto the ground.
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            int drips = detail.count(6, 2);
            for (int drip = 0; drip < drips; drip++) {
                double fall = time * 0.9 + UltimateShapes.noise(seed, drip + 120);
                fall -= Math.floor(fall);
                double angle = drip * TAU / drips + UltimateShapes.noise(seed, drip + 150);
                double out = width * (0.45 + 0.1 * fall);
                double share = 1.0 - fall * fall;
                double px = bx + (tx - bx) * share + Math.cos(angle) * out;
                double py = by + height * share;
                double pz = bz + (tz - bz) * share + Math.sin(angle) * out;
                writer.segment(px, py + 0.35, pz, 0.03f, Colors.alpha(Colors.LILAC, 0.0f), px, py, pz, 0.12f,
                        Colors.alpha(Colors.mix(Colors.LILAC, Colors.PEARL, 0.4f), alpha),
                        FxEffect.Material.TRANSLUCENT, 0.0f);
            }
        }
    }

    /**
     * A splash of dark water, {@code age} seconds after a hand burst out of the ground or slammed down on it: a
     * crown of ink and violet, a low wall spreading out, foam and bubbles.
     */
    public static void splash(FxGeometry.Writer writer, double x, double y, double z, double radius, double age,
                              double time, ExpansionDetail detail, long seed, float fade) {
        double share = age / SPLASH.seconds();
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(SPLASH.alpha() * fade) * (float) (1.0 - share * share);
        WaterShapes.crown(writer, x, y, z, Math.max(0.4, radius * 0.4), radius * 0.9, Math.min(0.99, share * 1.3),
                detail.count(10, 5), Colors.VIOLET, Colors.LILAC, alpha, seed);
        double reach = radius * 1.6 * (1.0 - (1.0 - share) * (1.0 - share));
        WaterShapes.wall(writer, x, y, z, Math.max(0.4, reach), radius * 0.35 * (1.0 - share),
                detail.count((int) Math.ceil(reach * 4.0), 10), Colors.INK, FOAM_TINT, alpha, time, seed + 1);
        WaterShapes.foamTinted(writer, WaterShapes.ring(x, y + 0.1, z, WaterShapes.Plane.GROUND, Math.max(0.3, reach),
                0.0, 0, 0.0, 0.0, 1.0), detail.count(10, 4), radius * 0.22, radius * 0.25, FOAM_TINT, alpha * 0.7f,
                time, seed + 2);
    }

    /**
     * The spray of a throw, {@code age} seconds after it: drops flung from a hand along a direction (need not be
     * of length 1), arcing and falling.
     */
    public static void spray(FxGeometry.Writer writer, double x, double y, double z, double dx, double dy, double dz,
                             double age, ExpansionDetail detail, long seed, float fade) {
        double share = age / SPRAY.seconds();
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(share >= 0.0) || share >= 1.0 || !(fade > 0.0f) || !(length > 1.0e-6)
                || !writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            return;
        }
        float alpha = detail.alpha(SPRAY.alpha() * fade * (float) (1.0 - share));
        int drops = detail.count((int) SPRAY.childRate(), 4);
        for (int drop = 0; drop < drops; drop++) {
            double speed = SPRAY.speed() * (0.5 + 0.5 * UltimateShapes.noise(seed, drop));
            double spread = (UltimateShapes.noise(seed, drop + 20) - 0.5) * 0.7;
            double lift = (UltimateShapes.noise(seed, drop + 40) - 0.3) * 0.6;
            double vx = dx / length + spread * dz / length;
            double vz = dz / length - spread * dx / length;
            double vy = dy / length + lift;
            double px = x + vx * speed * age;
            double py = y + vy * speed * age - 4.9 * age * age;
            double pz = z + vz * speed * age;
            double tail = 0.06;
            writer.segment(px - vx * speed * tail, py - (vy * speed - 9.8 * age) * tail, pz - vz * speed * tail,
                    0.04f, Colors.alpha(Colors.LILAC, 0.0f), px, py, pz, 0.13f, Colors.alpha(Colors.mix(Colors.LILAC,
                            Colors.PEARL, 0.3f), alpha), FxEffect.Material.TRANSLUCENT, 0.0f);
        }
    }

    /**
     * A hand dissolving into big bubbles after it broke, {@code age} seconds after: bubbles burst out at several
     * heights along it, some splitting into small ones; a dark pool fades where it stood.
     */
    public static void dissolve(FxGeometry.Writer writer, double bx, double by, double bz, double height,
                                double width, double age, ExpansionDetail detail, long seed, float fade) {
        if (!(age >= 0.0) || age >= DISSOLVE.seconds() + 1.0 || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(DISSOLVE.alpha() * fade);
        int levels = detail.count((int) DISSOLVE.childRate(), 2);
        for (int level = 0; level < levels; level++) {
            double up = height * (level + 0.5) / levels;
            WaterShapes.burst(writer, bx, by + up, bz, detail.count(4, 2), age - level * 0.08, DISSOLVE.speed(),
                    width * DISSOLVE.scale() * 0.5, 0.7, DISSOLVE.seconds(), Colors.LILAC, alpha, seed + level);
        }
        float pool = (float) Math.max(0.0, 1.0 - age / (DISSOLVE.seconds() + 1.0)) * fade;
        WaterShapes.pool(writer, bx, by + 0.04, bz, width * 1.4, Colors.VIOLET, detail.alpha(0.5f * pool),
                detail.count(3, 1));
    }

    // --------------------------------------------------------------------------------------------- Clutch.

    /**
     * The clutch before the crush: a great pool round the centre under the gathered hands, foam round its edge and
     * fingers of water rising at each hand's place on the ring, lifting with the hands and leaning in as they close.
     *
     * @param ring   the ring's radius now ({@link HandsTimeline#ringRadiusAt})
     * @param lift   how high the hands are lifted now ({@link HandsTimeline#clutchLiftAt})
     * @param angles each hand's angle round the ring, radians (where the hands stand, or
     *               {@link HandsTimeline#ringAngle} for hands not seen)
     * @param castSeed the cast's steady randomness
     */
    public static void clutch(FxGeometry.Writer writer, double x, double y, double z, double ring, double lift,
                              double[] angles, long castSeed, double time, ExpansionDetail detail, float fade) {
        int count = angles.length;
        if (count <= 0 || !(ring > 0.1) || !(fade > 0.0f)) {
            return;
        }
        float alpha = detail.alpha(CLUTCH.alpha() * fade);
        double pool = ring + 2.0;
        WaterShapes.pool(writer, x, y + 0.04, z, pool, Colors.INK, alpha, detail.count(6, 3));
        WaterShapes.ripples(writer, x, y + 0.06, z, WaterShapes.Plane.GROUND, pool, detail.count(3, 1), -time, 2.0,
                0.04, Colors.MAGENTA, alpha * 0.7f, castSeed);
        WaterShapes.foamTinted(writer, WaterShapes.ring(x, y + 0.1, z, WaterShapes.Plane.GROUND, pool, pool * 0.03, 6,
                        time, 0.0, 1.0), detail.count((int) Math.ceil(pool * 3.0), 8), 0.8, 0.5, FOAM_TINT, alpha,
                time, castSeed + 1);
        for (double angle : angles) {
            double hx = x + Math.cos(angle) * ring;
            double hz = z + Math.sin(angle) * ring;
            double height = 1.5 + lift * 1.6;
            WaterShapes.band(writer, (t, out) -> {
                double inward = ring * 0.25 * t * t;
                out[0] = hx - Math.cos(angle) * inward;
                out[1] = y + height * t;
                out[2] = hz - Math.sin(angle) * inward;
            }, 8, 0.45f, Colors.INK, Colors.MAGENTA, alpha * 0.8f, true, 0.6f);
        }
        WaterShapes.rising(writer, x, y + 0.2, z, pool * 0.8, 3.0 + lift, detail.count(14, 4), time, 1.4, 0.6,
                Colors.LILAC, alpha, castSeed + 2);
    }

    /**
     * The crush, {@code age} seconds after the hands met: a shock wave of water spreading to {@code radius}, the
     * fingers bursting into big bubbles at each hand's place ({@code angles} round a ring of {@code ring}),
     * streams of foam running out from the centre, a wide puddle fading over {@code linger} seconds and swirls
     * where the hands sink.
     */
    public static void crush(FxGeometry.Writer writer, double x, double y, double z, double radius, double ring,
                             double lift, double[] angles, long castSeed, double age, double linger, double time,
                             ExpansionDetail detail, float fade) {
        int count = angles.length;
        if (!(age >= 0.0) || !(fade > 0.0f) || !(radius > 0.5)) {
            return;
        }
        float alpha = detail.alpha(CRUSH.alpha() * fade);
        double share = age / CRUSH.seconds();
        if (share < 1.0) {
            float left = (float) (1.0 - share);
            for (int wave = 0; wave < 2; wave++) {
                double since = share - wave * 0.25;
                if (since <= 0.0) {
                    continue;
                }
                double reach = radius * (1.0 - (1.0 - since) * (1.0 - since)) * (1.0 - wave * 0.25);
                WaterShapes.wall(writer, x, y, z, Math.max(0.5, reach), radius * CRUSH.scale() * left,
                        detail.count((int) Math.ceil(reach * TAU * CRUSH.childRate() / 2.0), 12),
                        wave == 0 ? Colors.VIOLET : Colors.INK, FOAM_TINT, alpha * left, time, castSeed + wave);
            }
            if (age < 0.2 && writer.accepts(FxEffect.Material.ADDITIVE)) {
                writer.glow(x, y + 1.5, z, (float) (radius * 0.8), Colors.alpha(Colors.MAGENTA,
                        detail.alpha((float) (0.4 * (1.0 - age / 0.2)) * fade)), FxEffect.Material.ADDITIVE, 1.0f);
            }
        }
        // The fingers bursting into big bubbles at each hand's place.
        for (int hand = 0; hand < count; hand++) {
            double angle = angles[hand];
            WaterShapes.burst(writer, x + Math.cos(angle) * ring, y + 1.5 + lift, z + Math.sin(angle) * ring,
                    detail.count(3, 1), age - hand * 0.03, 5.0, 0.9, 0.6, 2.4, Colors.LILAC, alpha,
                    castSeed + hand * 13L);
        }
        // Streams of foam running out from the centre.
        double runs = Math.min(1.0, age / 1.2);
        float foamLeft = (float) Math.max(0.0, 1.0 - age / Math.max(1.0, linger * 0.6)) * fade;
        if (foamLeft > 0.0f) {
            int streams = detail.count(10, 4);
            for (int stream = 0; stream < streams; stream++) {
                double angle = stream * TAU / streams + UltimateShapes.noise(castSeed, stream) * 0.4;
                double reach = radius * runs * (0.7 + 0.3 * UltimateShapes.noise(castSeed, stream + 10));
                WaterShapes.foamTinted(writer, (t, out) -> {
                    out[0] = x + Math.cos(angle + t * 0.3) * reach * t;
                    out[1] = y + 0.12;
                    out[2] = z + Math.sin(angle + t * 0.3) * reach * t;
                }, detail.count(6, 2), 0.7, 0.4, FOAM_TINT, detail.alpha(0.8f * foamLeft), time, castSeed + stream);
            }
        }
        // The puddle, and swirls where the hands sink.
        float puddle = (float) Math.max(0.0, 1.0 - age / Math.max(1.0, linger)) * fade;
        if (puddle > 0.0f) {
            WaterShapes.pool(writer, x, y + 0.04, z, radius * Math.min(1.0, 0.3 + runs * 0.7), Colors.VIOLET,
                    detail.alpha(0.55f * puddle), detail.count(6, 2));
            double sink = Math.min(1.0, age / (HandsTimeline.SINK_TICKS / 20.0));
            if (sink < 1.0 && detail.has(FxQuality.MEDIUM)) {
                for (double angle : angles) {
                    double swirl = 1.2 * (1.0 - sink);
                    WaterShapes.line(writer, WaterShapes.spiral(x + Math.cos(angle) * ring, y + 0.08,
                                    z + Math.sin(angle) * ring, WaterShapes.Plane.GROUND, 0.1, Math.max(0.15, swirl),
                                    1.5, -time * 4.0), 14, 0.08f, Colors.alpha(Colors.MAGENTA, 0.0f),
                            Colors.alpha(Colors.LILAC, detail.alpha(0.8f * puddle * (float) (1.0 - sink))),
                            FxEffect.Material.EMISSIVE, 1.2f);
                }
            }
        }
    }

    /** The angles of {@code count} hands round the clutch's ring as the server places them when none are seen. */
    public static double[] ringAngles(int count, long seed) {
        double[] angles = new double[Math.max(0, count)];
        for (int hand = 0; hand < angles.length; hand++) {
            angles[hand] = HandsTimeline.ringAngle(hand, angles.length, seed);
        }
        return angles;
    }

    private static double ease(double share) {
        double clamped = Double.isFinite(share) ? Math.max(0.0, Math.min(1.0, share)) : 0.0;
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
