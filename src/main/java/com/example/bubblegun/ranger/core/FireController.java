package com.example.bubblegun.ranger.core;

import java.util.List;
import java.util.random.RandomGenerator;

/**
 * The trigger and mechanism of one ranger weapon in one player's hands, tick by tick: single shots, bursts,
 * automatic fire, drawing a bow, charging, cocking and loading a crossbow, the magazine, reloads, jams, the special
 * attack's cooldown and the spread that builds up under sustained fire.
 *
 * <p>The server runs one per player to decide when shots happen; the client runs its own with the same inputs to
 * predict them (animations, sounds and the HUD without waiting for the server). Everything is deterministic: the
 * only randomness (jams) comes from the generator passed in.
 *
 * <p>Every method that can make the weapon do something appends what it did to {@code out}, in order: shots
 * ({@link RangerEvent#FIRE}, {@link RangerEvent#FIRE_CHARGED}, with their power and barrel) and everything else
 * the player should see or hear. Ammunition itself is not touched: the caller passes in how many rounds the
 * player has ({@code reserve}) and spends one for every shot.
 *
 * <p>Not thread-safe; one instance belongs to one player's held weapon.
 */
public final class FireController {

    /**
     * One thing the weapon did.
     *
     * @param event   what
     * @param power   draw or charge 0..1 for drawn and charged shots, 1 otherwise
     * @param variant which barrel fired (twin weapons), the new mode index ({@link RangerEvent#MODE_SWITCH}),
     *                1 for a reload from empty ({@link RangerEvent#RELOAD_START}); 0 otherwise
     */
    public record Output(RangerEvent event, float power, int variant) {

        /** Whether this is a shot. */
        public boolean isShot() {
            return event == RangerEvent.FIRE || event == RangerEvent.FIRE_CHARGED;
        }
    }

    /** A press that comes a little early (the weapon still cycling) is remembered this long. */
    public static final int PRESS_BUFFER_TICKS = 3;
    /** Sustained fire stops adding spread once the weapon has been quiet this long. */
    public static final int BLOOM_HOLD_TICKS = 6;
    /** Least spread recovered per quiet tick, degrees. */
    public static final float MIN_BLOOM_RECOVERY = 0.1f;

    private final RangerWeaponSpec spec;
    private int modeIndex;
    private int magazine;
    private int reserve;
    private int cooldown;
    private int reloadLeft;
    private int reloadTotal = 1;
    /** Charge in draw-speed-scaled ticks; negative when not charging. */
    private float chargeProgress = -1.0f;
    /** Real ticks the current charge has been held. */
    private int chargeHeldTicks;
    private boolean chargeFullAnnounced;
    /** Ticks the current charge has been held at full (for weapons whose charge spills). */
    private int fullHeldTicks;
    /** Whether the current charge spilled and is held at the spec's fallback until release. */
    private boolean spilled;
    /** The charge stage last reported ({@link RangerEvent#CHARGE_STAGE}); -1 when not charging. */
    private int reportedStage = -1;
    private boolean triggerHeld;
    private int bufferedPress;
    private int burstLeft;
    private int burstTimer;
    private boolean jammed;
    private int specialLeft;
    private int specialTotal = 1;
    private int shotsFired;
    private float bloom;
    private int quietTicks;
    private int barrel;
    /** Whether {@link #tick} is running (shots fired inside it already count this tick). */
    private boolean insideTick;
    /**
     * A shot was fired between two ticks (by a press or release, which the server handles at the start of a tick):
     * the next tick must not count down its cooldown or burst, or the weapon would fire a tick early.
     */
    private boolean holdNextTick;

