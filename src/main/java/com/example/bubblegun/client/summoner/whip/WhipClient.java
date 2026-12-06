package com.example.bubblegun.client.summoner.whip;

import com.example.bubblegun.client.slash.WhipLashes;
import com.example.bubblegun.client.warrior.WarriorWeaponRenderer;
import com.example.bubblegun.summoner.whip.SummonerWhips;
import com.example.bubblegun.summoner.whip.WhipItem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;

/**
 * Client side of the summoner's whips: how each one looks (its handle, its coiled icon and its lash), the lashes
 * themselves, the marks over marked creatures and the orders shown round summoners and their minions.
 */
@Environment(EnvType.CLIENT)
public final class WhipClient {

    private WhipClient() {
    }

    /** Registers everything. Call once from the client entrypoint, after the warrior weapons' client. */
    public static void register() {
        // The Bubble Tamer: a 17 pixel handle; the lash leaves its tip 13 pixels out and reaches 3.2 blocks on.
        lashed(SummonerWhips.BUBBLE_TAMER, new WarriorWeaponRenderer.Look("bubble_tamer", 13.0f, -3.5f, 0.85f, 4.5f),
                new WarriorWeaponRenderer.Look("bubble_tamer_icon", 13.5f, -3.5f, 0.78f, 4.75f),
                new WhipLashes.Style("bubble_tamer", 3.2f, 13.0f, 1.3f, 0.6f, 0x6ED8FF, 0xD8F6FF));
        WhipLashes.register();
        MarkRenderer.register();
        OrdersRenderer.register();
    }

    private static void lashed(WhipItem whip, WarriorWeaponRenderer.Look handle, WarriorWeaponRenderer.Look icon,
                               WhipLashes.Style lash) {
        BuiltinItemRendererRegistry.INSTANCE.register(whip, new WarriorWeaponRenderer(handle).lashed(icon, lash));
    }
}
