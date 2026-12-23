package com.example.bubblegun.ranger.core;

import com.example.bubblegun.ranger.core.ProjectileTraits.CritterSpawn;
import com.example.bubblegun.ranger.core.ProjectileTraits.FieldSpawn;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.bubblegun.ranger.core.RangerFireMode.AUTO;
import static com.example.bubblegun.ranger.core.RangerFireMode.BURST;
import static com.example.bubblegun.ranger.core.RangerFireMode.CHARGED;
import static com.example.bubblegun.ranger.core.RangerFireMode.EXPLOSIVE;
import static com.example.bubblegun.ranger.core.RangerFireMode.SINGLE;
import static com.example.bubblegun.ranger.core.RangerFireMode.SPREAD;

/**
 * The numbers of all fifty ranger weapons. Balanced on sustained damage per second in the default mode
 * ({@link DpsEstimator}): about 6 at stage 1, 8 at stage 2, 10 at stage 3, 12 at stage 4 and 14.5 at stage 5, every
 * weapon within {@link #DPS_TOLERANCE} of its stage. The categories reach it differently: bows through a strong
 * full draw, crossbows through heavy single bolts and long cocking, pistols through quick light shots and short
 * reloads, rifles through steady streams of small hits, sniper rifles through big hits that pierce, with long
 * pauses between them. Each weapon's own mechanic (marks, fields, splits, critters, chains) comes on top.
 */
public final class RangerSpecs {

    /** Target sustained damage per second of each stage, index 1..5 (index 0 unused). */
    private static final float[] STAGE_DPS = {0.0f, 6.0f, 8.0f, 10.0f, 12.0f, 14.5f};
    /** How far a weapon's sustained damage may be from its stage's target, as a share. */
    public static final float DPS_TOLERANCE = 0.08f;

