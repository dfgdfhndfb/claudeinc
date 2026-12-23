package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.game.FxAnchors;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.fx.render.FxRenderer;
import com.example.bubblegun.client.ranger.logic.TideCorona;
import com.example.bubblegun.client.tide.TideAudio;
import com.example.bubblegun.client.tide.TideBowVfx;
import com.example.bubblegun.client.tide.TideDetail;
import com.example.bubblegun.client.tide.logic.TideBowShapes;
import com.example.bubblegun.client.ultimate.logic.BudgetWriter;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.vfx.VfxProfile;
import com.example.bubblegun.client.vfx.VfxTint;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.core.RangerWeaponSpec;
import com.example.bubblegun.ranger.core.TideChargeStages;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The Divine Tidebreaker's water flame while its string is drawn ({@link TideCorona}), for every player drawing it
 * near the camera: the local player in first and third person, and anyone else seen drawing it. Each frame it
 * follows every holder's draw (the local player's predicted, others' from the server's events), places the corona
 * along the drawn spear (from the weapon's recorded {@code grip_l}, on the string, to its {@code muzzle}), and
 * writes it with the effects (drawn in their passes, so it blooms and blends like them and is kept out of the lens
 * by {@code ScreenGuard}). A drawer's water roars louder and higher as the draw grows, splashes when the draw is
 * full and falls silent when it ends.
 *
 * <p>Bounded: at most {@link #MAX_DRAWERS} holders, none farther than {@link #RANGE} blocks, each within its
 * quality's {@link TideCorona.Budget} (half of it beyond {@link #DETAIL_RANGE}). Holders are forgotten when they
 * stop, leave or the world changes.
 */
@Environment(EnvType.CLIENT)
public final class TidebreakerDrawFx implements FxGeometry {

    /** Holders drawn at once at most (the local player always among them). */
    public static final int MAX_DRAWERS = 8;
    /** Holders farther from the camera than this are not drawn, blocks. */
    public static final double RANGE = 48.0;
    /** Beyond this the corona is drawn with half its budget, blocks. */
    public static final double DETAIL_RANGE = 20.0;

    private static final TidebreakerDrawFx INSTANCE = new TidebreakerDrawFx();
    /** The anchored bone on the string where the spear is nocked. */
    private static final String NOCK = "grip_l";
    /** How far the spear's head reaches past the muzzle, share of the nock-to-muzzle length. */
    private static final double HEAD_REACH = 0.35;
    /** A shot heard within this many ticks of a draw ending makes it a release (else a cancel). */
    private static final float RELEASE_GRACE_TICKS = 4.0f;
    /** The longest frame step the corona is advanced by, seconds (a hitch must not skip its flare). */
    private static final float MAX_STEP = 0.1f;
    /** Where the corona sits without a recorded bow: ahead of, right of and below the eyes, blocks. */
    private static final double FALLBACK_AHEAD = 0.45;
    private static final double FALLBACK_RIGHT = 0.22;
    private static final double FALLBACK_DOWN = 0.2;
    private static final double FALLBACK_LENGTH = 0.7;
    /** The roar's loudness: at the first wisps and at a full draw (times the effects volume). */
    private static final float ROAR_QUIET = 0.08f;
    private static final float ROAR_LOUD = 0.5f;
    /** The roar's pitch at the first wisps and at a full draw. */
    private static final float ROAR_LOW = 0.75f;
    private static final float ROAR_HIGH = 1.15f;
    /** How fast the roar dies away once the draw ends, loudness per tick. */
    private static final float ROAR_FADE = 0.08f;
    private static final float FLARE_VOLUME = 0.85f;
    /** The draw's sounds play this far below the eyes, blocks (at the bow). */
    private static final double SOUND_DROP = 0.3;
    /** The first stage's sound follows the string's forming by this long, ticks. */
    private static final int STAGE_SOUND_DELAY_TICKS = 3;
    /** A loosed arrow is heard whistling off this long after the release, ticks. */
    private static final int FLIGHT_SOUND_DELAY_TICKS = 2;
    /** The spill's pitch: the Abyssal Pressure stage heard low, as the charge sinks back. */
    private static final float SPILL_PITCH = 0.75f;
    /** Each stage's sound ({@code tide.bow.*}), by stage index. */
    private static final String[] STAGE_SOUNDS = {"bow.stage_condensation", "bow.stage_bubbles",
        "bow.stage_compression", "bow.stage_abyssal", "bow.stage_divine"};
    /** In first person the arrow's layers are drawn up to this stage only, and fainter (the halo would fill the
     * view; the corona's flare marks the full draw there). */
    private static final int FIRST_PERSON_TOP_STAGE = TideBowShapes.ABYSSAL_PRESSURE;
    private static final float FIRST_PERSON_FADE = 0.55f;

    private static final SoundEvent ROAR = SoundEvent.of(Identifier.of("bubblegun",
            "ranger.vfx.special.tide_draw_roar"));
    private static final SoundEvent FLARE = SoundEvent.of(Identifier.of("bubblegun",
            "ranger.vfx.special.tide_draw_flare"));

    /** One player drawing the Tidebreaker. */
    private static final class Drawer {
        private final AbstractClientPlayerEntity player;
        private final TideCorona.State state = new TideCorona.State();
        @Nullable
        private TideCorona.Place place;
        @Nullable
        private Vec3d lastPosition;
        @Nullable
        private Roar roar;
        private boolean flared;
        private boolean forgotten;
        private boolean nearby;
        /** The last charge stage heard (−1: none yet this draw). */
        private int stage = -1;
        /** The draw a spilled charge was held back to, or −1 while it has not spilled. */
        private float spilled = -1.0f;

        Drawer(AbstractClientPlayerEntity player) {
            this.player = player;
        }
    }

    private final Map<Integer, Drawer> drawers = new HashMap<>();
    private final BudgetWriter layerBudget = new BudgetWriter();
    private final int[] palette = new int[7];
    private final double[] found = new double[3];
    @Nullable
    private ClientWorld world;
    private long lastFrame;
    private float clock;
    private boolean visible;
    @Nullable
    private Vec3d lastCamera;
    @Nullable
    private Quaternionf lastRotation;

    private TidebreakerDrawFx() {
    }

    /** The one instance. */
    public static TidebreakerDrawFx get() {
        return INSTANCE;
    }

    /** Hooks it into the effects renderer and the frame. Call once from the ranger's client entrypoint. */
    public static void register() {
        FxRenderer.addGeometry(INSTANCE);
        WorldRenderEvents.START.register(INSTANCE::prepare);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(INSTANCE::clear));
    }

    /** How many players' coronas are drawn now. */
    public int count() {
        int count = 0;
        for (Drawer drawer : drawers.values()) {
            if (drawer.state.active() && drawer.nearby) {
                count++;
            }
        }
        return count;
    }

    /** The local player's corona, or null if they are not drawing the Tidebreaker. */
    @Nullable
    public TideCorona.State local() {
        MinecraftClient client = MinecraftClient.getInstance();
        Drawer drawer = client.player == null ? null : drawers.get(client.player.getId());
        return drawer == null ? null : drawer.state;
    }

    /**
     * An event of a Tidebreaker held by {@code shooter} (predicted for the local player, from the server for
     * others): the draw's stage sounds, the spill back to Abyssal Pressure, the full draw's chime and the release.
     */
    public void onEvent(Entity shooter, RangerEvent event, float power) {
        Drawer drawer = drawers.get(shooter.getId());
        Vec3d at = shooter.getEyePos().add(0.0, -SOUND_DROP, 0.0);
        switch (event) {
            case DRAW_START -> {
                if (drawer != null) {
                    drawer.stage = 0;
                    drawer.spilled = -1.0f;
                }
                TideAudio.play("bow.string_form", at, 0.6f, 1.0f);
                TideAudio.later("bow.stage_condensation", at, 0.45f, 1.0f, STAGE_SOUND_DELAY_TICKS);
            }
            case CHARGE_STAGE -> {
                int stage = TideChargeStages.stageIndex(power, TideChargeStages.STAGES);
                int before = drawer == null ? -1 : drawer.stage;
                if (before >= 0 && stage < before) {
                    // Held too long at full: the overcharged core spills back to Abyssal Pressure.
                    drawer.spilled = power;
                    TideAudio.play("bow.stage_abyssal", at, 0.8f, SPILL_PITCH);
                    TideAudio.play("bow.prismatic_burst", at, 0.45f, SPILL_PITCH);
                    TideBowVfx.get().spilled(shooter);
                } else if (stage > 0) {
                    TideAudio.play(STAGE_SOUNDS[stage], at, 0.55f + 0.08f * stage, 1.0f);
                    TideAudio.play("bow.draw", at, 0.35f, 0.9f + 0.06f * stage);
                }
                if (drawer != null) {
                    drawer.stage = stage;
                }
            }
            case CHARGE_FULL -> TideAudio.play("bow.max_charge", at, 0.8f, 1.0f);
            case FIRE, FIRE_CHARGED -> {
                boolean spear = event == RangerEvent.FIRE_CHARGED && power >= RangerWeaponSpec.FULL_CHARGE;
                TideAudio.play(spear ? "bow.release_full" : "bow.release", at, spear ? 1.0f : 0.75f,
                        spear ? 1.0f : 1.1f - 0.2f * power);
                TideAudio.later(spear ? "bow.spear_flight" : "bow.flight", at, spear ? 0.9f : 0.5f, 1.0f,
                        FLIGHT_SOUND_DELAY_TICKS);
            }
            case EQUIP -> {
                TideAudio.play("bow.equip", at, 0.7f, 1.0f);
                TideBowVfx.get().equipped(shooter);
            }
            default -> {
            }
        }
    }

    /** Forgets every drawer and silences their roars (a world change). */
    public void clear() {
        for (Drawer drawer : drawers.values()) {
            drawer.forgotten = true;
        }
        drawers.clear();
        visible = false;
        clock = 0.0f;
        lastFrame = 0L;
        lastCamera = null;
        lastRotation = null;
    }

    /** Follows every holder's draw and places their coronas for this frame. */
    private void prepare(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != world) {
            clear();
            world = client.world;
        }
        Camera camera = context.camera();
        Vec3d cameraPos = camera.getPos();
        Quaternionf rotation = new Quaternionf(camera.getRotation());
        if (world == null || client.player == null) {
            remember(cameraPos, rotation);
            return;
        }
        long frame = System.nanoTime();
        float step = lastFrame == 0L ? 0.0f : Math.max(0.0f, Math.min(MAX_STEP, (frame - lastFrame) / 1.0e9f));
        lastFrame = frame;
        if (client.isPaused()) {
            step = 0.0f;
        }
        float tickDelta = context.tickCounter().getTickDelta(true);
        boolean firstPersonView = client.options.getPerspective().isFirstPerson();
        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            follow(client, player, step, tickDelta, cameraPos, rotation, firstPersonView);
        }
        boolean any = false;
        Iterator<Drawer> iterator = drawers.values().iterator();
        while (iterator.hasNext()) {
            Drawer drawer = iterator.next();
            if (drawer.player.isRemoved() || drawer.player.getWorld() != world || !drawer.state.active()) {
                drawer.forgotten = true;
                iterator.remove();
            } else if (drawer.nearby && drawer.place != null) {
                any = true;
            }
        }
        // The clock only runs while someone draws, so it never grows large enough to lose precision.
        clock = any ? clock + step : 0.0f;
        visible = any && VisualConfig.get().particles();
        if (visible) {
            readPalette();
        }
        remember(cameraPos, rotation);
    }

    /** Advances one player's corona and places it. */
    private void follow(MinecraftClient client, AbstractClientPlayerEntity player, float step, float tickDelta,
                        Vec3d cameraPos, Quaternionf rotation, boolean firstPersonView) {
        RangerHeld.Weapon weapon = RangerHeld.held(player);
        boolean holding = weapon != null && TidebreakerBlast.WEAPON.equals(weapon.id());
        Drawer drawer = drawers.get(player.getId());
        if (!holding && drawer == null) {
            return;
        }
        boolean local = player == client.player;
        double distanceSquared = player.getLerpedPos(tickDelta).squaredDistanceTo(cameraPos);
        float draw = holding ? RangerAnimations.chargeProgress(player, tickDelta) : 0.0f;
        if (drawer != null && !(draw > 0.0f)) {
            drawer.stage = -1;
            drawer.spilled = -1.0f;
        } else if (drawer != null && drawer.spilled >= 0.0f) {
            // Others' draws are timed from their start, which knows nothing of the spill the server reported.
            draw = Math.min(draw, drawer.spilled);
        }
        if (drawer == null) {
            if (!(draw > 0.0f) || distanceSquared > RANGE * RANGE || (!local && drawers.size() >= MAX_DRAWERS)) {
                return;
            }
            drawer = new Drawer(player);
            drawer.stage = TideChargeStages.stageIndex(draw, TideChargeStages.STAGES);
            drawers.put(player.getId(), drawer);
        }
        drawer.nearby = distanceSquared <= RANGE * RANGE;
        RangerAnimations.Played shot = holding ? RangerAnimations.shot(player, tickDelta) : null;
        boolean released = shot != null && shot.elapsed(player, tickDelta) <= RELEASE_GRACE_TICKS;
        drawer.state.advance(draw, released, step);
        if (holding && draw > 0.0f) {
            place(drawer, local && firstPersonView, tickDelta, cameraPos, rotation);
        } else if (drawer.place != null) {
            TideCorona.Place last = drawer.place;
            drawer.place = new TideCorona.Place(last.tailX(), last.tailY(), last.tailZ(), last.headX(),
                    last.headY(), last.headZ(), cameraPos.x, cameraPos.y, cameraPos.z, last.firstPerson());
        }
        sound(client, drawer);
    }

    /**
     * Places a corona along the drawn spear: where the bow's nock and muzzle were drawn last frame, moved by how far
     * the holder (or, in first person, the camera) moved since, so the corona does not trail a frame behind.
     */
    private void place(Drawer drawer, boolean firstPerson, float tickDelta, Vec3d cameraPos, Quaternionf rotation) {
        AbstractClientPlayerEntity player = drawer.player;
        Vec3d position = player.getLerpedPos(tickDelta);
        Vec3d muzzle = anchor(player, RangerFx.MUZZLE);
        Vec3d nock = anchor(player, NOCK);
        if (muzzle == null || nock == null || muzzle.squaredDistanceTo(nock) < 1.0e-4) {
            Vec3d look = player.getRotationVec(tickDelta);
            Vec3d right = new Vec3d(-look.z, 0.0, look.x);
            right = right.lengthSquared() > 1.0e-6 ? right.normalize() : new Vec3d(1.0, 0.0, 0.0);
            nock = player.getCameraPosVec(tickDelta).add(look.multiply(FALLBACK_AHEAD))
                    .add(right.multiply(FALLBACK_RIGHT)).add(0.0, -FALLBACK_DOWN, 0.0);
            muzzle = nock.add(look.multiply(FALLBACK_LENGTH));
        } else if (firstPerson && lastCamera != null && lastRotation != null) {
            muzzle = reproject(muzzle, cameraPos, rotation);
            nock = reproject(nock, cameraPos, rotation);
        } else if (drawer.lastPosition != null) {
            Vec3d moved = position.subtract(drawer.lastPosition);
            muzzle = muzzle.add(moved);
            nock = nock.add(moved);
        }
        drawer.lastPosition = position;
        Vec3d head = muzzle.add(muzzle.subtract(nock).multiply(HEAD_REACH));
        drawer.place = new TideCorona.Place(nock.x, nock.y, nock.z, head.x, head.y, head.z, cameraPos.x, cameraPos.y,
                cameraPos.z, firstPerson);
    }

    /** A bone of the holder's bow as it was last drawn, or null if it was not drawn lately. */
    @Nullable
    private Vec3d anchor(AbstractClientPlayerEntity player, String bone) {
        return FxAnchors.find(player, bone, found) ? new Vec3d(found[0], found[1], found[2]) : null;
    }

    /** A point recorded relative to last frame's camera, carried along to where it is relative to this one's. */
    private Vec3d reproject(Vec3d point, Vec3d cameraPos, Quaternionf rotation) {
        Vec3d before = lastCamera == null ? cameraPos : lastCamera;
        Quaternionf turned = lastRotation == null ? rotation : lastRotation;
        Vector3f local = new Vector3f((float) (point.x - before.x), (float) (point.y - before.y),
                (float) (point.z - before.z));
        turned.conjugate(new Quaternionf()).transform(local);
        rotation.transform(local);
        return cameraPos.add(local.x(), local.y(), local.z());
    }

    private void remember(Vec3d cameraPos, Quaternionf rotation) {
        lastCamera = cameraPos;
        lastRotation = rotation;
    }

    /** Starts a drawer's roar as a draw begins and splashes when it becomes full. */
    private static void sound(MinecraftClient client, Drawer drawer) {
        float volume = VisualConfig.get().effectsVolume();
        TideCorona.Phase phase = drawer.state.phase();
        boolean drawing = phase == TideCorona.Phase.DRAWING || phase == TideCorona.Phase.FULL;
        if (volume <= 0.0f || !drawer.nearby) {
            return;
        }
        if (drawing && (drawer.roar == null || drawer.roar.isDone())) {
            drawer.roar = new Roar(drawer, drawer.player.getRandom());
            client.getSoundManager().play(drawer.roar);
        }
        if (drawer.state.flare() >= 0.0f && !drawer.flared && client.world != null) {
            drawer.flared = true;
            Vec3d at = drawer.player.getEyePos();
            client.world.playSound(at.x, at.y - 0.3, at.z, FLARE, SoundCategory.PLAYERS, FLARE_VOLUME * volume,
                    0.95f + 0.1f * drawer.player.getRandom().nextFloat(), false);
        } else if (drawer.state.sinceFull() < 0.0f) {
            drawer.flared = false;
        }
    }

    private void readPalette() {
        VfxProfile profile = VfxDirector.get().profile(TidebreakerBlast.WEAPON + RangerProjectileVfx.CHARGED);
        String[] keys = {"shell", "rim", "glow", "accent", "foam", "core", "deep"};
        int[] fallbacks = {0xFF3FE6E0, 0xFF9AF4FF, 0xFF5AF0FF, 0xFF7A4BFF, 0xFFF2FBFF, 0xFFEFFFFD, 0xFF123A6E};
        for (int index = 0; index < keys.length; index++) {
            palette[index] = profile.color(new VfxTint(keys[index], fallbacks[index]));
        }
    }

    @Override
    public boolean hasGeometry() {
        return visible;
    }

    @Override
    public void emit(FxGeometry.Writer writer) {
        FxQuality quality = FxEngine.get().settings().quality();
        TideCorona.Budget budget = TideCorona.Budget.of(quality);
        TideCorona.Budget far = budget.scaled(0.5f);
        for (Drawer drawer : drawers.values()) {
            TideCorona.Place place = drawer.place;
            if (place == null || !drawer.nearby || !drawer.state.active()) {
                continue;
            }
            double dx = place.headX() - place.cameraX();
            double dy = place.headY() - place.cameraY();
            double dz = place.headZ() - place.cameraZ();
            boolean near = dx * dx + dy * dy + dz * dz <= DETAIL_RANGE * DETAIL_RANGE;
            TideCorona.draw(writer, drawer.state, place, near ? budget : far, palette, clock);
            layers(writer, drawer, place);
        }
    }

    /**
     * The charge stages on the nocked arrow ({@link TideBowShapes#charge}): each stage reached adds its layer, the
     * last pulsing while the full draw is held; gone the moment the draw ends (the arrow has left).
     */
    private void layers(FxGeometry.Writer writer, Drawer drawer, TideCorona.Place place) {
        TideCorona.Phase phase = drawer.state.phase();
        if (phase != TideCorona.Phase.DRAWING && phase != TideCorona.Phase.FULL) {
            return;
        }
        ExpansionDetail detail = TideDetail.at(new Vec3d(place.headX(), place.headY(), place.headZ()), RANGE);
        if (detail == null) {
            return;
        }
        float draw = drawer.state.draw();
        int stage = TideChargeStages.stageIndex(draw, TideChargeStages.STAGES);
        float fade = 1.0f;
        if (place.firstPerson()) {
            stage = Math.min(stage, FIRST_PERSON_TOP_STAGE);
            fade = FIRST_PERSON_FADE;
        }
        TideBowShapes.charge(layerBudget.start(writer, detail.budget()), place.tailX(), place.tailY(),
                place.tailZ(), place.headX(), place.headY(), place.headZ(), stage,
                TideChargeStages.progressInStage(draw), phase == TideCorona.Phase.FULL, clock, detail,
                drawer.player.getId() * 31L + drawer.state.round(), fade);
    }

    /** A drawer's rushing water: louder and higher as the draw grows, raging while held, dying once it ends. */
    private static final class Roar extends MovingSoundInstance {

        private final Drawer drawer;

        Roar(Drawer drawer, Random random) {
            super(ROAR, SoundCategory.PLAYERS, random);
            this.drawer = drawer;
            this.repeat = true;
            this.repeatDelay = 0;
            this.attenuationType = SoundInstance.AttenuationType.LINEAR;
            this.volume = 0.01f;
            this.pitch = ROAR_LOW;
            follow();
        }

        @Override
        public void tick() {
            TideCorona.Phase phase = drawer.state.phase();
            boolean drawing = phase == TideCorona.Phase.DRAWING || phase == TideCorona.Phase.FULL;
            if (drawer.forgotten || drawer.player.isRemoved() || !drawing) {
                this.volume -= ROAR_FADE;
                if (this.volume <= 0.01f || drawer.forgotten || drawer.player.isRemoved()) {
                    setDone();
                }
                return;
            }
            float strength = Math.min(1.0f, drawer.state.intensity());
            float surge = phase == TideCorona.Phase.FULL ? 0.04f * (float) Math.sin(drawer.player.age * 0.6) : 0.0f;
            this.volume = (ROAR_QUIET + (ROAR_LOUD - ROAR_QUIET) * strength) * VisualConfig.get().effectsVolume();
            this.pitch = ROAR_LOW + (ROAR_HIGH - ROAR_LOW) * strength + surge;
            follow();
        }

        @Override
        public boolean shouldAlwaysPlay() {
            return true;
        }

        private void follow() {
            this.x = drawer.player.getX();
            this.y = drawer.player.getEyeY() - 0.3;
            this.z = drawer.player.getZ();
        }
    }
}
