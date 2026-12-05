package com.example.bubblegun;

import com.example.bubblegun.block.SoapPuddleBlock;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

/**
 * Registry of the blocks added by the mod.
 */
public final class ModBlocks {

    private static final String SOAP_PUDDLE_ID = "soap_puddle";

    /** Sounds of soap underfoot: squelching steps, a splash when wiped away. */
    private static final BlockSoundGroup SOAP_SOUNDS = new BlockSoundGroup(0.8f, 1.0f, ModSounds.PUDDLE_BREAK,
            ModSounds.PUDDLE_STEP, ModSounds.SOAP_SPLASH, ModSounds.PUDDLE_STEP, ModSounds.PUDDLE_STEP);

    /**
     * A thin film of soap solution left on floors and walls by big pops and grenade explosions.
     * It cannot be walked into or targeted, drops nothing and dries out on its own.
     */
    public static final SoapPuddleBlock SOAP_PUDDLE = Registry.register(
            Registries.BLOCK,
            Identifier.of(BubbleGunMod.MOD_ID, SOAP_PUDDLE_ID),
            new SoapPuddleBlock(AbstractBlock.Settings.create()
                    .mapColor(MapColor.LIGHT_BLUE)
                    .noCollision()
                    .nonOpaque()
                    .replaceable()
                    .breakInstantly()
                    .dropsNothing()
                    .sounds(SOAP_SOUNDS)
                    .pistonBehavior(PistonBehavior.DESTROY)));

    private ModBlocks() {
    }

    /**
     * Forces class loading so that the static fields above are registered
     * at a well-defined point of mod initialization.
     */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered block {}", SOAP_PUDDLE_ID);
    }
}