    /** Every spec, in roster order. */
    public static final List<RangerWeaponSpec> ALL = List.of(
            // ------------------------------------------------------------------ Bows: the draw is the charge.
            RangerWeaponSpec.builder("bubblewood_bow").damage(7.35f).charge(20)
                    .traits(t().mark(0, 80).build()).build(),
            RangerWeaponSpec.builder("serpent_longbow").damage(8.55f).charge(24)
                    .fullCharge(t().homing(4.0f, 24.0f, 25.0f).build()).build(),
            RangerWeaponSpec.builder("rainbow_recurve").damage(9.8f).charge(20)
                    .fullCharge(t().element(Element.RAINBOW).flightSplit(5, 0.4f, 20.0f, 5).build()).build(),
            RangerWeaponSpec.builder("frostfoam_bow").damage(10.4f).charge(22)
                    .traits(t().element(Element.FROST)
                            .field(new FieldSpawn(FieldKind.FROST_ZONE, 3.0f, 80, 0.0f)).build()).build(),
            RangerWeaponSpec.builder("ember_bubble_bow").damage(12.25f).charge(20)
                    .traits(t().element(Element.EMBER)
                            .field(new FieldSpawn(FieldKind.EMBER_BURST, 2.0f, 10, 0.35f)).build()).build(),
            RangerWeaponSpec.builder("hydra_splitter").damage(4.75f).charge(24).projectiles(3)
                    .pattern(ShotPattern.CONVERGE, 9.0f).build(),
            RangerWeaponSpec.builder("abyssal_eclipse_bow").damage(14.7f).charge(20)
                    .traits(t().element(Element.ABYSSAL)
                            .field(new FieldSpawn(FieldKind.RIFT, 2.5f, 40, 0.07f)).build()).build(),
            RangerWeaponSpec.builder("celestial_starbow").damage(15.65f).charge(22)
                    .traits(t().element(Element.CELESTIAL).build())
                    .fullCharge(t().starfall(3, 0.35f).build()).fullChargeVisual(ProjectileVisual.STAR).build(),
            RangerWeaponSpec.builder("draconic_annihilator").damage(22.3f).charge(26).special(400).recoil(1.3f)
                    .fullCharge(t().element(Element.EMBER).pierce(4, 0.0f).explosion(3.0f, 0.8f).scale(1.5f)
                            .build())
                    .fullChargeVisual(ProjectileVisual.DRAGON_BOLT).build(),
            RangerWeaponSpec.builder("bubble_singularity_bow").damage(23.5f).charge(28).special(500).recoil(1.2f)
                    .fullCharge(t().field(new FieldSpawn(FieldKind.SINGULARITY, 6.0f, 40, 0.9f)).build())
                    .fullChargeVisual(ProjectileVisual.SINGULARITY_ORB).build(),
            // The Ocean's Wrath. The draw goes through five stages (TideChargeStages) and looses one of four arrows by
            // how far it went: a tide arrow, a prismatic tide that bursts in a few bubbles and leaves a short foam
            // film, a fast abyssal pierce, and at full draw the Tidebreaker Spear: it bursts like a bubble meteor,
            // throws a cascade of large bubbles (which burst again), floods the ground with soap, blows a small
            // crater with a pool of soap solution and sets off the Oceanic Cataclysm. Held full too long, the charge
            // spills back. Its special, the Leviathan Tide, spends a full draw.
            RangerWeaponSpec.builder("divine_tidebreaker").damage(27.0f).charge(32).recoil(1.4f).special(600)
                    .specialAtFullCharge().visual(ProjectileVisual.TIDE_ARROW, 1.0f)
                    .chargeStages(TideChargeStages.STAGES)
                    .overhold(TideChargeStages.OVERHOLD_TICKS, TideChargeStages.SPILL_POWER)
                    .chargeTier(TideChargeStages.PRISMATIC_FROM, ProjectileVisual.PRISMATIC_TIDE,
                            t().explosion(2.0f, 0.5f).hitSplit(3, 0.2f, 1).soak(1.0f).build(), 1.0f)
                    .chargeTier(TideChargeStages.ABYSSAL_FROM, ProjectileVisual.ABYSSAL_PIERCE,
                            t().pierce(3, 0.1f).knockback(0.5f).gravityScale(0.0f).build(), 1.3f)
                    .fullCharge(t().scale(2.0f).explosion(5.5f, 1.0f).hitSplit(6, 0.3f, 2).soak(5.0f).crater(3.0f)
                            .cataclysm().build())
                    .fullChargeVisual(ProjectileVisual.TIDEBREAKER_SPEAR).build(),

            // ------------------------------------------------- Crossbows: cock, load, fire, the mechanism returns.
            RangerWeaponSpec.builder("foam_repeater").damage(3.45f).magazine(6, 40).fireInterval(5).modes(SINGLE, BURST)
                    .burst(3, 2).visual(ProjectileVisual.FOAM_BOLT, 0.8f).recoil(0.6f).jam(0.01f)
                    .modeTraits(BURST, t().damage(0.8f).build()).build(),
            RangerWeaponSpec.builder("twinshot_crossbow").damage(6.2f).magazine(2, 30).fireInterval(6)
                    .modes(SINGLE, BURST).burst(2, 0).pattern(ShotPattern.TWIN, 2.0f).build(),
            RangerWeaponSpec.builder("hydra_crossbow").damage(12.0f).magazine(1, 26).modes(SINGLE, SPREAD)
                    .fan(3, 16.0f).build(),
            RangerWeaponSpec.builder("bubble_harpoon").damage(14.1f).magazine(1, 32).ammo(AmmoPolicy.INNATE)
                    .ballistics(2.6f, 0.04f).range(40.0f).visual(ProjectileVisual.HARPOON, 1.0f).knockback(0.2f)
                    .traits(t().harpoon().build()).build(),
            RangerWeaponSpec.builder("frostbite_launcher").damage(16.7f).magazine(1, 30)
                    .traits(t().element(Element.FROST, 1).explosion(3.0f, 0.5f).build()).build(),
            RangerWeaponSpec.builder("explosive_foam_crossbow").damage(20.0f).magazine(1, 36).modes(SINGLE, EXPLOSIVE)
                    .ballistics(2.4f, 0.05f).visual(ProjectileVisual.FOAM_GLOB, 1.2f).recoil(1.2f)
                    .modeTraits(SINGLE, t().sticky(30).explosion(3.0f, 1.0f).build())
                    .modeTraits(EXPLOSIVE, t().damage(0.8f).explosion(2.5f, 0.8f).build()).build(),
            RangerWeaponSpec.builder("chain_reaper").damage(18.95f).magazine(1, 28)
                    .traits(t().element(Element.ELECTRIC).chain(3, 6.0f, 0.5f).build()).build(),
            RangerWeaponSpec.builder("phantom_bolt").damage(20f).magazine(1, 30).ballistics(3.6f, 0.0f)
                    .traits(t().pierce(5, 0.1f).build()).build(),
            RangerWeaponSpec.builder("bubble_beast_launcher").damage(31.1f).magazine(1, 40).ammo(AmmoPolicy.INNATE)
                    .ballistics(1.4f, 0.05f).range(30.0f).visual(ProjectileVisual.GIANT_BUBBLE, 0.8f)
                    .traits(t().critter(new CritterSpawn(CritterKind.BUBBLE_BEAST, 1, 1)).build()).build(),
            RangerWeaponSpec.builder("draconic_cataclysm").damage(34.8f).magazine(1, 44).modes(SINGLE, CHARGED)
                    .special(500).recoil(1.4f).visual(ProjectileVisual.DRAGON_BOLT, 1.6f)
                    .traits(t().element(Element.EMBER).hitSplit(8, 0.35f, 1).build())
                    .modeTraits(CHARGED, t().damage(1.4f).build()).build(),

            // ---------------------------------------------------------------- Pistols: quick, light, short reloads.
            RangerWeaponSpec.builder("soapshot").damage(2.1f).magazine(12, 24).visual(ProjectileVisual.BUBBLE, 0.8f)
                    .build(),
            RangerWeaponSpec.builder("bubble_revolver").damage(3.85f).magazine(6, 36).fireInterval(7).recoil(1.2f)
                    .build(),
            RangerWeaponSpec.builder("double_trouble").damage(6.65f).magazine(2, 26).fireInterval(4)
                    .pattern(ShotPattern.TWIN, 1.5f).recoil(1.4f).build(),
            RangerWeaponSpec.builder("foamstorm").damage(2.0f).magazine(24, 34).fireInterval(8).autoInterval(3)
                    .modes(BURST, AUTO)
                    .burst(4, 2).jam(0.006f).recoil(0.7f).modeTraits(AUTO, t().damage(0.85f).build()).build(),
            RangerWeaponSpec.builder("venom_popper").damage(4.3f).magazine(10, 28).fireInterval(6)
                    .traits(t().element(Element.VENOM)
                            .field(new FieldSpawn(FieldKind.VENOM_CLOUD, 1.5f, 60, 0.0f)).build()).build(),
            RangerWeaponSpec.builder("magma_pop").damage(4.8f).magazine(8, 30).fireInterval(6)
                    .traits(t().element(Element.EMBER)
                            .field(new FieldSpawn(FieldKind.EMBER_BURST, 1.5f, 10, 0.3f)).build()).build(),
            RangerWeaponSpec.builder("portal_pistol").damage(6.45f).magazine(8, 30).fireInterval(7)
                    .recoil(RecoilProfile.PISTOL.withEnergyPulse(0.6f))
                    .traits(t().element(Element.ABYSSAL)
                            .field(new FieldSpawn(FieldKind.PORTAL, 0.8f, 20, 0.7f)).build()).build(),
            RangerWeaponSpec.builder("jellyfish_blaster").damage(3.55f).magazine(16, 32).fireInterval(4)
                    .modes(SINGLE, AUTO).recoil(RecoilProfile.PISTOL.scaled(0.8f).withEnergyPulse(0.5f))
                    .traits(t().element(Element.ELECTRIC).chain(2, 5.0f, 0.4f).build()).build(),
            RangerWeaponSpec.builder("mimic_maw").damage(5.05f).magazine(15, 30).build(),
            RangerWeaponSpec.builder("sovereign_handcannon").damage(9.15f).magazine(7, 34).fireInterval(8)
                    .modes(SINGLE, CHARGED).charge(30).special(400)
                    .recoil(RecoilProfile.PISTOL.scaled(1.5f).withEnergyPulse(0.8f))
                    .modeTraits(CHARGED, t().damage(2.5f).build())
                    .fullCharge(t().scale(2.5f).field(new FieldSpawn(FieldKind.PULSE_BUBBLE, 4.0f, 50, 0.35f))
                            .build())
                    .fullChargeVisual(ProjectileVisual.GIANT_BUBBLE).build(),

            // --------------------------------------------------- Rifles: steady streams, magazines, fire modes.
            RangerWeaponSpec.builder("bubble_carbine").damage(1.6f).modes(AUTO, SINGLE).build(),
            RangerWeaponSpec.builder("foamstorm_ar").damage(1.45f).magazine(30, 44).fireInterval(6).autoInterval(3)
                    .modes(BURST, AUTO)
                    .burst(3, 2).spread(1.3f, 0.5f).jam(0.004f).modeTraits(AUTO, t().damage(0.9f).build()).build(),
            RangerWeaponSpec.builder("serpent_assault_rifle").damage(2.1f).modes(SINGLE, BURST, AUTO)
                    .modeTraits(BURST, t().damage(0.75f).build())
                    .traits(t().element(Element.VENOM).build()).build(),
            RangerWeaponSpec.builder("frostline").damage(2.1f).magazine(36, 44)
                    .traits(t().element(Element.FROST).build()).build(),
            RangerWeaponSpec.builder("emberstorm").damage(2.4f).magazine(30, 44).fireInterval(6).autoInterval(4)
                    .modes(BURST, AUTO)
                    .burst(3, 2).jam(0.004f).modeTraits(AUTO, t().damage(1.2f).build())
                    .traits(t().element(Element.EMBER).build()).build(),
            RangerWeaponSpec.builder("tri_bubble_rifle").damage(5.55f).magazine(12, 40).fireInterval(8)
                    .modes(SINGLE, BURST, SPREAD).burst(3, 2).fan(5, 30.0f).visual(ProjectileVisual.BUBBLE, 1.6f)
                    .modeTraits(BURST, t().damage(0.55f).scale(0.6f).build())
                    .modeTraits(SPREAD, t().scale(0.6f).build()).build(),
            RangerWeaponSpec.builder("arc_jelly_rifle").damage(3.2f)
                    .recoil(RecoilProfile.RIFLE.withEnergyPulse(0.5f))
                    .traits(t().element(Element.ELECTRIC).chain(2, 6.0f, 0.35f).build()).build(),
            RangerWeaponSpec.builder("hivebreaker").damage(3.05f).magazine(40, 50).modes(SINGLE, AUTO).build(),
            RangerWeaponSpec.builder("draconic_assault").damage(3.25f).magazine(36, 44).fireInterval(6)
                    .autoInterval(4).modes(BURST, AUTO).burst(3, 2).special(20).recoil(1.2f)
                    .modeTraits(AUTO, t().damage(1.2f).build()).build(),
            RangerWeaponSpec.builder("chaotic_bubble_rifle").damage(3.0f).magazine(40, 46).fireInterval(3).special(600)
                    .recoil(RecoilProfile.RIFLE.withEnergyPulse(0.7f)).build(),

            // ----------------------------------------------- Sniper rifles: big hits through a scope, piercing.
            RangerWeaponSpec.builder("pearlshot").damage(10.3f).scope(ScopeType.SIMPLE, 0.35f).build(),
            RangerWeaponSpec.builder("frostbite_sniper").damage(11.25f).magazine(4, 50).fireInterval(26)
                    .scope(ScopeType.CRYSTAL, 0.33f)
                    .traits(t().element(Element.FROST).explosion(2.5f, 0.4f).build()).build(),
            RangerWeaponSpec.builder("venom_longshot").damage(13.7f).scope(ScopeType.ORGANIC, 0.3f)
                    .traits(t().element(Element.VENOM).mark(2, 200).build()).build(),
            RangerWeaponSpec.builder("bubble_rail").damage(22.85f).magazine(3, 50).fireInterval(10).modes(CHARGED)
                    .charge(30).ballistics(8.0f, 0.0f).range(64.0f).scope(ScopeType.ENERGY, 0.3f)
                    .visual(ProjectileVisual.RAIL_BUBBLE, 1.0f).recoil(RecoilProfile.SNIPER.withEnergyPulse(1.0f))
                    .traits(t().pierce(64, 0.0f).build()).build(),
            RangerWeaponSpec.builder("portal_piercer").damage(17.15f).scope(ScopeType.DUAL, 0.3f)
                    .recoil(RecoilProfile.SNIPER.withEnergyPulse(0.6f))
                    .traits(t().element(Element.ABYSSAL).portalDive().build()).build(),
            RangerWeaponSpec.builder("celestial_longbow_rifle").damage(24.0f).magazine(4, 48).fireInterval(12)
                    .modes(CHARGED).charge(24).chargeFloor(0.4f, 0.5f).scope(ScopeType.STELLAR, 0.3f)
                    .traits(t().element(Element.CELESTIAL).build())
                    .fullCharge(t().starfall(3, 0.3f).build()).fullChargeVisual(ProjectileVisual.STAR).build(),
            RangerWeaponSpec.builder("abyssal_executioner").damage(21.2f).fireInterval(26).magazine(5, 52)
                    .modes(SINGLE, CHARGED).scope(ScopeType.ABYSS, 0.28f).recoil(1.15f)
                    .traits(t().element(Element.ABYSSAL)
                            .field(new FieldSpawn(FieldKind.RIFT, 3.0f, 20, 0.25f)).build())
                    .modeTraits(CHARGED, t().damage(1.8f).build())
                    .fullCharge(t().field(new FieldSpawn(FieldKind.RIFT, 4.0f, 20, 0.25f)).build()).build(),
            RangerWeaponSpec.builder("draconic_obliterator").damage(21.2f).fireInterval(26).magazine(5, 54)
                    .modes(SINGLE, CHARGED).special(500).pierce(3).scope(ScopeType.DRACONIC, 0.28f).recoil(1.25f)
                    .visual(ProjectileVisual.DRAGON_BOLT, 1.0f)
                    .traits(t().element(Element.EMBER).build())
                    .modeTraits(CHARGED, t().damage(1.8f).build())
                    .fullCharge(t().explosion(2.5f, 0.6f).scale(1.4f).build()).build(),
            RangerWeaponSpec.builder("timebreaker").damage(23.5f).magazine(6, 52).scope(ScopeType.CLOCKWORK, 0.28f)
                    .recoil(RecoilProfile.SNIPER.withEnergyPulse(0.6f))
                    .traits(t().field(new FieldSpawn(FieldKind.TIME_MARK, 0.6f, 40, 0.6f)).build()).build(),
            RangerWeaponSpec.builder("bubble_singularity_cannon").damage(51.2f).magazine(3, 60).fireInterval(12)
                    .modes(CHARGED).charge(40).chargeFloor(0.35f, 0.5f).special(800)
                    .scope(ScopeType.SINGULARITY, 0.25f).recoil(RecoilProfile.SNIPER.scaled(1.3f).withEnergyPulse(1.0f))
                    .fullCharge(t().field(new FieldSpawn(FieldKind.SINGULARITY, 9.0f, 50, 1.2f)).build())
                    .fullChargeVisual(ProjectileVisual.SINGULARITY_ORB).build());

    private static final Map<String, RangerWeaponSpec> BY_ID = index();

    private RangerSpecs() {
    }

    private static ProjectileTraits.Builder t() {
        return ProjectileTraits.builder();
    }

    private static Map<String, RangerWeaponSpec> index() {
        Map<String, RangerWeaponSpec> byId = new LinkedHashMap<>();
        for (RangerWeaponSpec spec : ALL) {
            if (byId.put(spec.id(), spec) != null) {
                throw new IllegalStateException("ranger weapon " + spec.id() + " is specified twice");
            }
        }
        return Map.copyOf(byId);
    }

    /** The spec of the weapon with this id (without the namespace). */
    public static Optional<RangerWeaponSpec> find(String id) {
        return Optional.ofNullable(id == null ? null : BY_ID.get(id));
    }

    /**
     * The spec of the weapon with this id.
     *
     * @throws IllegalArgumentException if there is no such weapon
     */
    public static RangerWeaponSpec get(String id) {
        return find(id).orElseThrow(() -> new IllegalArgumentException("no ranger weapon spec " + id));
    }

    /** The sustained damage per second a weapon of this stage (1..5) aims for. */
    public static float stageDps(int stage) {
        return STAGE_DPS[Math.max(1, Math.min(5, stage))];
    }
}
