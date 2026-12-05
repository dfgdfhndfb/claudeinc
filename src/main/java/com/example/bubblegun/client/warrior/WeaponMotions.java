package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.anim.motion.warrior.CataclysmMaulMotion;
import com.example.bubblegun.client.anim.motion.warrior.ChainbladeMotion;
import com.example.bubblegun.client.anim.motion.warrior.ChakramsMotion;
import com.example.bubblegun.client.anim.motion.warrior.DragonSlayerMotion;
import com.example.bubblegun.client.anim.motion.warrior.GauntletsMotion;
import com.example.bubblegun.client.anim.motion.warrior.GlaiveMotion;
import com.example.bubblegun.client.anim.motion.warrior.ScytheMotion;
import com.example.bubblegun.client.anim.motion.warrior.TitanbreakerAxeMotion;
import com.example.bubblegun.client.anim.motion.warrior.TwinBladesMotion;
import com.example.bubblegun.client.anim.motion.warrior.WeaponMotion;
import com.example.bubblegun.client.anim.motion.warrior.WorldsplitterMotion;
import com.example.bubblegun.client.slash.BladeAnchors;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.weapon.AbyssalGlaive;
import com.example.bubblegun.warrior.weapon.BubblebreakerGauntlets;
import com.example.bubblegun.warrior.weapon.CataclysmMaul;
import com.example.bubblegun.warrior.weapon.DragonSlayer;
import com.example.bubblegun.warrior.weapon.EclipseScythe;
import com.example.bubblegun.warrior.weapon.RoyalChakrams;
import com.example.bubblegun.warrior.weapon.SerpentChainblade;
import com.example.bubblegun.warrior.weapon.TitanbreakerAxe;
import com.example.bubblegun.warrior.weapon.TwinAbyssBlades;
import com.example.bubblegun.warrior.weapon.WorldsplitterGreatblade;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.Map;

/** The motion of each warrior weapon, by its id. */
@Environment(EnvType.CLIENT)
public final class WeaponMotions {

    private static final Map<String, WeaponMotion> MOTIONS = Map.of(
            AbyssalGlaive.SPEC.id(), GlaiveMotion.INSTANCE,
            DragonSlayer.SPEC.id(), DragonSlayerMotion.INSTANCE,
            CataclysmMaul.SPEC.id(), CataclysmMaulMotion.INSTANCE,
            TitanbreakerAxe.SPEC.id(), TitanbreakerAxeMotion.INSTANCE,
            TwinAbyssBlades.SPEC.id(), TwinBladesMotion.INSTANCE,
            BubblebreakerGauntlets.SPEC.id(), GauntletsMotion.INSTANCE,
            RoyalChakrams.SPEC.id(), ChakramsMotion.INSTANCE,
            SerpentChainblade.SPEC.id(), ChainbladeMotion.INSTANCE,
            EclipseScythe.SPEC.id(), ScytheMotion.INSTANCE,
            WorldsplitterGreatblade.SPEC.id(), WorldsplitterMotion.INSTANCE);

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
