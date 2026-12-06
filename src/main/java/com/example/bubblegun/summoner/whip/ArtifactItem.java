package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.accessory.AccessoryRarity;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import com.example.bubblegun.warrior.WeaponSounds;

/**
 * A summoner's artefact (marionette strings, a bell, a conductor's staff, a crown): fought with like a whip (the
 * same controls, summon damage, marks and orders for the minions) but no whip, so its tooltip calls it an
 * artefact and explains its own controls.
 */
public class ArtifactItem extends WhipItem {

    /**
     * @param tier how rare it is
     * @param mark the mark its blows leave
     */
    public ArtifactItem(WarriorWeaponSpec spec, WeaponBehavior behavior, WeaponSounds sounds, AccessoryRarity tier,
                        MarkType mark) {
        super(spec, behavior, sounds, tier, mark);
    }

    @Override
    protected String tierKey() {
        return "tooltip.bubblegun.artifact_tier";
    }

    @Override
    protected String controlsKey() {
        return "tooltip.bubblegun.artifact_controls";
    }
}