    /**
     * A weapon just drawn: it cannot fire for its {@link RangerWeaponSpec#equipTicks()}.
     *
     * @param magazine  rounds loaded, as stored in the weapon (clamped to the magazine)
     * @param modeIndex the fire mode, as stored in the weapon (an unknown index means the first)
     */
    public FireController(RangerWeaponSpec spec, int magazine, int modeIndex) {
        this.spec = spec;
        this.magazine = spec.directFeed() ? 0 : Math.max(0, Math.min(spec.magazine(), magazine));
        this.modeIndex = modeIndex >= 0 && modeIndex < spec.modes().size() ? modeIndex : 0;
        this.cooldown = spec.equipTicks();
    }

    /** The weapon this controls. */
    public RangerWeaponSpec spec() {
        return spec;
    }

    /** The trigger was pressed. */
    public void press(RandomGenerator random, List<Output> out) {
        triggerHeld = true;
        if (jammed) {
            out.add(new Output(RangerEvent.JAM, 1.0f, 0));
            return;
        }
        if (reloading()) {
            return;
        }
        if (mode().charges()) {
            if (chargeProgress < 0.0f) {
                if (ready()) {
                    startCharge(out);
                } else {
                    bufferedPress = PRESS_BUFFER_TICKS;
                }
            }
            return;
        }
        if (ready()) {
            pressed(random, out);
        } else {
            bufferedPress = PRESS_BUFFER_TICKS;
        }
    }

    /**
     * The trigger was let go: a drawn or charged shot is fired, or cancelled if too weak.
     *
     * @param clientHeldTicks how long the client saw the trigger held, ticks; when shorter than the server saw (the
     *                        release message came late), the charge is scaled down to what the player saw; 0 or
     *                        less if unknown
     */
    public void release(int clientHeldTicks, RandomGenerator random, List<Output> out) {
        triggerHeld = false;
        if (mode().charges()) {
            bufferedPress = 0;
        }
        if (chargeProgress < 0.0f) {
            return;
        }
        float progress = chargeProgress;
        if (clientHeldTicks > 0 && clientHeldTicks < chargeHeldTicks) {
            progress *= clientHeldTicks / (float) chargeHeldTicks;
        }
        float power = Math.min(1.0f, progress / Math.max(1, spec.chargeTicks()));
        endCharge();
        if (power + 1.0e-6f < spec.minCharge() || !hasRound()) {
            out.add(new Output(RangerEvent.CHARGE_CANCEL, power, 0));
            return;
        }
        fire(power >= RangerWeaponSpec.FULL_CHARGE ? 1.0f : power, true, random, out);
        armCooldown(spec.intervalFor(mode()));
    }

    /** The player switches to the next fire mode (not in the middle of a burst). */
    public void cycleMode(List<Output> out) {
        if (spec.modes().size() <= 1 || burstLeft > 0) {
            return;
        }
        cancelCharge(out);
        bufferedPress = 0;
        modeIndex = (modeIndex + 1) % spec.modes().size();
        out.add(new Output(RangerEvent.MODE_SWITCH, 1.0f, modeIndex));
    }

    /**
     * The player asks to reload (crossbows: to cock and load). Nothing happens for bows, while already reloading,
     * with a full magazine (unless jammed), or when there are no more rounds than already loaded (then the weapon
     * clicks empty).
     *
     * @param reserve rounds of the selected ammunition the player has
     */
    public void reload(int reserve, RangerStats stats, List<Output> out) {
        this.reserve = Math.max(0, reserve);
        if (spec.directFeed() || reloading() || burstLeft > 0) {
            return;
        }
        if (!jammed && magazine >= spec.magazine()) {
            return;
        }
        if (!jammed && this.reserve <= magazine) {
            out.add(new Output(RangerEvent.EMPTY, 1.0f, 0));
            return;
        }
        startReload(stats, out);
    }

