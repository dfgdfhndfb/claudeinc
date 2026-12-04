package com.example.bubblegun.accessory;

import com.example.bubblegun.BubbleGunMod;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.util.Rarity;
import net.minecraft.util.StringIdentifiable;

/**
 * Rarity of an accessory, which colours its frame in the bag. Accessories set it with the
 * {@code bubblegun:accessory_rarity} component; without it the vanilla item rarity is used.
 */
public enum AccessoryRarity implements StringIdentifiable {
    COMMON("common", 0xFF9AA3AE),
    UNCOMMON("uncommon", 0xFF6EE07A),
    RARE("rare", 0xFF5AA8FF),
    EPIC("epic", 0xFFBCA8FF),
    LEGENDARY("legendary", 0xFFFFC94A),
    /** Shimmers through the rainbow; its colour here is only the base. */
    MYTHIC("mythic", 0xFFF4B5E8);

    public static final Codec<AccessoryRarity> CODEC = StringIdentifiable.createCodec(AccessoryRarity::values);
    public static final PacketCodec<ByteBuf, AccessoryRarity> PACKET_CODEC =
            PacketCodecs.indexed(index -> values()[Math.floorMod(index, values().length)], AccessoryRarity::ordinal);

    private final String id;
    private final int color;

    AccessoryRarity(String id, int color) {
        this.id = id;
        this.color = color;
    }

    @Override
    public String asString() {
        return id;
    }

    /** Frame colour as opaque ARGB. */
    public int color() {
        return color;
    }

    /** Translation key of the rarity's name. */
    public String translationKey() {
        return "accessory_rarity." + BubbleGunMod.MOD_ID + "." + id;
    }

    /** Whether the frame glows and sparkles. */
    public boolean glows() {
        return this == LEGENDARY || this == MYTHIC;
    }

    /** The rarity of a stack: its own component, or the closest match of its vanilla rarity. */
    public static AccessoryRarity of(ItemStack stack) {
        AccessoryRarity own = stack.get(ModAccessories.ACCESSORY_RARITY);
        if (own != null) {
            return own;
        }
        Rarity vanilla = stack.getOrDefault(DataComponentTypes.RARITY, Rarity.COMMON);
        return switch (vanilla) {
            case COMMON -> COMMON;
            case UNCOMMON -> UNCOMMON;
            case RARE -> RARE;
            case EPIC -> EPIC;
        };
    }
}
