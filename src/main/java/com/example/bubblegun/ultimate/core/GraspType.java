package com.example.bubblegun.ultimate.core;

import java.util.List;

/**
 * The ways the abyss hands take hold of foes, each with the roles of the hands it raises.
 */
public enum GraspType {

    /** One big hand grabs, lifts and slams the target into the ground. */
    GRIP(List.of(HandRole.GRIP), 1),
    /** Two hands from both sides grab the target and throw it sideways. */
    TWIN(List.of(HandRole.TWIN_LEFT, HandRole.TWIN_RIGHT), 1),
    /** A hand from right below grabs the target and tosses it up. */
    RISING(List.of(HandRole.RISING), 1),
    /** Two hands close round the target, immobilise it and squeeze. */
    CRUSHING(List.of(HandRole.CRUSHING_LEFT, HandRole.CRUSHING_RIGHT), 1),
    /** Two big hands grab two foes and knock them together. */
    CLASH(List.of(HandRole.GRIP, HandRole.GRIP), 2);

    private final List<HandRole> roles;
    private final int targets;

    GraspType(List<HandRole> roles, int targets) {
        this.roles = roles;
        this.targets = targets;
    }

    /** The roles of its hands, in order (for a clash: the first target's hand, then the second's). */
    public List<HandRole> roles() {
        return roles;
    }

    /** How many hands it raises. */
    public int hands() {
        return roles.size();
    }

    /** How many foes it takes hold of. */
    public int targets() {
        return targets;
    }
}
