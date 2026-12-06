package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.visual.VisualPalette;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Bubble Sovereign: the summoner's last whip, a royal handle in gold and deep blue, bubble crystals floating round
 * it, a crown of light at the lash's tip. Every crack that lands crowns its creature with the Sovereign Mark, sets
 * every minion on it, strengthens them all and builds the player's Sovereign Charge (up to {@value #MAX_CHARGE},
 * shown over the hotbar); the charge makes the ability stronger and is spent by it.
 *
 * <p><b>SOVEREIGN DOMINION</b> (ability), one beat after another:
 * <ol>
 *   <li>the player raises the whip and a great seal opens round them;</li>
 *   <li>rings of summoning open in the air;</li>
 *   <li>chains of light shoot from the rings into every crowned enemy and hold them;</li>
 *   <li>every minion is strengthened to the full;</li>
 *   <li>every minion strikes the crowned enemies at once, with the player;</li>
 *   <li>a giant crown of bubbles comes down over the chief enemy;</li>
 *   <li>and the crown bursts in a blast of rainbow light.</li>
 * </ol>
 */
public final class BubbleSovereign extends WhipBehavior {

    public static final double LENGTH = 6.5;
    private static final int GOLD = 0xFFD45A;
    private static final int NAVY = 0x22307A;
    public static final int MAX_CHARGE = 10;
    private static final float DAMAGE_BLESSING = 0.1f;
    private static final float DAMAGE_PER_CHARGE = 0.02f;
    private static final int BLESSING_TICKS = 100;
    private static final int FOCUS_TICKS = 100;
    private static final double DOMINION_RANGE = 24.0;
    private static final double HOSTILE_RANGE = 16.0;
    private static final int MAX_SUBJECTS = 8;
    private static final double SEAL_RADIUS = 7.0;
    private static final int RINGS = 6;
    private static final double RING_DISTANCE = 4.0;
    private static final double RING_HEIGHT = 4.0;
    private static final double RING_RADIUS = 1.6;
    private static final int HOLD_TICKS = 40;
    private static final int DOMINION_TICKS = 200;
    private static final double BLAST_RADIUS = 6.0;
    private static final float BLAST = 3.0f;
    /** How much more the blast strikes per point of charge spent. */
    private static final float BLAST_PER_CHARGE = 0.05f;

    /** Each player's Sovereign Charge (forgotten with the player). */
    private final Map<PlayerEntity, Integer> charge = new WeakHashMap<>();

    public BubbleSovereign() {
        super(LENGTH, MarkType.SOVEREIGN, GOLD, NAVY);
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        super.onLash(hit, move, target);
        PlayerEntity player = hit.player();
        int charged = Math.min(MAX_CHARGE, charge.getOrDefault(player, 0) + 1);
        charge.put(player, charged);
        MinionOrders.focus(player, target, FOCUS_TICKS);
        MinionOrders.buff(player, MinionOrders.Buff.DAMAGE, DAMAGE_BLESSING + DAMAGE_PER_CHARGE * charged,
                BLESSING_TICKS);
        showCharge(player, charged);
        Vec3d at = middle(target);
        WarriorFx.burst(hit.world(), at, WarriorFx.dust(GOLD, 0.9f), 6 + charged, 0.35, 0.05);
        if (charged == MAX_CHARGE) {
            CombatWaves.flash(hit.world(), at, 1.0, GOLD, 0xFFFFFF, 0.6f);
        }
    }

