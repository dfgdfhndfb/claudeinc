package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.ranger.core.ScopeType;

import java.util.ArrayList;
import java.util.List;

/**
 * Reticles drawn in code for scopes whose texture ({@code textures/gui/ranger/scope_<type>.png}) is missing, each its
 * own shape so no two scopes look alike: a plain cross, a crystal's diamond, an organic eye's slit, energy rings, two
 * linked lenses, a star's rays, the abyss's heavy ring, a dragon's slit and chevrons, a clock face, a singularity's
 * broken rings. Coordinates are shares of the reticle's radius, x right and y down, the crosshair at (0, 0).
 */
public final class Reticles {

    /** A piece of a reticle. */
    public sealed interface Piece permits Line, Ring, Dot {
    }

    /**
     * A straight line.
     *
     * @param x1        start x
     * @param y1        start y
     * @param x2        end x
     * @param y2        end y
     * @param thickness pixels
     */
    public record Line(float x1, float y1, float x2, float y2, int thickness) implements Piece {
    }

    /**
     * A circle (or broken circle) round a centre.
     *
     * @param x         centre x
     * @param y         centre y
     * @param radius    radius
     * @param thickness pixels
     * @param dashes    0 for a whole ring, else how many dashes it is broken into
     */
    public record Ring(float x, float y, float radius, int thickness, int dashes) implements Piece {
    }

    /**
     * A filled square dot.
     *
     * @param x    centre x
     * @param y    centre y
     * @param size pixels across
     */
    public record Dot(float x, float y, int size) implements Piece {
    }

    private Reticles() {
    }

