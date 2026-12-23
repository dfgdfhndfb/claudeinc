package com.example.bubblegun;

import com.example.bubblegun.block.FoamBlock;
import com.example.bubblegun.block.HardenedBubbleBlock;
import com.example.bubblegun.block.SoapPuddleBlock;
import net.minecraft.block.Block;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.block.enums.NoteBlockInstrument;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

import java.util.List;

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

    /** Squelchy foam underfoot. */
    private static final BlockSoundGroup FOAM_SOUNDS = new BlockSoundGroup(0.9f, 1.15f, ModSounds.PUDDLE_BREAK,
            ModSounds.PUDDLE_STEP, ModSounds.SOAP_SPLASH, ModSounds.PUDDLE_STEP, ModSounds.PUDDLE_STEP);

    /**
     * Stone glazed with a film of set soap and full of trapped bubbles: what rock turns into where an ultimate's
     * blast lands.
     */
    public static final Block BUBBLE_STONE = register("bubble_stone", new Block(AbstractBlock.Settings.create()
            .mapColor(MapColor.LIGHT_BLUE_GRAY)
            .instrument(NoteBlockInstrument.BASEDRUM)
            .requiresTool()
            .strength(1.2f, 4.0f)
            .sounds(BlockSoundGroup.CALCITE)));

    /** Earth under a crust of set foam: what soil, sand and gravel turn into. Soft to land on. */
    public static final Block FOAMY_GROUND = register("foamy_ground", new FoamBlock(AbstractBlock.Settings.create()
            .mapColor(MapColor.WHITE)
            .strength(0.6f)
            .sounds(FOAM_SOUNDS)));

    /** Set soap film, see-through and rainbow-sheened: shards and linings of a burst giant bubble. */
    public static final Block HARDENED_BUBBLE = register("hardened_bubble", new HardenedBubbleBlock(
            AbstractBlock.Settings.create()
                    .mapColor(MapColor.CYAN)
                    .strength(0.5f)
                    .sounds(BlockSoundGroup.GLASS)
                    .nonOpaque()
                    .luminance(state -> 4)
                    .allowsSpawning((state, world, pos, type) -> false)
                    .solidBlock((state, world, pos) -> false)
                    .suffocates((state, world, pos) -> false)
                    .blockVision((state, world, pos) -> false)));

    /** Foam shimmering through every colour and glowing softly; soft to land on. */
    public static final Block RAINBOW_FOAM = register("rainbow_foam", new FoamBlock(AbstractBlock.Settings.create()
            .mapColor(MapColor.PINK)
            .strength(0.5f)
            .luminance(state -> 9)
            .emissiveLighting((state, world, pos) -> true)
            .sounds(FOAM_SOUNDS)));

    /** Wet, glossy soap: as slippery as ice. */
    public static final Block WET_SOAP = register("wet_soap", new HardenedBubbleBlock(AbstractBlock.Settings.create()
            .mapColor(MapColor.PALE_PURPLE)
            .strength(0.5f)
            .slipperiness(0.98f)
            .sounds(FOAM_SOUNDS)
            .nonOpaque()
            .allowsSpawning((state, world, pos, type) -> false)
            .solidBlock((state, world, pos) -> false)
            .suffocates((state, world, pos) -> false)
            .blockVision((state, world, pos) -> false)));

    /*
     * Legacy soapy terrain blocks. Their blockstates, models, textures and loot tables are still shipped with
     * the full mod; registering them is also required to load worlds which already contain these block IDs.
     */
    public static final Block SOAPY_DIRT = registerSoapy("soapy_dirt");
    public static final Block SOAPY_STONE = registerSoapy("soapy_stone");
    public static final Block SOAPY_COBBLESTONE = registerSoapy("soapy_cobblestone");
    public static final Block SOAPY_SAND = registerSoapy("soapy_sand");
    public static final Block SOAPY_RED_SAND = registerSoapy("soapy_red_sand");
    public static final Block SOAPY_SANDSTONE = registerSoapy("soapy_sandstone");
    public static final Block SOAPY_CLAY = registerSoapy("soapy_clay");
    public static final Block SOAPY_DEEPSLATE = registerSoapy("soapy_deepslate");
    public static final Block SOAPY_GRAVEL = registerSoapy("soapy_gravel");

    /** The bubble blocks the ultimates leave behind, in the creative tab's order. */
    public static final List<Block> BUBBLE_TERRAIN = List.of(BUBBLE_STONE, FOAMY_GROUND, HARDENED_BUBBLE,
            RAINBOW_FOAM, WET_SOAP, SOAPY_DIRT, SOAPY_STONE, SOAPY_COBBLESTONE, SOAPY_SAND, SOAPY_RED_SAND,
            SOAPY_SANDSTONE, SOAPY_CLAY, SOAPY_DEEPSLATE, SOAPY_GRAVEL);

    private ModBlocks() {
    }

    /** Registers a block and its item under {@code bubblegun:<id>}. */
    private static Block register(String id, Block block) {
        Identifier name = Identifier.of(BubbleGunMod.MOD_ID, id);
        Registry.register(Registries.BLOCK, name, block);
        Registry.register(Registries.ITEM, name, new BlockItem(block, new Item.Settings()));
        return block;
    }

    /** Registers a legacy soap-coated terrain block while retaining its shipped model and loot table. */
    private static Block registerSoapy(String id) {
        return register(id, new Block(AbstractBlock.Settings.create()
                .mapColor(MapColor.LIGHT_BLUE)
                .strength(0.8f, 3.0f)
                .sounds(BlockSoundGroup.GRAVEL)));
    }

    /**
     * Forces class loading so that the static fields above are registered
     * at a well-defined point of mod initialization.
     */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered block {} and {} bubble blocks", SOAP_PUDDLE_ID, BUBBLE_TERRAIN.size());
    }
}