    /** Shows the charge over the hotbar: a bar of crowns. */
    private static void showCharge(PlayerEntity player, int charged) {
        StringBuilder bar = new StringBuilder();
        for (int index = 0; index < MAX_CHARGE; index++) {
            bar.append(index < charged ? '◆' : '◇');
        }
        player.sendMessage(Text.translatable("message.bubblegun.sovereign_charge", bar.toString())
                .formatted(charged == MAX_CHARGE ? Formatting.GOLD : Formatting.YELLOW), true);
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        PlayerEntity player = hit.player();
        if (strike == 0) {
            LivingEntity chief = chief(hit);
            if (chief != null) {
                hit.focus(chief);
            }
            CombatWaves.seal(hit.world(), player.getPos().add(0.0, 0.05, 0.0), new Vec3d(0.0, 1.0, 0.0), SEAL_RADIUS,
                    GOLD, NAVY, 1.2f);
            CombatWaves.flash(hit.world(), WarriorFx.chest(player).add(0.0, 1.2, 0.0), 1.6, GOLD, 0xFFFFFF, 1.0f);
            hit.world().spawnParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.3, player.getZ(),
                    hit.particles(40), SEAL_RADIUS * 0.4, 0.2, SEAL_RADIUS * 0.4, 0.05);
            return;
        }
        LivingEntity chief = hit.focus();
        Vec3d spot = chief != null ? chief.getPos() : landing(hit, null, 8.0);
        List<LivingEntity> subjects = subjects(hit, chief);
        switch (strike) {
            case 1 -> {
                for (int ring = 0; ring < RINGS; ring++) {
                    Vec3d at = ringPosition(player, ring);
                    Vec3d facing = player.getPos().add(0.0, RING_HEIGHT, 0.0).subtract(at).normalize();
                    CombatWaves.seal(hit.world(), at, facing, RING_RADIUS, VisualPalette.rainbow(ring / (float) RINGS),
                            GOLD, 0.9f);
                }
            }
            case 2 -> {
                for (int index = 0; index < subjects.size(); index++) {
                    LivingEntity subject = subjects.get(index);
                    CombatWaves.chain(hit.world(), ringPosition(player, index % RINGS), middle(subject), 0.45, GOLD,
                            NAVY, 1.0f);
                    subject.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, HOLD_TICKS, 4), player);
                }
            }
            case 3 -> {
                MinionOrders.buff(player, MinionOrders.Buff.DAMAGE, MinionOrders.MAX_DAMAGE, DOMINION_TICKS);
                MinionOrders.buff(player, MinionOrders.Buff.ATTACK_SPEED, MinionOrders.MAX_ATTACK_SPEED,
                        DOMINION_TICKS);
                MinionOrders.buff(player, MinionOrders.Buff.SPEED, MinionOrders.MAX_SPEED, DOMINION_TICKS);
                MinionOrders.buff(player, MinionOrders.Buff.CRIT, MinionOrders.MAX_CRIT, DOMINION_TICKS);
                MinionOrders.mode(player, MinionOrders.Mode.FREE, 0);
                CombatWaves.burst(hit.world(), WarriorFx.chest(player), 2.5, GOLD, NAVY, 1.0f);
                CombatWaves.ground(hit.world(), player.getPos(), SEAL_RADIUS, GOLD, NAVY, 0.8f);
            }
            case 4 -> {
                if (chief != null) {
                    MinionOrders.focus(player, chief, DOMINION_TICKS);
                }
                MinionOrders.syncStrike(player);
                for (LivingEntity subject : subjects) {
                    CombatWaves.cut(hit.world(), WarriorFx.chest(player), middle(subject), GOLD, NAVY, 0.9f);
                    if (hit.hit(subject, 0.6f, 0.2)) {
                        MinionMarks.apply(hit.world(), player, subject, MarkType.SOVEREIGN, 1);
                    }
                }
            }
            case 5 -> CombatWaves.crown(hit.world(), spot.add(0.0, chief != null ? chief.getHeight() : 1.0, 0.0),
                    chief != null ? Math.max(1.5, chief.getWidth() * 1.4) : 1.8, GOLD, NAVY, 1.2f);
            default -> {
                if (last) {
                    blast(hit, spot);
                }
            }
        }
    }

    /** The crown bursts: a blast of rainbow light round the chief enemy, stronger for the charge it spends. */
    private void blast(WarriorCombat.Context hit, Vec3d spot) {
        PlayerEntity player = hit.player();
        int spent = charge.getOrDefault(player, 0);
        charge.put(player, 0);
        showCharge(player, 0);
        Vec3d heart = spot.add(0.0, 1.2, 0.0);
        CombatWaves.burst(hit.world(), heart, BLAST_RADIUS, GOLD, 0xFF7AD9, 1.4f);
        CombatWaves.flash(hit.world(), heart, 3.0, 0xFFFFFF, GOLD, 1.2f);
        for (int band = 0; band < 3; band++) {
            CombatWaves.ground(hit.world(), spot, BLAST_RADIUS * (0.6 + 0.3 * band), VisualPalette.rainbow(band / 3f),
                    GOLD, 1.1f - 0.2f * band);
            double angle = band * Math.PI / 3.0;
            CombatWaves.arc(hit.world(), spot, new Vec3d(Math.cos(angle), 0.0, Math.sin(angle)), BLAST_RADIUS * 0.8,
                    VisualPalette.rainbow(band / 3f + 0.1f), 1.0f);
        }
        hit.world().spawnParticles(ParticleTypes.END_ROD, heart.x, heart.y, heart.z, hit.particles(60),
                BLAST_RADIUS * 0.4, 1.0, BLAST_RADIUS * 0.4, 0.3);
        float power = BLAST * (1.0f + BLAST_PER_CHARGE * spent);
        for (LivingEntity target : hit.around(heart, BLAST_RADIUS)) {
            if (hit.hit(target, power, 1.0, heart)) {
                MinionMarks.apply(hit.world(), player, target, MarkType.SOVEREIGN, 1);
            }
        }
        hit.shake(1.0f);
    }

    /** Where the {@code ring}th summoning ring opens: in a circle over the player's head. */
    private static Vec3d ringPosition(PlayerEntity player, int ring) {
        double angle = ring * Math.PI * 2.0 / RINGS;
        return player.getPos().add(Math.cos(angle) * RING_DISTANCE, RING_HEIGHT, Math.sin(angle) * RING_DISTANCE);
    }

    /**
     * The chief enemy: the creature aimed at, else the nearest one wearing the player's Sovereign Mark, else the
     * nearest monster.
     */
    @Nullable
    private LivingEntity chief(WarriorCombat.Context hit) {
        LivingEntity aimed = aimed(hit, DOMINION_RANGE);
        if (aimed != null) {
            return aimed;
        }
        for (LivingEntity near : hit.around(hit.player().getPos(), DOMINION_RANGE)) {
            if (MinionMarks.get(near, MarkType.SOVEREIGN, hit.player()) != null) {
                return near;
            }
        }
        for (LivingEntity near : hit.around(hit.player().getPos(), HOSTILE_RANGE)) {
            if (near instanceof Monster) {
                return near;
            }
        }
        return null;
    }

    /** The enemies under the dominion: the chief and those wearing the player's Sovereign Mark, nearest first. */
    private List<LivingEntity> subjects(WarriorCombat.Context hit, @Nullable LivingEntity chief) {
        List<LivingEntity> subjects = new ArrayList<>();
        if (chief != null) {
            subjects.add(chief);
        }
        for (LivingEntity near : hit.around(hit.player().getPos(), DOMINION_RANGE)) {
            if (subjects.size() == MAX_SUBJECTS) {
                break;
            }
            if (near != chief && MinionMarks.get(near, MarkType.SOVEREIGN, hit.player()) != null) {
                subjects.add(near);
            }
        }
        return subjects;
    }
}