    /**
     * The player uses the special attack: allowed when the weapon has one, it is off cooldown and no reload runs
     * (and, for a weapon whose special spends its drawn arrow, at full draw).
     *
     * @param cooldownScale multiplier of the cooldown (armour bonuses), 0.1..2
     * @return whether it was used (the caller then makes it happen)
     */
    public boolean trySpecial(float cooldownScale, List<Output> out) {
        if (!spec.hasSpecial() || specialLeft > 0 || reloading() || jammed) {
            return false;
        }
        if (spec.specialAtFullCharge() && !fullyCharged()) {
            return false;
        }
        float scale = Float.isFinite(cooldownScale) ? Math.max(0.1f, Math.min(2.0f, cooldownScale)) : 1.0f;
        cancelCharge(out);
        specialTotal = Math.max(1, Math.round(spec.specialCooldownTicks() * scale));
        specialLeft = specialTotal;
        out.add(new Output(RangerEvent.SPECIAL, 1.0f, 0));
        return true;
    }

    /**
     * Advances the weapon by one tick.
     *
     * @param reserve rounds of the selected ammunition the player has right now
     * @param stats   the player's ranger attributes
     */
    public void tick(int reserve, RangerStats stats, RandomGenerator random, List<Output> out) {
        this.reserve = Math.max(0, reserve);
        insideTick = true;
        try {
            tickInside(stats, random, out);
        } finally {
            insideTick = false;
        }
    }

    private void tickInside(RangerStats stats, RandomGenerator random, List<Output> out) {
        boolean held = holdNextTick;
        holdNextTick = false;
        if (specialLeft > 0) {
            specialLeft--;
        }
        if (cooldown > 0 && !held) {
            cooldown--;
        }
        quietTicks++;
        if (quietTicks > BLOOM_HOLD_TICKS && bloom > 0.0f) {
            bloom = Math.max(0.0f, bloom - Math.max(MIN_BLOOM_RECOVERY, spec.bloomMax() / 15.0f));
        }
        if (reloading()) {
            reloadLeft--;
            if (reloadLeft == 0) {
                magazine = Math.min(spec.magazine(), this.reserve);
                jammed = false;
                out.add(new Output(RangerEvent.RELOAD_END, 1.0f, 0));
            }
            return;
        }
        if (jammed) {
            return;
        }
        if (chargeProgress >= 0.0f) {
            tickCharge(stats, out);
        }
        if (burstLeft > 0) {
            if (!held) {
                tickBurst(random, out);
            }
        } else if (mode() == RangerFireMode.AUTO && triggerHeld && ready() && hasRound()) {
            fire(1.0f, false, random, out);
            armCooldown(spec.intervalFor(RangerFireMode.AUTO));
        }
        if (bufferedPress > 0) {
            bufferedPress--;
            if (ready()) {
                bufferedPress = 0;
                if (mode().charges()) {
                    if (triggerHeld && chargeProgress < 0.0f) {
                        startCharge(out);
                    }
                } else {
                    pressed(random, out);
                }
            }
        }
        if (!spec.directFeed() && magazine == 0 && this.reserve > 0 && ready() && chargeProgress < 0.0f) {
            startReload(stats, out);
        }
    }

    private void tickCharge(RangerStats stats, List<Output> out) {
        if (!hasRound()) {
            cancelCharge(out);
            return;
        }
        chargeHeldTicks++;
        float limit = spilled ? spec.chargeTicks() * spec.overholdFallback() : spec.chargeTicks();
        chargeProgress = Math.min(limit, chargeProgress + stats.drawSpeed());
        if (!chargeFullAnnounced && chargeProgress >= spec.chargeTicks()) {
            chargeFullAnnounced = true;
            out.add(new Output(RangerEvent.CHARGE_FULL, 1.0f, 0));
        }
        if (!spilled && spec.overholdTicks() > 0 && chargeProgress >= spec.chargeTicks()) {
            fullHeldTicks++;
            if (fullHeldTicks > spec.overholdTicks()) {
                // Held too long: the overcharged charge spills back and cannot grow again before release.
                spilled = true;
                chargeProgress = spec.chargeTicks() * spec.overholdFallback();
            }
        }
        reportStage(out);
    }

