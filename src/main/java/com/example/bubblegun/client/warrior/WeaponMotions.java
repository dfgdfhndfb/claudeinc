package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.anim.motion.warrior.ArtifactMotion;
import com.example.bubblegun.client.anim.motion.warrior.CataclysmMaulMotion;
import com.example.bubblegun.client.anim.motion.warrior.ChainbladeMotion;
import com.example.bubblegun.client.anim.motion.warrior.ChakramsMotion;
import com.example.bubblegun.client.anim.motion.warrior.DragonSlayerMotion;
import com.example.bubblegun.client.anim.motion.warrior.GauntletsMotion;
import com.example.bubblegun.client.anim.motion.warrior.GlaiveMotion;
import com.example.bubblegun.client.anim.motion.warrior.QuadrupleReaperMotion;
import com.example.bubblegun.client.anim.motion.warrior.ScytheMotion;
import com.example.bubblegun.client.anim.motion.warrior.TidalBreakerMotion;
import com.example.bubblegun.client.anim.motion.warrior.TitanbreakerAxeMotion;
import com.example.bubblegun.client.anim.motion.warrior.TwinBladesMotion;
import com.example.bubblegun.client.anim.motion.warrior.WeaponMotion;
import com.example.bubblegun.client.anim.motion.warrior.WhipMotion;
import com.example.bubblegun.client.anim.motion.warrior.WorldsplitterMotion;
import com.example.bubblegun.client.slash.BladeAnchors;
import com.example.bubblegun.summoner.whip.WhipSpecs;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.weapon.AbyssalGlaive;
import com.example.bubblegun.warrior.weapon.BubblebreakerGauntlets;
import com.example.bubblegun.warrior.weapon.CataclysmMaul;
import com.example.bubblegun.warrior.weapon.DragonSlayer;
import com.example.bubblegun.warrior.weapon.EclipseScythe;
import com.example.bubblegun.warrior.weapon.QuadrupleReaper;
import com.example.bubblegun.warrior.weapon.RoyalChakrams;
import com.example.bubblegun.warrior.weapon.SerpentChainblade;
import com.example.bubblegun.warrior.weapon.TidalBreaker;
import com.example.bubblegun.warrior.weapon.TitanbreakerAxe;
import com.example.bubblegun.warrior.weapon.TwinAbyssBlades;
import com.example.bubblegun.warrior.weapon.WorldsplitterGreatblade;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.Map;

/** The motion of each warrior weapon, by its id. */
@Environment(EnvType.CLIENT)
public final class WeaponMotions {

    private static final Map<String, WeaponMotion> MOTIONS = Map.ofEntries(
            Map.entry(AbyssalGlaive.SPEC.id(), GlaiveMotion.INSTANCE),
            Map.entry(DragonSlayer.SPEC.id(), DragonSlayerMotion.INSTANCE),
            Map.entry(CataclysmMaul.SPEC.id(), CataclysmMaulMotion.INSTANCE),
            Map.entry(TitanbreakerAxe.SPEC.id(), TitanbreakerAxeMotion.INSTANCE),
            Map.entry(TwinAbyssBlades.SPEC.id(), TwinBladesMotion.INSTANCE),
            Map.entry(BubblebreakerGauntlets.SPEC.id(), GauntletsMotion.INSTANCE),
            Map.entry(RoyalChakrams.SPEC.id(), ChakramsMotion.INSTANCE),
            Map.entry(SerpentChainblade.SPEC.id(), ChainbladeMotion.INSTANCE),
            Map.entry(EclipseScythe.SPEC.id(), ScytheMotion.INSTANCE),
            Map.entry(QuadrupleReaper.SPEC.id(), QuadrupleReaperMotion.INSTANCE),
            Map.entry(WorldsplitterGreatblade.SPEC.id(), WorldsplitterMotion.INSTANCE),
            Map.entry(TidalBreaker.SPEC.id(), TidalBreakerMotion.INSTANCE),
            Map.entry(WhipSpecs.BUBBLE_TAMER.id(), WhipMotion.COMMAND),
            Map.entry(WhipSpecs.SERPENT_LASH.id(), WhipMotion.COIL),
            Map.entry(WhipSpecs.JELLYFISH_TENDRIL.id(), WhipMotion.BLOOM),
            Map.entry(WhipSpecs.RAINBOW_CATASTROPHE.id(), WhipMotion.STORM),
            Map.entry(WhipSpecs.ABYSSAL_CHAINWHIP.id(), WhipMotion.EXECUTION),
            Map.entry(WhipSpecs.DRAGONHEART_WHIP.id(), WhipMotion.WRATH),
            Map.entry(WhipSpecs.CELESTIAL_RIBBON.id(), WhipMotion.PARADE),
            Map.entry(WhipSpecs.BUBBLE_HYDRA.id(), WhipMotion.DEVOUR),
            Map.entry(WhipSpecs.WORLD_EATER_TENDRIL.id(), WhipMotion.RISE),
            Map.entry(WhipSpecs.DIVINE_SOAPWHIP.id(), WhipMotion.JUDGMENT),
            Map.entry(WhipSpecs.CHRONO_LASH.id(), WhipMotion.TIME),
            Map.entry(WhipSpecs.BUBBLE_SOVEREIGN.id(), WhipMotion.DOMINION),
            Map.entry(WhipSpecs.MARIONETTE_STRINGS.id(), ArtifactMotion.STRINGS),
            Map.entry(WhipSpecs.BUBBLE_BELL.id(), ArtifactMotion.BELL),
            Map.entry(WhipSpecs.ABYSSAL_CONDUCTOR.id(), ArtifactMotion.BATON),
            Map.entry(WhipSpecs.ETERNAL_BUBBLE_CROWN.id(), ArtifactMotion.CROWN));

    private WeaponMotions() {
    }

    /**
     * The motion of a weapon, given the shape of its blades (see {@link WeaponMotion#bind}) on first use.
     *
     * @throws IllegalStateException if the weapon has no motion (a weapon registered without one)
     */
    public static WeaponMotion of(WarriorWeaponItem weapon) {
        WeaponMotion motion = MOTIONS.get(weapon.spec().id());
        if (motion == null) {
            throw new IllegalStateException("no motion for warrior weapon " + weapon.spec().id());
        }
        if (!motion.bound()) {
            String id = weapon.spec().id();
            motion.bind(weapon.spec(), BladeAnchors.of(id), BladeAnchors.of(id + "_off"));
        }
        return motion;
    }
}
