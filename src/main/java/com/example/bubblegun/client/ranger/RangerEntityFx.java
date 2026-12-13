package com.example.bubblegun.client.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.fx.BubbleFX;
import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.ranger.logic.RangerStyles;
import com.example.bubblegun.ranger.RangerLooks;
import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.WeaponCategory;
import com.example.bubblegun.ranger.entity.RangerCritterEntity;
import com.example.bubblegun.ranger.entity.RangerFieldEntity;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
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
 * and go (no packets): a projectile's trail in its style ({@link RangerStyles#style}) and, for special ammunition,
 * its flight sound; its burst where it ends (plus bubbles splitting off for splitting ammunition); a field's looping
 * effect sized to its radius; a critter's wake and its foamy pop. Colours are the element's, or the firing
 * weapon's for plain shots. A sniper round passing close by whistles past the player.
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
    private static final float FLIGHT_VOLUME = 0.5f;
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
            String style = style(projectile);
            BubbleFX.attachAura(projectile, RangerFx.id("trail_" + style), FxParams.DEFAULT
                    .withTint(tint(projectile.element(), projectile.weaponId()))
                    .withScale(Math.max(0.2f, projectile.scale())));
            AmmoKind ammo = AmmoKind.byId(projectile.ammoId()).orElse(null);
            if (ammo != null && ammo.isSpecial()) {
                RangerAudio.at(projectile, Identifier.of(BubbleGunMod.MOD_ID, "ranger.ammo." + ammo.id() + ".fly"),
                        FLIGHT_VOLUME, 1.0f);
            }
            if (category(projectile.weaponId()) == WeaponCategory.SNIPER
                    && projectile.getOwner() != MinecraftClient.getInstance().player) {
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
            Vec3d back = projectile.getVelocity().multiply(-1.0);
            int tint = tint(projectile.element(), projectile.weaponId());
            BubbleFX.spawn(RangerFx.id("hit_" + style(projectile)), at, FxParams.DEFAULT.withTint(tint)
                    .withScale(Math.max(0.3f, projectile.scale()))
                    .withDirection((float) back.x, (float) back.y, (float) back.z));
            if (SPLITTING.contains(projectile.ammoId())) {
                BubbleFX.spawn(RangerFx.id("split"), at, FxParams.DEFAULT.withTint(tint));
            }
        } else if (entity instanceof RangerCritterEntity critter) {
            BubbleFX.spawn(RangerFx.id("critter_pop"), at, FxParams.DEFAULT
                    .withTint(tint(critter.element(), critter.weaponId())));
        }
    }

    /** Starts the effects of entities that came in, and whistles sniper rounds past; called every client tick. */
    public static void tick(MinecraftClient client) {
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
                RangerAudio.at(round, Identifier.of(BubbleGunMod.MOD_ID, "ranger." + round.weaponId() + ".flyby"),
                        FLYBY_VOLUME, 1.0f);
            }
        }
    }

    /** Forgets everything (joining a world). */
    public static void clear() {
        FLYING.clear();
        ARRIVED.clear();
    }

    private static String style(RangerProjectileEntity projectile) {
        String ammo = projectile.ammoId();
        return RangerStyles.style(projectile.visual(), projectile.element(), ammo.isEmpty() ? null : ammo);
    }

    /** The element's colour, or the firing weapon's glow for plain soap. */
    private static int tint(Element element, String weaponId) {
        if (element != Element.NONE) {
            return RangerStyles.opaque(element.color());
        }
        WeaponVisuals.Look look = RangerLooks.of(weaponId);
        return RangerStyles.opaque(look == null ? Element.NONE.color() : look.accent());
    }

    @Nullable
    private static WeaponCategory category(String weaponId) {
        return RangerRoster.find(weaponId).map(RangerRoster.Entry::category).orElse(null);
    }
}
