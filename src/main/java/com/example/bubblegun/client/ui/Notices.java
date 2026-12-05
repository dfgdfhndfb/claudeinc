package com.example.bubblegun.client.ui;

import com.example.bubblegun.accessory.AccessoryRarity;
import com.example.bubblegun.visual.NoticePayload;
import com.example.bubblegun.visual.RarityVisuals;
import com.example.bubblegun.visual.VisualPalette;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/** Shows the mod's notice cards ({@link BubbleToast}): those the server sends and those the client raises. */
@Environment(EnvType.CLIENT)
public final class Notices {

    private Notices() {
    }

    /** Listens for notices from the server. Call once from the client entrypoint. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(NoticePayload.ID,
                (payload, context) -> show(payload.kind(), payload.icon(), payload.title(), payload.detail()));
    }

    /** Shows a notice of the given kind. */
    public static void show(NoticePayload.Kind kind, ItemStack icon, Text title, Text detail) {
        switch (kind) {
            case MASTERY -> add(new BubbleToast(icon, title, detail, VisualPalette.DIVINE_GOLD, false));
            case TREASURE -> {
                AccessoryRarity rarity = RarityVisuals.of(icon);
                int color = rarity == AccessoryRarity.MYTHIC ? 0xF2E6FA : rarity.color() & 0xFFFFFF;
                add(new BubbleToast(icon, title, detail, color, true));
            }
        }
    }

    /** Shows a card the client itself raised. */
    public static void add(BubbleToast toast) {
        MinecraftClient.getInstance().getToastManager().add(toast);
    }
}
