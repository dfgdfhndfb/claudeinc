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

/**
 * What a player has of the ultimates, saved with the player (it survives leaving, restarts, death and respawn):
 * which one they chose and until when it is cooling down.
 *
 * @param choice  the chosen ultimate's id, or "" if they have not chosen yet
 * @param readyAt the server's tick count (the overworld's time) from which it may be used again
 * @param cooldown how long that cooldown is in all, ticks (for the client's indicator)
 */
public record UltimateData(String choice, long readyAt, int cooldown) {

    /** Nothing chosen, nothing cooling down. */
    public static final UltimateData NONE = new UltimateData("", 0L, 0);

    public static final Codec<UltimateData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("choice", "").forGetter(UltimateData::choice),
            Codec.LONG.optionalFieldOf("ready_at", 0L).forGetter(UltimateData::readyAt),
            Codec.INT.optionalFieldOf("cooldown", 0).forGetter(UltimateData::cooldown)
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
    }

    /** The chosen ultimate, or null. */
    @Nullable
    public UltimateKind kind() {
        return UltimateKind.byId(choice);
    }

    /** With another choice. */
    public UltimateData choose(UltimateKind kind) {
        return new UltimateData(kind.id(), readyAt, cooldown);
    }

    /** Cooling down for {@code ticks} from {@code now}. */
    public UltimateData coolDown(long now, int ticks) {
        return new UltimateData(choice, now + Math.max(0, ticks), Math.max(0, ticks));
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
