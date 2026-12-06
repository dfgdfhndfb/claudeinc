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
        // The later whips reach further: each lash is about 1.6 blocks shorter than its crack's reach, the distance
        // from the eyes to the hand.
        lashed(SummonerWhips.SERPENT_LASH, look("serpent_lash", 13.0f, -3.5f),
                icon("serpent_lash", 0.78f, 4.75f),
                new WhipLashes.Style("serpent_lash", 3.5f, 13.0f, 1.4f, 0.6f, 0x2FC9A4, 0xE8C050));
        lashed(SummonerWhips.JELLYFISH_TENDRIL, look("jellyfish_tendril", 13.0f, -2.0f),
                icon("jellyfish_tendril", 0.78f, 4.75f),
                new WhipLashes.Style("jellyfish_tendril", 3.5f, 13.0f, 1.4f, 0.5f, 0x9C7CFF, 0x6ED8FF));
        lashed(SummonerWhips.RAINBOW_CATASTROPHE, look("rainbow_catastrophe", 13.0f, -2.0f),
                icon("rainbow_catastrophe", 0.78f, 4.75f),
                new WhipLashes.Style("rainbow_catastrophe", 3.9f, 13.0f, 1.4f, 0.6f, 0xFF7AD9, 0x7AE8FF));
        lashed(SummonerWhips.ABYSSAL_CHAINWHIP, look("abyssal_chainwhip", 14.0f, -2.5f),
                icon("abyssal_chainwhip", 0.72f, 5.0f),
                new WhipLashes.Style("abyssal_chainwhip", 3.9f, 14.0f, 2.0f, 1.2f, 0xA060E8, 0xC8CCD8));
        lashed(SummonerWhips.DRAGONHEART_WHIP, look("dragonheart_whip", 13.0f, -2.0f),
                icon("dragonheart_whip", 0.78f, 4.75f),
                new WhipLashes.Style("dragonheart_whip", 4.4f, 13.0f, 1.6f, 0.7f, 0xFF6A2A, 0xFFD45A));
        lashed(SummonerWhips.CELESTIAL_RIBBON, look("celestial_ribbon", 13.0f, -2.5f),
                icon("celestial_ribbon", 0.78f, 4.75f),
                new WhipLashes.Style("celestial_ribbon", 4.4f, 13.0f, 1.7f, 0.8f, 0xA8E4FF, 0xFFE7A0));
        // The hydra's lash ends in three heads, fanned out.
        lashed(SummonerWhips.BUBBLE_HYDRA, look("bubble_hydra", 13.0f, -2.0f),
                icon("bubble_hydra", 0.78f, 4.75f),
                new WhipLashes.Style("bubble_hydra", 3.9f, 13.0f, 1.6f, 0.9f, 0x46EBA0, 0x7AE8FF, 3, 0));
        lashed(SummonerWhips.WORLD_EATER_TENDRIL, look("world_eater_tendril", 14.0f, -3.0f),
                icon("world_eater_tendril", 0.72f, 5.0f),
                new WhipLashes.Style("world_eater_tendril", 4.9f, 14.0f, 2.6f, 1.0f, 0x2EC4C4, 0x8AF0E8));
        lashed(SummonerWhips.DIVINE_SOAPWHIP, look("divine_soapwhip", 13.0f, -2.5f),
                icon("divine_soapwhip", 0.78f, 4.75f),
                new WhipLashes.Style("divine_soapwhip", 4.4f, 13.0f, 1.5f, 0.7f, 0xFFE7A0, 0xFFFFFF));
        lashed(SummonerWhips.CHRONO_LASH, look("chrono_lash", 13.0f, -2.5f),
                icon("chrono_lash", 0.78f, 4.75f),
                new WhipLashes.Style("chrono_lash", 4.4f, 13.0f, 1.5f, 0.7f, 0xF0C060, 0x6A8CFF));
        // The Sovereign's handle is longer, and three bubble crystals float round it.
        lashed(SummonerWhips.BUBBLE_SOVEREIGN, look("bubble_sovereign", 15.0f, -3.5f),
                icon("bubble_sovereign", 0.68f, 5.5f),
                new WhipLashes.Style("bubble_sovereign", 4.9f, 15.0f, 1.8f, 0.8f, 0xFFD45A, 0xFF7AD9, 1, 3));
        // The artefacts: held models, no lash. The conductor's rings circle its head; the crown floats and turns.
        BuiltinItemRendererRegistry.INSTANCE.register(SummonerWhips.MARIONETTE_STRINGS,
                new WarriorWeaponRenderer(new WarriorWeaponRenderer.Look("marionette_strings", 9.0f, -1.5f, 0.9f,
                        3.5f)));
        BuiltinItemRendererRegistry.INSTANCE.register(SummonerWhips.BUBBLE_BELL,
                new WarriorWeaponRenderer(new WarriorWeaponRenderer.Look("bubble_bell", 11.0f, -10.0f, 0.8f, 4.5f)));
        BuiltinItemRendererRegistry.INSTANCE.register(SummonerWhips.ABYSSAL_CONDUCTOR,
                new WarriorWeaponRenderer(new WarriorWeaponRenderer.Look("abyssal_conductor", 21.0f, -20.0f, 0.5f,
                        9.0f)).orbiting("abyssal_conductor_ring", 3, 4.0f, -19.5f));
        BuiltinItemRendererRegistry.INSTANCE.register(SummonerWhips.ETERNAL_BUBBLE_CROWN,
                new WarriorWeaponRenderer(new WarriorWeaponRenderer.Look("eternal_bubble_crown", 11.0f, -2.0f, 0.8f,
                        5.0f)).floating(1.2f, 0.04f));
        WhipLashes.register();
        ArtifactVisuals.register();
        MarkRenderer.register();
        OrdersRenderer.register();
    }

    /** The look of a whip's handle in hand: {@code tipZ} where the lash leaves it, {@code coreZ} its pommel core. */
    private static WarriorWeaponRenderer.Look look(String id, float tipZ, float coreZ) {
        return new WarriorWeaponRenderer.Look(id, tipZ, coreZ, 0.85f, 4.5f);
    }

    /** The look of a whip coiled up, for the inventory and the ground. */
    private static WarriorWeaponRenderer.Look icon(String id, float guiScale, float centerZ) {
        return new WarriorWeaponRenderer.Look(id + "_icon", 13.5f, -3.5f, guiScale, centerZ);
    }

    private static void lashed(WhipItem whip, WarriorWeaponRenderer.Look handle, WarriorWeaponRenderer.Look icon,
                               WhipLashes.Style lash) {
        BuiltinItemRendererRegistry.INSTANCE.register(whip, new WarriorWeaponRenderer(handle).lashed(icon, lash));
    }
}
