package com.example.bubblegun.ranger.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

/** The Divine Tidebreaker's draw: stage reports, the spill, the arrows by draw and the full-draw special. */
class TidebreakerDrawTest {

    private static final RandomGenerator NEVER = () -> -1L;
    private static final int PLENTY = 1000;
    private static final RangerWeaponSpec SPEC = RangerSpecs.get("divine_tidebreaker");

    private final List<FireController.Output> out = new ArrayList<>();

    private FireController drawn(int ticks) {
        FireController controller = new FireController(SPEC, 0, 0);
        List<FireController.Output> ignored = new ArrayList<>();
        for (int i = 0; i < SPEC.equipTicks(); i++) {
            controller.tick(PLENTY, RangerStats.DEFAULT, NEVER, ignored);
        }
        controller.press(NEVER, out);
        for (int i = 0; i < ticks; i++) {
            controller.tick(PLENTY, RangerStats.DEFAULT, NEVER, out);
        }
        return controller;
    }

    private List<Integer> stagesReported() {
        List<Integer> stages = new ArrayList<>();
        for (FireController.Output output : out) {
            if (output.event() == RangerEvent.CHARGE_STAGE) {
                stages.add(output.variant());
            }
        }
        return stages;
    }

    @Test
    void everyStageIsReportedOnceOnTheWayUp() {
        FireController controller = drawn(SPEC.chargeTicks());
        assertEquals(List.of(1, 2, 3, 4), stagesReported());
        assertTrue(controller.fullyCharged());
        assertTrue(out.stream().anyMatch(output -> output.event() == RangerEvent.CHARGE_FULL));
    }

    @Test
    void aFullDrawHeldTooLongSpillsAndStaysBack() {
        // Full from the last tick of the draw on: that tick and the next OVERHOLD_TICKS - 1 are the allowed hold.
        FireController controller = drawn(SPEC.chargeTicks() + TideChargeStages.OVERHOLD_TICKS - 1);
        assertTrue(controller.fullyCharged(), "held exactly the allowed time: still full");
        assertFalse(controller.spilled());
        out.clear();
        controller.tick(PLENTY, RangerStats.DEFAULT, NEVER, out);
        assertTrue(controller.spilled());
        assertEquals(TideChargeStages.SPILL_POWER, controller.charge(), 1.0e-5f);
        assertEquals(List.of(TideChargeStages.stageIndex(TideChargeStages.SPILL_POWER, TideChargeStages.STAGES)),
                stagesReported(), "the spill is a step down");
        for (int i = 0; i < 200; i++) {
            controller.tick(PLENTY, RangerStats.DEFAULT, NEVER, out);
        }
        assertEquals(TideChargeStages.SPILL_POWER, controller.charge(), 1.0e-5f, "it never grows back");
        out.clear();
        controller.release(0, NEVER, out);
        FireController.Output shot = out.stream().filter(FireController.Output::isShot).findFirst().orElseThrow();
        assertEquals(TideChargeStages.SPILL_POWER, shot.power(), 1.0e-5f);
        assertSame(TideChargeStages.Arrow.PRISMATIC_TIDE, TideChargeStages.arrowOf(shot.power()));
    }

    @Test
    void theSpecialWantsAFullDraw() {
        FireController half = drawn(SPEC.chargeTicks() / 2);
        assertFalse(half.trySpecial(1.0f, out));
        assertTrue(half.charging(), "a refused special leaves the draw alone");
        FireController full = drawn(SPEC.chargeTicks());
        assertTrue(full.trySpecial(1.0f, out));
        assertFalse(full.charging(), "the special spends the drawn arrow");
        FireController spilled = drawn(SPEC.chargeTicks() + TideChargeStages.OVERHOLD_TICKS + 1);
        assertFalse(spilled.trySpecial(1.0f, out));
    }

    private static ShotPlan plan(float power) {
        return ShotPlan.plan(new ShotPlan.Request(SPEC, RangerFireMode.CHARGED, AmmoKind.base(SPEC.category()), power,
                true, 1, 0, RangerStats.DEFAULT, true, false, false, 0.0f), new SplittableRandom(7L));
    }

    @Test
    void theDrawPicksTheArrow() {
        ShotPlan.Projectile tide = plan(0.3f).projectiles().get(0);
        ShotPlan.Projectile prism = plan(0.6f).projectiles().get(0);
        ShotPlan.Projectile abyss = plan(0.9f).projectiles().get(0);
        ShotPlan.Projectile spear = plan(1.0f).projectiles().get(0);
        assertSame(ProjectileVisual.TIDE_ARROW, tide.visual());
        assertSame(ProjectileVisual.PRISMATIC_TIDE, prism.visual());
        assertSame(ProjectileVisual.ABYSSAL_PIERCE, abyss.visual());
        assertSame(ProjectileVisual.TIDEBREAKER_SPEAR, spear.visual());
        assertSame(TideChargeStages.arrowOf(0.6f).visual(), prism.visual(), "the plan and the stages agree");
        assertEquals(0, tide.traits().pierce(), "the tide arrow pierces only with upgrades");
        assertEquals(0.0f, tide.traits().explosionRadius());
        assertTrue(prism.traits().explosionRadius() > 0.0f && prism.traits().hitSplit() != null);
        assertTrue(prism.traits().soak() > 0.0f, "a short foam film");
        assertEquals(3, abyss.traits().pierce());
        assertEquals(0.0f, abyss.gravity(), "it flies straight");
        assertTrue(abyss.speed() > plan(0.79f).projectiles().get(0).speed() * 1.2f, "faster");
        assertTrue(spear.traits().cataclysm());
        assertFalse(abyss.traits().cataclysm());
        assertFalse(spear.traits().forChildren().cataclysm(), "only the spear sets the cataclysm off");
        assertTrue(tide.damage() < prism.damage() && prism.damage() < abyss.damage(), "more draw, more damage");
        assertTrue(abyss.damage() < spear.damage());
        assertNull(SPEC.chargeTier(0.39f));
        assertEquals(TideChargeStages.ABYSSAL_FROM, SPEC.chargeTier(0.95f).from(), 1.0e-6f);
    }

    @Test
    void otherBowsAreUnchanged() {
        RangerWeaponSpec plain = RangerSpecs.get("bubblewood_bow");
        assertEquals(0, plain.chargeStages());
        assertEquals(0, plain.overholdTicks());
        assertTrue(plain.chargeTiers().isEmpty());
        assertFalse(plain.specialAtFullCharge());
    }
}