    /** Reports the charge's stage when it changed (weapons with charge stages only). */
    private void reportStage(List<Output> out) {
        if (spec.chargeStages() <= 0) {
            return;
        }
        int stage = TideChargeStages.stageIndex(charge(), spec.chargeStages());
        if (stage != reportedStage) {
            reportedStage = stage;
            out.add(new Output(RangerEvent.CHARGE_STAGE, charge(), stage));
        }
    }

    private void tickBurst(RandomGenerator random, List<Output> out) {
        burstTimer--;
        while (burstLeft > 0 && burstTimer <= 0 && !jammed) {
            if (!hasRound()) {
                burstLeft = 0;
                break;
            }
            fire(1.0f, false, random, out);
            burstLeft--;
            burstTimer = spec.burstIntervalTicks();
        }
        if (burstLeft == 0 || jammed) {
            burstLeft = 0;
            armCooldown(spec.fireIntervalTicks());
        }
    }

    /** A press while the weapon is ready, in a mode that does not charge. */
    private void pressed(RandomGenerator random, List<Output> out) {
        if (!hasRound()) {
            out.add(new Output(RangerEvent.EMPTY, 1.0f, 0));
            return;
        }
        if (mode() == RangerFireMode.BURST) {
            burstLeft = spec.burstCount();
            burstTimer = 1;
            tickBurst(random, out);
            return;
        }
        fire(1.0f, false, random, out);
        armCooldown(spec.intervalFor(mode()));
    }

    /** Starts the wait after a shot; fired between ticks, the next tick does not count yet. */
    private void armCooldown(int ticks) {
        cooldown = ticks;
        if (!insideTick) {
            holdNextTick = true;
        }
    }

    /**
     * Restores what the weapon carried when it was last put away, so drawing it again (or switching slots) never
     * skips a wait: the time left before it may fire, its special attack's cooldown, and a jam. Call right after
     * constructing; the equip time still applies if it is longer.
     *
     * @param cooldownLeft ticks before it may fire
     * @param specialLeft  ticks before the special attack is ready
     * @param specialTotal the special attack's full cooldown, ticks
     * @param jammed       whether it was jammed
     */
    public void restore(int cooldownLeft, int specialLeft, int specialTotal, boolean jammed) {
        this.cooldown = Math.max(this.cooldown, Math.max(0, cooldownLeft));
        this.specialTotal = Math.max(1, specialTotal);
        this.specialLeft = Math.max(0, Math.min(this.specialTotal, specialLeft));
        this.jammed = jammed;
    }

    private void startCharge(List<Output> out) {
        if (!hasRound()) {
            out.add(new Output(RangerEvent.EMPTY, 1.0f, 0));
            return;
        }
        chargeProgress = 0.0f;
        chargeHeldTicks = 0;
        chargeFullAnnounced = false;
        fullHeldTicks = 0;
        spilled = false;
        reportedStage = 0;
        out.add(new Output(RangerEvent.DRAW_START, 0.0f, 0));
    }

    private void cancelCharge(List<Output> out) {
        if (chargeProgress >= 0.0f) {
            float power = charge();
            endCharge();
            out.add(new Output(RangerEvent.CHARGE_CANCEL, power, 0));
        }
    }

    private void endCharge() {
        chargeProgress = -1.0f;
        chargeHeldTicks = 0;
        chargeFullAnnounced = false;
        fullHeldTicks = 0;
        spilled = false;
        reportedStage = -1;
    }

    private void startReload(RangerStats stats, List<Output> out) {
        cancelCharge(out);
        burstLeft = 0;
        bufferedPress = 0;
        reloadTotal = stats.reloadTicks(spec.reloadTicks());
        reloadLeft = reloadTotal;
        out.add(new Output(RangerEvent.RELOAD_START, 1.0f, magazine == 0 ? 1 : 0));
    }

