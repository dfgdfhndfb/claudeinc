package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.Reticles;
import com.example.bubblegun.ranger.core.ScopeType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Every scope has its own reticle, inside its circle; sights that are not scopes have none. */
class ReticlesTest {

    private static boolean inside(float value) {
        return value >= -1.0f && value <= 1.0f;
    }

    @Test
    void everyScopeHasItsOwnReticleWithinItsRadius() {
        Set<List<Reticles.Piece>> seen = new HashSet<>();
        for (ScopeType scope : ScopeType.values()) {
            List<Reticles.Piece> pieces = Reticles.of(scope);
            if (!scope.scoped()) {
                assertTrue(pieces.isEmpty(), scope + " is not a scope");
                continue;
            }
            assertTrue(pieces.size() >= 3, scope + " has a real reticle");
            assertTrue(seen.add(pieces), scope + " looks unlike the others");
            for (Reticles.Piece piece : pieces) {
                boolean within = switch (piece) {
                    case Reticles.Line line -> inside(line.x1()) && inside(line.y1()) && inside(line.x2())
                            && inside(line.y2()) && line.thickness() > 0;
                    case Reticles.Ring ring -> inside(ring.x() - ring.radius()) && inside(ring.x() + ring.radius())
                            && ring.radius() > 0.0f && ring.dashes() >= 0;
                    case Reticles.Dot dot -> inside(dot.x()) && inside(dot.y()) && dot.size() > 0;
                };
                assertTrue(within, scope + ": " + piece);
            }
        }
        assertEquals(10, seen.size());
    }
}
