package com.example.bubblegun.client.ultimate.logic;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.render.FxGeometry;
import org.jetbrains.annotations.Nullable;

/**
 * A writer that passes pieces on to another until a budget is spent, then drops the rest: one cast of an expansion
 * ultimate can never flood a frame, whatever its settings or a bug in a shape's counts. Pieces that are invisible
 * (fully transparent) or not finite are dropped without being counted. Reused: {@link #start} it for each cast and
 * pass.
 */
public final class BudgetWriter implements FxGeometry.Writer {

    @Nullable
    private FxGeometry.Writer target;
    private int budget;
    private int written;
    private int dropped;

    /** Starts writing to {@code writer}, at most {@code pieces} pieces; returns this writer. */
    public BudgetWriter start(FxGeometry.Writer writer, int pieces) {
        this.target = writer;
        this.budget = Math.max(0, pieces);
        this.written = 0;
        this.dropped = 0;
        return this;
    }

    /** Pieces passed on since {@link #start}. */
    public int written() {
        return written;
    }

    /** Pieces dropped since {@link #start} because the budget was spent. */
    public int dropped() {
        return dropped;
    }

    /** Whether the budget is spent. */
    public boolean spent() {
        return written >= budget;
    }

    @Override
    public boolean accepts(FxEffect.Material material) {
        return target != null && !spent() && target.accepts(material);
    }

    @Override
    public void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by, double bz,
                        float widthB, int colorB, FxEffect.Material material, float glow) {
        if (target == null || ((colorA >>> 24) == 0 && (colorB >>> 24) == 0)
                || !Double.isFinite(ax + ay + az + bx + by + bz) || !Float.isFinite(widthA + widthB)) {
            return;
        }
        if (take()) {
            target.segment(ax, ay, az, widthA, colorA, bx, by, bz, widthB, colorB, material, glow);
        }
    }

    @Override
    public void glow(double x, double y, double z, float size, int color, FxEffect.Material material, float glow) {
        if (target == null || (color >>> 24) == 0 || !Double.isFinite(x + y + z) || !(size > 0.0f)
                || !Float.isFinite(size)) {
            return;
        }
        if (take()) {
            target.glow(x, y, z, size, color, material, glow);
        }
    }

    @Override
    public void bubble(double x, double y, double z, float size, int color, float seed) {
        if (target == null || (color >>> 24) == 0 || !Double.isFinite(x + y + z) || !(size > 0.0f)
                || !Float.isFinite(size)) {
            return;
        }
        if (take()) {
            target.bubble(x, y, z, size, color, seed);
        }
    }

    private boolean take() {
        if (written >= budget) {
            dropped++;
            return false;
        }
        written++;
        return true;
    }
}
