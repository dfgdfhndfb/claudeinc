package com.example.bubblegun.client.ui;

import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;

/** The little sounds of the mod's windows and HUD, heard only by this player (switched off with {@code uiSounds}). */
@Environment(EnvType.CLIENT)
public final class UiSounds {

    private static final float VOLUME = 0.6f;

    private UiSounds() {
    }

    /** Plays a UI sound at the given pitch. */
    public static void play(SoundEvent sound, float pitch) {
        if (VisualConfig.get().uiSounds()) {
            MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(sound, pitch, VOLUME));
        }
    }
}
