package com.example.bubblegun.ranger.ability;

import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.ShotPlan;

import java.util.ArrayList;
import java.util.List;

/** Small edits of planned projectiles for weapon mechanics. */
final class Projectiles {

    private Projectiles() {
    }

    /** The projectile with {@code extra} traits on top of its own. */
    static ShotPlan.Projectile withTraits(ShotPlan.Projectile p, ProjectileTraits extra) {
        return new ShotPlan.Projectile(p.yaw(), p.pitch(), p.speed(), p.damage(), p.gravity(),
                p.traits().merge(extra), p.visual(), p.scale(), p.lifetimeTicks(), p.barrel(), p.side());
    }

    /** The projectile with its damage times {@code factor}. */
    static ShotPlan.Projectile withDamage(ShotPlan.Projectile p, float factor) {
        return new ShotPlan.Projectile(p.yaw(), p.pitch(), p.speed(), p.damage() * factor, p.gravity(), p.traits(),
                p.visual(), p.scale(), p.lifetimeTicks(), p.barrel(), p.side());
    }

    /** The projectile turned {@code yaw} degrees to the right. */
    static ShotPlan.Projectile turned(ShotPlan.Projectile p, float yaw) {
        return new ShotPlan.Projectile(p.yaw() + yaw, p.pitch(), p.speed(), p.damage(), p.gravity(), p.traits(),
                p.visual(), p.scale(), p.lifetimeTicks(), p.barrel(), p.side());
    }

    /** Every projectile with {@code extra} traits on top. */
    static List<ShotPlan.Projectile> withTraits(List<ShotPlan.Projectile> projectiles, ProjectileTraits extra) {
        List<ShotPlan.Projectile> changed = new ArrayList<>(projectiles.size());
        for (ShotPlan.Projectile projectile : projectiles) {
            changed.add(withTraits(projectile, extra));
        }
        return changed;
    }
}
