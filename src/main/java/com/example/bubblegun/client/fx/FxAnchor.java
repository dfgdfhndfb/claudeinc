package com.example.bubblegun.client.fx;

/**
 * A point on a model: the bone {@code bone} of what {@code owner} is drawn with (a creature's armour, say). Effects
 * attached to an anchor follow the bone as it is animated; when the bone has not been drawn lately (first person,
 * invisible, too far for its detail), they follow the owner's middle instead. The game side resolves anchors
 * through {@link FxSources}.
 *
 * @param owner what the model belongs to (compared by identity)
 * @param bone  the bone's name
 */
public record FxAnchor(Object owner, String bone) {

    /** @throws IllegalArgumentException if the bone name is empty */
    public FxAnchor {
        if (bone.isEmpty()) {
            throw new IllegalArgumentException("an anchor needs a bone name");
        }
    }
}
