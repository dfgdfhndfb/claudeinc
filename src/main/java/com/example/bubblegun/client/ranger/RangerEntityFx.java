package com.example.bubblegun.client.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.fx.BubbleFX;
import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.ranger.logic.RangerStyles;
import com.example.bubblegun.client.ranger.logic.ShotLooks;
import com.example.bubblegun.client.ultimate.UltimateClientConfig;
import com.example.bubblegun.ranger.RangerLooks;
import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.WeaponCategory;
import com.example.bubblegun.ranger.entity.RangerCritterEntity;
import com.example.bubblegun.ranger.entity.RangerFieldEntity;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.visual.WeaponVisuals;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The effects of ranger projectiles, fields and critters over their lives, played as the client sees them come
 * and go (no packets): a projectile's trail, its weapon's own with its element or ammunition as a second layer
 * ({@link ShotLooks}, {@link RangerStyles#layer}) and, for special ammunition, its flight sound; its burst where it
 * ends, the same way (plus bubbles splitting off for splitting ammunition, and the weapon's critical accent); a
 * field's looping effect sized to its radius; a critter's wake and its foamy pop. Colours are the element's, or the
 * firing weapon's for plain shots. A sniper round passing close by whistles past the player, and so does a shot of
 * the Gate of a Thousand Bubbles ultimate (in its own voice, at most one every {@value #GATE_FLYBY_GAP} ticks: its
 * volleys are hundreds strong).
 *
 * <p>An entity that leaves the client because it went out of range or its chunk unloaded makes no burst; only
 * destroyed ones within sight do.
 */
@Environment(EnvType.CLIENT)
public final class RangerEntityFx {

    /** Bursts further than this from the camera are not played, blocks. */
    private static final double BURST_RANGE = 96.0;
    /** A sniper round within this distance of the camera whistles past, blocks. */
    private static final double FLYBY_RANGE = 5.0;
    private static final float FLYBY_VOLUME = 0.9f;
    /** The weapon id the Gate of a Thousand Bubbles' shots carry (the ultimate's id; no ranger weapon has it). */
    private static final String GATE_WEAPON = UltimateKind.THOUSAND_GATE.id();
    /** The gate's shots whistle past in the ultimate's own voice. */
    private static final Identifier GATE_FLYBY = Identifier.of(BubbleGunMod.MOD_ID,
            "ultimate." + GATE_WEAPON + ".motion");
    /** The fewest client ticks between two gate shots whistling past. */
    private static final int GATE_FLYBY_GAP = 4;
    private static final float GATE_FLYBY_VOLUME = 0.6f;
    private static final float FLIGHT_VOLUME = 0.5f;
    /** The smallest scale a projectile's trail and burst are played at. */
    private static final float MIN_TRAIL_SCALE = 0.2f;
    private static final float MIN_HIT_SCALE = 0.3f;
    /** Ammunition that bursts into more bubbles where it ends. */
    private static final Set<String> SPLITTING = Set.of("splitter_bubble_ammo", "recursive_bubble_ammo",
            "bubbleception_ammo", "gunshot_bubble_ammo", "bubble_barrage_ammo");

    /** Sniper rounds in flight that have not whistled past yet. */
    private static final Map<RangerProjectileEntity, Boolean> FLYING = new WeakHashMap<>();
    /**
     * Entities that came in and wait for their tracked data (it arrives just after the spawn) before their effects
     * start, at the end of the tick.
     */
    private static final Map<Entity, Boolean> ARRIVED = new WeakHashMap<>();
    /** Client ticks counted for the gate shots' flyby gap. */
    private static long ticks;
    private static long lastGateFlyby = Long.MIN_VALUE / 2;

    private RangerEntityFx() {
    }

    /** An entity came into the client's world: its effects start at the end of the tick. */
    public static void onLoad(Entity entity) {
        if (entity instanceof RangerProjectileEntity || entity instanceof RangerFieldEntity
                || entity instanceof RangerCritterEntity) {
            ARRIVED.put(entity, Boolean.TRUE);
        }
    }

    /** Starts the effects of an entity that came in, now that its tracked data is there. */
    private static void start(Entity entity) {
        if (entity instanceof RangerProjectileEntity projectile) {
            if (!RangerProjectileVfx.start(projectile, drawnScale(projectile))) {
                trail(projectile);
            }
            AmmoKind ammo = AmmoKind.byId(projectile.ammoId()).orElse(null);
            if (ammo != null && ammo.isSpecial()) {
                RangerAudio.at(projectile, Identifier.of(BubbleGunMod.MOD_ID, "ranger.ammo." + ammo.id() + ".fly"),
                        FLIGHT_VOLUME, 1.0f);
            }
            boolean whistles = category(projectile.weaponId()) == WeaponCategory.SNIPER
                    || GATE_WEAPON.equals(projectile.weaponId());
            if (whistles && projectile.getOwner() != MinecraftClient.getInstance().player) {
                FLYING.put(projectile, Boolean.TRUE);
            }
        } else if (entity instanceof RangerFieldEntity field) {
            FieldKind kind = field.kind();
            float scale = Math.max(0.2f, field.radius() / Math.max(0.1f, kind.radius()));
            BubbleFX.attachAura(field, RangerFx.id(RangerStyles.fieldEffect(kind)), FxParams.DEFAULT
                    .withTint(tint(field.element(), field.weaponId())).withScale(scale));
        } else if (entity instanceof RangerCritterEntity critter) {
            BubbleFX.attachAura(critter, RangerFx.id("critter_trail"), FxParams.DEFAULT
                    .withTint(tint(critter.element(), critter.weaponId())));
        }
    }

    /** An entity left the client's world: destroyed ones burst. */
    public static void onUnload(Entity entity, ClientWorld world) {
        Entity.RemovalReason reason = entity.getRemovalReason();
        MinecraftClient client = MinecraftClient.getInstance();
        if (reason == null || !reason.shouldDestroy() || world != client.world
                || entity.squaredDistanceTo(client.gameRenderer.getCamera().getPos()) > BURST_RANGE * BURST_RANGE) {
            return;
        }
        Vec3d at = entity.getPos().add(0.0, entity.getHeight() * 0.5, 0.0);
        if (entity instanceof RangerProjectileEntity projectile) {
            if (!RangerProjectileVfx.dressed(projectile)) {
                burst(projectile, at);
            }
        } else if (entity instanceof RangerCritterEntity critter) {
            BubbleFX.spawn(RangerFx.id("critter_pop"), at, FxParams.DEFAULT
                    .withTint(tint(critter.element(), critter.weaponId())));
        }
    }

    /** Starts the effects of entities that came in, and whistles sniper rounds past; called every client tick. */
    public static void tick(MinecraftClient client) {
        ticks++;
        if (client.world == null) {
            FLYING.clear();
            ARRIVED.clear();
            return;
        }
        for (Entity entity : ARRIVED.keySet()) {
            if (!entity.isRemoved()) {
                start(entity);
            }
        }
        ARRIVED.clear();
        Vec3d camera = client.gameRenderer.getCamera().getPos();
        Iterator<RangerProjectileEntity> rounds = FLYING.keySet().iterator();
        while (rounds.hasNext()) {
            RangerProjectileEntity round = rounds.next();
            if (round.isRemoved()) {
                rounds.remove();
            } else if (round.squaredDistanceTo(camera) <= FLYBY_RANGE * FLYBY_RANGE) {
                rounds.remove();
                if (!GATE_WEAPON.equals(round.weaponId())) {
                    RangerAudio.at(round, Identifier.of(BubbleGunMod.MOD_ID, "ranger." + round.weaponId()
                            + ".flyby"), FLYBY_VOLUME, 1.0f);
                } else if (ticks - lastGateFlyby >= GATE_FLYBY_GAP) {
                    lastGateFlyby = ticks;
                    RangerAudio.at(round, GATE_FLYBY, GATE_FLYBY_VOLUME * UltimateClientConfig.get().loudness(),
                            1.0f);
                }
            }
        }
    }

    /** Forgets everything (joining a world). */
    public static void clear() {
        FLYING.clear();
        ARRIVED.clear();
        RangerProjectileVfx.clear();
    }

    /** A projectile's drawn size: its weapon's look and charge on top of its own scale. */
    private static float drawnScale(RangerProjectileEntity projectile) {
        RangerRoster.Entry weapon = RangerShotLooks.weapon(projectile.weaponId());
        if (weapon == null) {
            return Math.max(MIN_TRAIL_SCALE, projectile.scale());
        }
        return size(projectile, weapon, RangerShotLooks.settleCharge(projectile), MIN_TRAIL_SCALE);
    }

    /**
     * Hangs a projectile's trail on it: its weapon's own (from the tail of the weapon's shot model) with its
     * element or ammunition on top and, for an emphasised full charge, the charged streak; a projectile of no known
     * weapon trails in its style. Low effect quality leaves the extra layers out.
     */
    private static void trail(RangerProjectileEntity projectile) {
        boolean full = RangerShotLooks.settleCharge(projectile);
        RangerRoster.Entry weapon = RangerShotLooks.weapon(projectile.weaponId());
        int tint = tint(projectile.element(), projectile.weaponId());
        if (weapon == null) {
            BubbleFX.attachAura(projectile, RangerFx.id("trail_" + style(projectile)), FxParams.DEFAULT.withTint(tint)
                    .withScale(Math.max(MIN_TRAIL_SCALE, projectile.scale())));
            return;
        }
        float scale = size(projectile, weapon, full, MIN_TRAIL_SCALE);
        BubbleFX.attachAura(projectile, RangerFx.id(ShotLooks.trail(weapon.id())), FxParams.DEFAULT.withScale(scale),
                RangerProjectileRenderer.TAIL);
        if (!fullLayers()) {
            return;
        }
        String layer = layer(projectile);
        if (layer != null) {
            BubbleFX.attachAura(projectile, RangerFx.id("trail_" + layer), FxParams.DEFAULT.withTint(tint)
                    .withScale(scale), RangerProjectileRenderer.TAIL);
        }
        if (emphasised(weapon, full)) {
            BubbleFX.attachAura(projectile, RangerFx.id(ShotLooks.CHARGED_TRAIL), FxParams.DEFAULT
                    .withTint(accent(weapon)).withScale(scale), RangerProjectileRenderer.TAIL);
        }
    }

    /**
     * A destroyed projectile's burst: its weapon's own hit (its screen effects full only for a full charge) with its
     * element or ammunition on top, splitting bubbles for splitting ammunition, and the weapon's critical accent if
     * the hit was critical; a projectile of no known weapon bursts in its style.
     */
    private static void burst(RangerProjectileEntity projectile, Vec3d at) {
        Vec3d back = projectile.getVelocity().multiply(-1.0);
        int tint = tint(projectile.element(), projectile.weaponId());
        RangerRoster.Entry weapon = RangerShotLooks.weapon(projectile.weaponId());
        if (weapon == null) {
            BubbleFX.spawn(RangerFx.id("hit_" + style(projectile)), at, FxParams.DEFAULT.withTint(tint)
                    .withScale(Math.max(MIN_HIT_SCALE, projectile.scale()))
                    .withDirection((float) back.x, (float) back.y, (float) back.z));
        } else {
            boolean full = RangerShotLooks.fullCharge(projectile);
            float scale = size(projectile, weapon, full, MIN_HIT_SCALE);
            BubbleFX.spawn(RangerFx.id(ShotLooks.hit(weapon.id())), at, FxParams.DEFAULT.withScale(scale)
                    .withStrength(ShotLooks.screenStrength(full))
                    .withDirection((float) back.x, (float) back.y, (float) back.z));
            String layer = layer(projectile);
            if (layer != null && fullLayers()) {
                BubbleFX.spawn(RangerFx.id("hit_" + layer), at, FxParams.DEFAULT.withTint(tint).withScale(scale)
                        .withStrength(ShotLooks.screenStrength(full))
                        .withDirection((float) back.x, (float) back.y, (float) back.z));
            }
            if (RangerShotLooks.recordImpact(projectile.getOwner(), at)) {
                critAccent(weapon, at);
            }
        }
        if (SPLITTING.contains(projectile.ammoId())) {
            BubbleFX.spawn(RangerFx.id("split"), at, FxParams.DEFAULT.withTint(tint));
        }
    }

    /** The critical accent of a weapon's rarity where its projectile landed, in the weapon's colour. */
    public static void critAccent(RangerRoster.Entry weapon, Vec3d at) {
        int rank = ShotLooks.rank(weapon.rarity());
        BubbleFX.spawn(RangerFx.id(ShotLooks.crit(weapon.rarity())), at, FxParams.DEFAULT
                .withTint(accent(weapon)).withScale(ShotLooks.critScale(rank)));
    }

    /** A projectile's effect size: its own scale, larger for an emphasised full charge. */
    private static float size(RangerProjectileEntity projectile, RangerRoster.Entry weapon, boolean full,
                              float smallest) {
        float scale = Math.max(smallest, projectile.scale());
        return emphasised(weapon, full) ? scale * ShotLooks.CHARGED_SCALE : scale;
    }

    private static boolean emphasised(RangerRoster.Entry weapon, boolean full) {
        return full && ShotLooks.emphasisesCharge(weapon.category(), ShotLooks.rank(weapon.rarity()));
    }

    /** Whether the effect quality has room for the layers over a weapon's own trail and hit. */
    private static boolean fullLayers() {
        return FxEngine.get().settings().quality() != FxQuality.LOW;
    }

    @Nullable
    private static String layer(RangerProjectileEntity projectile) {
        String ammo = projectile.ammoId();
        return RangerStyles.layer(projectile.element(), ammo.isEmpty() ? null : ammo);
    }

    private static int accent(RangerRoster.Entry weapon) {
        WeaponVisuals.Look look = RangerLooks.of(weapon.id());
        return RangerStyles.opaque(look == null ? Element.NONE.color() : look.accent());
    }

    private static String style(RangerProjectileEntity projectile) {
        String ammo = projectile.ammoId();
        return RangerStyles.style(projectile.visual(), projectile.element(), ammo.isEmpty() ? null : ammo);
    }

    /** The element's colour, or the firing weapon's glow for plain soap. */
    private static int tint(Element element, String weaponId) {
        return RangerStyles.opaque(RangerShotLooks.colour(element, weaponId));
    }

    @Nullable
    private static WeaponCategory category(String weaponId) {
        return RangerRoster.find(weaponId).map(RangerRoster.Entry::category).orElse(null);
    }
}