    /** The pieces of a scope's reticle (none for sights that are not scopes). */
    public static List<Piece> of(ScopeType scope) {
        List<Piece> pieces = new ArrayList<>();
        switch (scope) {
            case NONE, IRON -> {
                return List.of();
            }
            case SIMPLE -> {
                cross(pieces, 0.06f, 1.0f, 1);
                pieces.add(new Dot(0.0f, 0.0f, 2));
            }
            case CRYSTAL -> {
                float r = 0.32f;
                pieces.add(new Line(0.0f, -r, r, 0.0f, 1));
                pieces.add(new Line(r, 0.0f, 0.0f, r, 1));
                pieces.add(new Line(0.0f, r, -r, 0.0f, 1));
                pieces.add(new Line(-r, 0.0f, 0.0f, -r, 1));
                cross(pieces, r, 0.95f, 1);
                pieces.add(new Ring(0.0f, 0.0f, 0.62f, 1, 6));
            }
            case ORGANIC -> {
                pieces.add(new Ring(0.0f, 0.0f, 0.75f, 2, 0));
                pieces.add(new Line(0.0f, -0.42f, 0.07f, 0.0f, 1));
                pieces.add(new Line(0.07f, 0.0f, 0.0f, 0.42f, 1));
                pieces.add(new Line(0.0f, 0.42f, -0.07f, 0.0f, 1));
                pieces.add(new Line(-0.07f, 0.0f, 0.0f, -0.42f, 1));
                for (int vein = 0; vein < 5; vein++) {
                    double angle = Math.toRadians(200 + vein * 35);
                    pieces.add(new Line((float) Math.cos(angle) * 0.75f, (float) Math.sin(angle) * 0.75f,
                            (float) Math.cos(angle + 0.15) * 0.55f, (float) Math.sin(angle + 0.15) * 0.55f, 1));
                }
            }
            case ENERGY -> {
                pieces.add(new Ring(0.0f, 0.0f, 0.22f, 1, 0));
                pieces.add(new Ring(0.0f, 0.0f, 0.52f, 1, 12));
                pieces.add(new Ring(0.0f, 0.0f, 0.85f, 2, 0));
                cross(pieces, 0.24f, 0.5f, 1);
            }
            case DUAL -> {
                pieces.add(new Ring(-0.3f, 0.0f, 0.26f, 1, 0));
                pieces.add(new Ring(0.3f, 0.0f, 0.26f, 1, 0));
                pieces.add(new Line(-1.0f, 0.0f, -0.56f, 0.0f, 1));
                pieces.add(new Line(0.56f, 0.0f, 1.0f, 0.0f, 1));
                pieces.add(new Dot(0.0f, 0.0f, 2));
            }
            case STELLAR -> {
                for (int ray = 0; ray < 8; ray++) {
                    double angle = Math.toRadians(ray * 45.0);
                    float inner = ray % 2 == 0 ? 0.12f : 0.2f;
                    float outer = ray % 2 == 0 ? 0.48f : 0.32f;
                    pieces.add(new Line((float) Math.cos(angle) * inner, (float) Math.sin(angle) * inner,
                            (float) Math.cos(angle) * outer, (float) Math.sin(angle) * outer, 1));
                }
                pieces.add(new Ring(0.0f, 0.0f, 0.8f, 1, 16));
                pieces.add(new Dot(0.0f, 0.0f, 1));
            }
            case ABYSS -> {
                pieces.add(new Ring(0.0f, 0.0f, 0.5f, 3, 0));
                pieces.add(new Dot(0.0f, 0.0f, 3));
                pieces.add(new Line(0.0f, 0.55f, 0.0f, 1.0f, 2));
                pieces.add(new Line(-0.55f, 0.0f, -0.9f, 0.0f, 1));
                pieces.add(new Line(0.55f, 0.0f, 0.9f, 0.0f, 1));
            }
            case DRACONIC -> {
                pieces.add(new Line(0.0f, -0.6f, 0.0f, -0.08f, 2));
                pieces.add(new Line(0.0f, 0.08f, 0.0f, 0.6f, 2));
                pieces.add(new Line(-0.35f, 0.25f, 0.0f, 0.42f, 1));
                pieces.add(new Line(0.0f, 0.42f, 0.35f, 0.25f, 1));
                pieces.add(new Line(-0.35f, 0.4f, 0.0f, 0.57f, 1));
                pieces.add(new Line(0.0f, 0.57f, 0.35f, 0.4f, 1));
                pieces.add(new Ring(0.0f, 0.0f, 0.9f, 2, 8));
            }
            case CLOCKWORK -> {
                pieces.add(new Ring(0.0f, 0.0f, 0.8f, 1, 0));
                for (int hour = 0; hour < 12; hour++) {
                    double angle = Math.toRadians(hour * 30.0);
                    float inner = hour % 3 == 0 ? 0.62f : 0.7f;
                    pieces.add(new Line((float) Math.cos(angle) * inner, (float) Math.sin(angle) * inner,
                            (float) Math.cos(angle) * 0.8f, (float) Math.sin(angle) * 0.8f, 1));
                }
                pieces.add(new Line(0.0f, 0.0f, 0.0f, -0.48f, 1));
                pieces.add(new Line(0.0f, 0.0f, 0.32f, 0.0f, 1));
            }
            case SINGULARITY -> {
                for (int ring = 1; ring <= 4; ring++) {
                    pieces.add(new Ring(0.0f, 0.0f, ring * 0.2f, 1, 4 + ring * 4));
                }
                pieces.add(new Dot(0.0f, 0.0f, 2));
            }
        }
        return List.copyOf(pieces);
    }

    /** A cross from {@code gap} out to {@code reach}, leaving the middle clear. */
    private static void cross(List<Piece> pieces, float gap, float reach, int thickness) {
        pieces.add(new Line(-reach, 0.0f, -gap, 0.0f, thickness));
        pieces.add(new Line(gap, 0.0f, reach, 0.0f, thickness));
        pieces.add(new Line(0.0f, -reach, 0.0f, -gap, thickness));
        pieces.add(new Line(0.0f, gap, 0.0f, reach, thickness));
    }
}
