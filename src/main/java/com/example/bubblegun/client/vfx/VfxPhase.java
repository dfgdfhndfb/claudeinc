package com.example.bubblegun.client.vfx;

import com.example.bubblegun.ranger.core.ImpactKind;
import org.jetbrains.annotations.Nullable;

/**
 * The parts of a shot's life a visual profile can dress, in the order they happen: the weapon prepares and charges,
 * releases, the projectile flies (locking on, piercing, bouncing, splitting or turning into a creature on the way),
 * strikes or bursts, leaves something behind and fades.
 */
public enum VfxPhase {
    PREPARE("prepare"),
    CHARGE("charge"),
    CHARGE_FULL("charge_full"),
    RELEASE("release"),
    FLIGHT("flight"),
    HOMING_LOCK("homing_lock"),
    PIERCE("pierce"),
    RICOCHET("ricochet"),
    SPLIT("split"),
    TRANSFORM("transform"),
    IMPACT_ENTITY("impact.entity"),
    IMPACT_BOSS("impact.boss"),
    IMPACT_BLOCK("impact.block"),
    IMPACT_LIQUID("impact.liquid"),
    EXPLODE("explode"),
    RESIDUE("residue"),
    FADE("fade");

    private static final VfxPhase[] VALUES = values();

    private final String key;

    VfxPhase(String key) {
        this.key = key;
    }

    /** The phase's key in a profile ({@code impact.entity} is {@code "impact": {"entity": ...}}). */
    public String key() {
        return key;
    }

    /** The phase with this key, or null. */
    @Nullable
    public static VfxPhase byKey(String key) {
        for (VfxPhase phase : VALUES) {
            if (phase.key.equals(key)) {
                return phase;
            }
        }
        return null;
    }

    /** The phase a server-reported impact plays. */
    public static VfxPhase of(ImpactKind kind) {
        return switch (kind) {
            case ENTITY -> IMPACT_ENTITY;
            case BOSS -> IMPACT_BOSS;
            case BLOCK -> IMPACT_BLOCK;
            case LIQUID -> IMPACT_LIQUID;
            case PIERCE -> PIERCE;
            case RICOCHET -> RICOCHET;
            case SPLIT -> SPLIT;
            case TRANSFORM -> TRANSFORM;
            case EXPLODE -> EXPLODE;
            case EXPIRE -> FADE;
        };
    }

    /**
     * The phase played instead when a profile does not dress this one, or null if nothing stands in: a boss is
     * struck as any creature, liquid as a block, a pierce and a burst as a strike, a full charge as a charge.
     */
    @Nullable
    public VfxPhase fallback() {
        return switch (this) {
            case IMPACT_BOSS, PIERCE -> IMPACT_ENTITY;
            case IMPACT_LIQUID, RICOCHET, EXPLODE -> IMPACT_BLOCK;
            case IMPACT_BLOCK -> IMPACT_ENTITY;
            case CHARGE_FULL -> CHARGE;
            default -> null;
        };
    }
}
