package com.example.bubblegun.block;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.MapColor;
import net.minecraft.block.enums.NoteBlockInstrument;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The soaked versions of natural blocks: soapy sand, soapy stone and the rest. They line the crater a Divine
 * Tidebreaker spear blows in the ground ({@link #soapyFor} picks the one for a block), keep the hardness, tool and
 * sounds of the block they were, and are slippery with soap. Each is drawn as the vanilla block under a translucent
 * soap film ({@code bubblegun:block/soapy_overlay_<material>}).
 */
public final class SoapyBlocks {

    /** Slipperiness of soaked loose ground (vanilla blocks are 0.6, ice 0.98). */
    private static final float LOOSE_SLIPPERINESS = 0.72f;
    /** Slipperiness of soaked rock, whose glaze is smoother. */
    private static final float ROCK_SLIPPERINESS = 0.8f;

    /** What a soapy block was before it was soaked. */
    public enum Material {
        DIRT("dirt", MapColor.DIRT_BROWN, 0.5f, 0.5f, false, BlockSoundGroup.MUD),
        SAND("sand", MapColor.PALE_YELLOW, 0.5f, 0.5f, false, BlockSoundGroup.SAND),
        RED_SAND("red_sand", MapColor.ORANGE, 0.5f, 0.5f, false, BlockSoundGroup.SAND),
        GRAVEL("gravel", MapColor.STONE_GRAY, 0.6f, 0.6f, false, BlockSoundGroup.GRAVEL),
        CLAY("clay", MapColor.LIGHT_BLUE_GRAY, 0.6f, 0.6f, false, BlockSoundGroup.MUD),
        STONE("stone", MapColor.STONE_GRAY, 1.5f, 6.0f, true, BlockSoundGroup.STONE),
        COBBLESTONE("cobblestone", MapColor.STONE_GRAY, 2.0f, 6.0f, true, BlockSoundGroup.STONE),
        DEEPSLATE("deepslate", MapColor.DEEPSLATE_GRAY, 3.0f, 6.0f, true, BlockSoundGroup.DEEPSLATE),
        SANDSTONE("sandstone", MapColor.PALE_YELLOW, 0.8f, 0.8f, true, BlockSoundGroup.STONE);

        private final String name;
        private final MapColor color;
        private final float hardness;
        private final float resistance;
        private final boolean rock;
        private final BlockSoundGroup sounds;

        Material(String name, MapColor color, float hardness, float resistance, boolean rock,
                 BlockSoundGroup sounds) {
            this.name = name;
            this.color = color;
            this.hardness = hardness;
            this.resistance = resistance;
            this.rock = rock;
            this.sounds = sounds;
        }

        /** The block's id, {@code soapy_<material>}. */
        public String id() {
            return "soapy_" + name;
        }

        /** The material's name, as in the vanilla block it was ({@code sand}, {@code red_sand}...). */
        public String materialName() {
            return name;
        }

        /** Whether it is rock (mined with a pickaxe, which it needs) rather than loose ground (a shovel). */
        public boolean rock() {
            return rock;
        }

        private AbstractBlock.Settings settings() {
            AbstractBlock.Settings settings = AbstractBlock.Settings.create()
                    .mapColor(color)
                    .strength(hardness, resistance)
                    .slipperiness(rock ? ROCK_SLIPPERINESS : LOOSE_SLIPPERINESS)
                    .sounds(sounds);
            if (rock) {
                settings.instrument(NoteBlockInstrument.BASEDRUM).requiresTool();
            }
            return settings;
        }
    }

    private static final Map<Material, Block> BLOCKS = register();

    /** Every soapy block, in the creative tab's order. */
    public static final List<Block> ALL = List.copyOf(BLOCKS.values());

    private SoapyBlocks() {
    }

    /** The soapy block of a material. */
    public static Block of(Material material) {
        return BLOCKS.get(material);
    }

    /** The soapy blocks by material (read-only). */
    public static Map<Material, Block> byMaterial() {
        return Collections.unmodifiableMap(BLOCKS);
    }

    /**
     * The soaked version of a block: the soapy block of its material, the block itself if it is soapy already, or
     * null if it has no soapy version (the caller then decides: other terrain turns into the ultimates' bubble
     * blocks).
     */
    @Nullable
    public static BlockState soapyFor(BlockState state) {
        Material material = materialOf(state);
        return material == null ? null : of(material).getDefaultState();
    }

    @Nullable
    private static Material materialOf(BlockState state) {
        for (Map.Entry<Material, Block> entry : BLOCKS.entrySet()) {
            if (state.isOf(entry.getValue())) {
                return entry.getKey();
            }
        }
        if (state.isOf(Blocks.RED_SAND)) {
            return Material.RED_SAND;
        }
        if (state.isIn(BlockTags.SAND)) {
            return Material.SAND;
        }
        if (state.isOf(Blocks.GRAVEL) || state.isOf(Blocks.SUSPICIOUS_GRAVEL)) {
            return Material.GRAVEL;
        }
        if (state.isOf(Blocks.CLAY)) {
            return Material.CLAY;
        }
        if (state.isIn(BlockTags.DIRT) || state.isOf(Blocks.PACKED_MUD) || state.isOf(Blocks.FARMLAND)
                || state.isOf(Blocks.DIRT_PATH)) {
            return Material.DIRT;
        }
        if (state.isOf(Blocks.SANDSTONE) || state.isOf(Blocks.RED_SANDSTONE) || state.isOf(Blocks.CUT_SANDSTONE)
                || state.isOf(Blocks.SMOOTH_SANDSTONE)) {
            return Material.SANDSTONE;
        }
        if (state.isOf(Blocks.COBBLESTONE) || state.isOf(Blocks.MOSSY_COBBLESTONE)) {
            return Material.COBBLESTONE;
        }
        if (state.isOf(Blocks.DEEPSLATE) || state.isOf(Blocks.COBBLED_DEEPSLATE)) {
            return Material.DEEPSLATE;
        }
        if (state.isIn(BlockTags.BASE_STONE_OVERWORLD) || state.isOf(Blocks.CALCITE)
                || state.isOf(Blocks.DRIPSTONE_BLOCK) || state.isOf(Blocks.SMOOTH_STONE)) {
            return Material.STONE;
        }
        return null;
    }

    private static Map<Material, Block> register() {
        Map<Material, Block> blocks = new EnumMap<>(Material.class);
        for (Material material : Material.values()) {
            Identifier id = Identifier.of(BubbleGunMod.MOD_ID, material.id());
            Block block = Registry.register(Registries.BLOCK, id, new SoapyBlock(material.settings()));
            Registry.register(Registries.ITEM, id, new BlockItem(block, new Item.Settings()));
            blocks.put(material, block);
        }
        return blocks;
    }

    /** Registers the blocks (via class loading). Call with the other blocks. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered {} soapy blocks", ALL.size());
    }
}
