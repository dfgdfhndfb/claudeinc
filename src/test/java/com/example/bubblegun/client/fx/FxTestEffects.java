package com.example.bubblegun.client.fx;

import java.io.StringReader;

/** Effects and particles for the tests, read from JSON the way the game reads them. */
final class FxTestEffects {

    private FxTestEffects() {
    }

    /** Reads an effect from JSON text. */
    static FxEffect effect(String json) {
        return FxEffectParser.parse("test.json", "bubblegun:test", new StringReader(json));
    }

    /** Reads a single particle definition from the JSON of its fields. */
    static FxEffect.Particle particle(String fields) {
        return effect("{\"emitters\": [{\"particle\": {" + fields + "}}]}").emitters().get(0).particle();
    }
}
