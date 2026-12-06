package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WeaponBehavior;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What a whip's moves do, shared by every whip: the lash cracks along a narrow line ahead (it reaches as far as
 * the whip is long), the double attack cracks twice, the spin sweeps the lash all round, a charged crack reaches
 * further and harder with the charge, and a crack from the air lashes down ahead. Every creature a crack hits is
 * struck with summon damage and, by default, marked for the player's minions ({@link #onLash}); the whip's
 * ability is its own ({@link #special}).
 *
 * <p>Whips are about the minions: a whip's own blows are modest, the marks and orders it gives make the minions
 * strong.
 */
public abstract class WhipBehavior implements WeaponBehavior {

    /** Half the angle of a crack's line, degrees: a whip hits along a narrow cone. */
    private static final double CRACK_HALF_ANGLE = 22.0;
    private static final double SPIN_SHARE = 0.75;
    private static final float SPIN_DAMAGE = 0.7f;
    private static final double CHARGED_EXTRA_REACH = 2.0;
    private static final int GROUND_SEARCH_UP = 2;
    private static final int GROUND_SEARCH_DOWN = 6;

    private final double length;
    private final MarkType mark;
    private final int color;
    private final int secondary;

    /**
     * @param length    how far the lash reaches from the player, blocks
     * @param mark      the mark its cracks leave
     * @param color     its main colour (0xRRGGBB), for its waves
     * @param secondary its second colour
     */
    protected WhipBehavior(double length, MarkType mark, int color, int secondary) {
        this.length = length;
        this.mark = mark;
        this.color = color;
        this.secondary = secondary;
    }

    @Override
    public void impact(WarriorCombat.Context hit, WarriorMove move, float power) {
        switch (move) {
            case EQUIP -> WarriorFx.burst(hit.world(), WarriorFx.chest(hit.player()), WarriorFx.dust(color, 1.0f), 10,
                    0.6, 0.02);
            case COMBO_1 -> crack(hit, move, 1.0f, 0.3, length);
            case COMBO_2 -> crack(hit, move, hit.strike() == 0 ? 0.85f : 1.0f, 0.3, length);
            case COMBO_3 -> {
                if (hit.strike() == 0 || hit.lastStrike()) {
                    CombatWaves.sweep(hit.world(), WarriorFx.chest(hit.player()), length * SPIN_SHARE, color,
                            secondary, 0.6f);
                }
                lash(hit, move, hit.around(hit.player().getPos(), length * SPIN_SHARE), SPIN_DAMAGE, 0.3);
            }
            case AIR -> crack(hit, move, 1.1f, 0.2, length);
            case CHARGED -> crack(hit, move, 1.0f + power, 0.4 + 0.4 * power, length + CHARGED_EXTRA_REACH * power);
            case SPECIAL -> special(hit, hit.strike(), hit.lastStrike());
            default -> {
                // Charging, flashes and the rest have no impact of their own.
            }
        }
    }

    /**
     * A crack along the whip's line: strikes everything on it for {@code multiplier}, with a crack of light at the
     * tip.
     *
     * @return the creatures it struck
     */
    protected List<LivingEntity> crack(WarriorCombat.Context hit, WarriorMove move, float multiplier,
                                       double knockback, double reach) {
        List<LivingEntity> targets = hit.sweep(reach, CRACK_HALF_ANGLE);
        Vec3d tip = hit.player().getEyePos().add(hit.facing().multiply(reach * 0.9)).add(0.0, -0.3, 0.0);
        CombatWaves.burst(hit.world(), tip, 0.6 + 0.2 * multiplier, color, secondary, 0.35f + 0.15f * multiplier);
        lash(hit, move, targets, multiplier, knockback);
        return targets;
    }

    /** Strikes creatures with the lash and lets the whip have its way with each one it hurt ({@link #onLash}). */
    protected void lash(WarriorCombat.Context hit, WarriorMove move, List<LivingEntity> targets, float multiplier,
                        double knockback) {
        for (LivingEntity target : targets) {
            if (hit.hit(target, multiplier, knockback)) {
                onLash(hit, move, target);
            }
        }
    }

    /**
     * A crack of this whip hurt {@code target}: by default it is marked for the player's minions (one stack) and
     * the minions turn on it.
     */
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        MinionMarks.apply(hit.world(), hit.player(), target, mark, 1);
    }

    /**
     * The whip's ability lands (its first blow with {@code strike} 0, then its follow-ups).
     *
     * @param last whether this is its last blow
     */
    protected abstract void special(WarriorCombat.Context hit, int strike, boolean last);

    /** The creature the player aims the whip at: the nearest one along its line within {@code reach}, if any. */
    @Nullable
    protected LivingEntity aimed(WarriorCombat.Context hit, double reach) {
        List<LivingEntity> ahead = hit.sweep(reach, CRACK_HALF_ANGLE * 1.5);
        return ahead.isEmpty() ? null : ahead.get(0);
    }

    /**
     * Where an ability lands: the creature the player aims at within {@code reach} (at its feet), else the ground
     * {@code ahead} blocks ahead of the player.
     */
    protected static Vec3d landing(WarriorCombat.Context hit, @Nullable LivingEntity aimed, double ahead) {
        if (aimed != null) {
            return aimed.getPos();
        }
        Vec3d point = hit.player().getPos().add(hit.facing().multiply(ahead));
        return ground(hit.world(), point);
    }

    /**
     * The ground under (or just over) a point: the top of the first solid block found from a little above it down
     * to a few blocks below, or the point itself if there is none.
     */
    protected static Vec3d ground(ServerWorld world, Vec3d point) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int top = MathHelper.floor(point.y) + GROUND_SEARCH_UP;
        for (int y = top; y >= top - GROUND_SEARCH_UP - GROUND_SEARCH_DOWN; y--) {
            pos.set(MathHelper.floor(point.x), y, MathHelper.floor(point.z));
            BlockState state = world.getBlockState(pos);
            if (!state.getCollisionShape(world, pos).isEmpty() && world.getBlockState(pos.up())
                    .getCollisionShape(world, pos.up()).isEmpty()) {
                return new Vec3d(point.x, y + 1.0, point.z);
            }
        }
        return point;
    }

    /** The middle of a creature, for effects on it. */
    protected static Vec3d middle(LivingEntity target) {
        return target.getPos().add(0.0, target.getHeight() * 0.55, 0.0);
    }

    /** How far the lash reaches, blocks. */
    protected double length() {
        return length;
    }

    /** The whip's mark. */
    protected MarkType mark() {
        return mark;
    }

    /** The whip's main colour. */
    protected int color() {
        return color;
    }

    /** The whip's second colour. */
    protected int secondary() {
        return secondary;
    }
}
