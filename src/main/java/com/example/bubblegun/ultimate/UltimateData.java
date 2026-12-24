package com.example.bubblegun.ultimate;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What a player has of the ultimates, saved with the player (it survives leaving, restarts, death and respawn):
 * which one they chose, until when it is cooling down, and which of the expansion's sealed ultimates they have
 * unsealed. Saves from before the expansion read as having unsealed none.
 *
 * @param choice   the chosen ultimate's id, or "" if they have not chosen yet
 * @param readyAt  the server's tick count (the overworld's time) from which it may be used again
 * @param cooldown how long that cooldown is in all, ticks (for the client's indicator)
 * @param unsealed the ids of the expansion's ultimates whose sigils they broke
 */
public record UltimateData(String choice, long readyAt, int cooldown, List<String> unsealed) {

    /** Nothing chosen, nothing cooling down, nothing unsealed. */
    public static final UltimateData NONE = new UltimateData("", 0L, 0, List.of());

    public static final Codec<UltimateData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("choice", "").forGetter(UltimateData::choice),
            Codec.LONG.optionalFieldOf("ready_at", 0L).forGetter(UltimateData::readyAt),
            Codec.INT.optionalFieldOf("cooldown", 0).forGetter(UltimateData::cooldown),
            Codec.STRING.listOf().optionalFieldOf("unsealed", List.of()).forGetter(UltimateData::unsealed)
    ).apply(instance, UltimateData::new));

    public static final AttachmentType<UltimateData> ATTACHMENT = AttachmentRegistry.<UltimateData>builder()
            .persistent(CODEC)
            .copyOnDeath()
            .initializer(() -> NONE)
            .buildAndRegister(Identifier.of(BubbleGunMod.MOD_ID, "ultimate"));

    /** Keeps the record sensible. */
    public UltimateData {
        choice = choice == null ? "" : choice;
        cooldown = Math.max(0, cooldown);
        unsealed = unsealed == null ? List.of() : List.copyOf(unsealed);
    }

    /** A record of a choice and a cooldown, nothing unsealed. */
    public UltimateData(String choice, long readyAt, int cooldown) {
        this(choice, readyAt, cooldown, List.of());
    }

    /** Whether they may choose this ultimate: the first two always, the expansion's once unsealed. */
    public boolean available(UltimateKind kind) {
        return !kind.expansion() || unsealed.contains(kind.id());
    }

    /** With an expansion ultimate unsealed (unchanged if it already was, or needs no unsealing). */
    public UltimateData unseal(UltimateKind kind) {
        if (available(kind)) {
            return this;
        }
        List<String> more = new ArrayList<>(unsealed);
        more.add(kind.id());
        return new UltimateData(choice, readyAt, cooldown, more);
    }

    /** The ultimates they may choose, as a mask of {@link UltimateKind#bit()}. */
    public int availableMask() {
        int mask = 0;
        for (UltimateKind kind : UltimateKind.values()) {
            if (available(kind)) {
                mask |= kind.bit();
            }
        }
        return mask;
    }

    /** With the cooldown ended (the choice and what is unsealed are kept). */
    public UltimateData ready() {
        return new UltimateData(choice, 0L, 0, unsealed);
    }

    /** The chosen ultimate, or null. */
    @Nullable
    public UltimateKind kind() {
        return UltimateKind.byId(choice);
    }

    /** With another choice. */
    public UltimateData choose(UltimateKind kind) {
        return new UltimateData(kind.id(), readyAt, cooldown, unsealed);
    }

    /** Cooling down for {@code ticks} from {@code now}. */
    public UltimateData coolDown(long now, int ticks) {
        return new UltimateData(choice, now + Math.max(0, ticks), Math.max(0, ticks), unsealed);
    }

    /** Ticks left until it is ready again, 0 if it is. */
    public long left(long now) {
        return Math.max(0L, readyAt - now);
    }

    /** A player's record. */
    public static UltimateData of(PlayerEntity player) {
        UltimateData data = player.getAttached(ATTACHMENT);
        return data == null ? NONE : data;
    }

    /** Stores a player's record. */
    public static void set(PlayerEntity player, UltimateData data) {
        player.setAttached(ATTACHMENT, data);
    }

    /** Registers the attachment (through class loading). Call once during mod initialization. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered ultimate player data {}", ATTACHMENT.identifier());
    }
}
