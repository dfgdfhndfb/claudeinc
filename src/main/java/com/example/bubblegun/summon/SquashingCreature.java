package com.example.bubblegun.summon;

/** A soft creature that squashes when it lands ({@link SquashAnimation}); renderers deform it by this. */
public interface SquashingCreature {

    /** How squashed it is: positive flattens and spreads it, negative stretches it, 0 at rest. */
    float squash(float tickDelta);
}