    private void fire(float power, boolean charged, RandomGenerator random, List<Output> out) {
        if (!spec.directFeed()) {
            magazine--;
        }
        shotsFired = shotsFired == Integer.MAX_VALUE ? 0 : shotsFired + 1;
        int firedBarrel = 0;
        if (spec.pattern() == ShotPattern.TWIN) {
            firedBarrel = barrel;
            barrel = 1 - barrel;
        }
        bloom = Math.min(spec.bloomMax(), bloom + spec.bloomPerShot());
        quietTicks = 0;
        out.add(new Output(charged ? RangerEvent.FIRE_CHARGED : RangerEvent.FIRE, power, firedBarrel));
        if (spec.jamChance() > 0.0f && random.nextFloat() < spec.jamChance()) {
            jammed = true;
            burstLeft = 0;
            out.add(new Output(RangerEvent.JAM, 1.0f, 0));
        }
    }

    /**
     * The shot just reported could not take a round from the inventory after all (it was moved away between the
     * check and the shot): the magazine is treated as empty so the weapon reloads instead of firing blanks.
     */
    public void roundMissing() {
        if (!spec.directFeed()) {
            magazine = 0;
        }
        burstLeft = 0;
    }

    private boolean hasRound() {
        return spec.directFeed() ? reserve > 0 : magazine > 0;
    }

    private boolean ready() {
        return cooldown == 0 && !reloading() && burstLeft == 0 && !jammed;
    }

    /** The current fire mode. */
    public RangerFireMode mode() {
        return spec.mode(modeIndex);
    }

    /** Index of the current fire mode in {@link RangerWeaponSpec#modes()}. */
    public int modeIndex() {
        return modeIndex;
    }

    /** Rounds loaded; for bows, 1 while there is an arrow to draw and 0 otherwise. */
    public int magazine() {
        return spec.directFeed() ? (reserve > 0 ? 1 : 0) : magazine;
    }

    /** How many rounds fit; 1 for bows. */
    public int magazineSize() {
        return spec.directFeed() ? 1 : spec.magazine();
    }

    /** Whether a reload runs. */
    public boolean reloading() {
        return reloadLeft > 0;
    }

    /** Ticks until the running reload finishes; 0 when not reloading. */
    public int reloadLeft() {
        return reloadLeft;
    }

    /** Full length of the running (or last) reload, ticks, at least 1. */
    public int reloadTotal() {
        return reloadTotal;
    }

    /** Whether the bow is drawn or the weapon charging. */
    public boolean charging() {
        return chargeProgress >= 0.0f;
    }

    /** Whether the weapon is charging and fully drawn (a spilled charge is not). */
    public boolean fullyCharged() {
        return charging() && charge() >= RangerWeaponSpec.FULL_CHARGE;
    }

    /** Whether the current charge spilled (held at full too long) and is held back until release. */
    public boolean spilled() {
        return spilled;
    }

    /** Draw or charge 0..1; 0 when not charging. */
    public float charge() {
        return chargeProgress < 0.0f ? 0.0f : Math.min(1.0f, chargeProgress / Math.max(1, spec.chargeTicks()));
    }

    /** Whether the weapon is jammed (a reload clears it). */
    public boolean jammed() {
        return jammed;
    }

    /** Ticks until the special attack is ready. */
    public int specialLeft() {
        return specialLeft;
    }

    /** Full length of the special attack's last cooldown, ticks, at least 1. */
    public int specialTotal() {
        return specialTotal;
    }

    /** Spread added by sustained fire right now, degrees. */
    public float bloom() {
        return bloom;
    }

    /** Shots fired since the weapon was drawn (wraps round to 0 after {@link Integer#MAX_VALUE}). */
    public int shotsFired() {
        return shotsFired;
    }

    /** Ticks until the weapon may fire again. */
    public int cooldownLeft() {
        return cooldown;
    }

    /** Whether the trigger is held. */
    public boolean triggerHeld() {
        return triggerHeld;
    }

    /** Whether a burst is being fired. */
    public boolean bursting() {
        return burstLeft > 0;
    }

    /** Rounds of the selected ammunition the player had at the last tick. */
    public int reserve() {
        return reserve;
    }
}
