package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.armor.SummonerArmorTier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

/**
 * 3D inlays of the summoner armour: dozens of small pieces of each set's crafting material sticking out of the
 * armour everywhere, at random spots, sizes and angles (slime drops, amethyst crystals, prismarine shards,
 * diamonds, echo spikes).
 *
 * <p>Each {@link Surface} is the outside of one armour box on one body part; its gems are scattered over the
 * box faces, each pointing out of its face with a random tilt. The scatter uses a fixed seed per set and surface,
 * so every piece always looks the same. Coordinates are model pixels of the biped model. All boxes use the
 * top-left of the set's inlay texture, which is painted as gem shading by {@code tools/generate_armor_assets.py}.
 */
@Environment(EnvType.CLIENT)
public final class ArmorInlayModel {

    public static final int TEXTURE_WIDTH = 32;
    public static final int TEXTURE_HEIGHT = 16;

    /** Random tilt of a gem away from its face's outward direction, in radians either way. */
    private static final float MAX_TILT = 0.6f;
    /** Gem size factor range: tiny chips to small pieces. */
    private static final float MIN_GEM_SCALE = 0.45f;
    private static final float GEM_SCALE_JITTER = 0.6f;

    /** Faces of a box a gem can sit on. */
    private enum Face {
        FRONT, BACK, LEFT, RIGHT, TOP
    }

    /**
     * The armour surfaces gems are scattered on: a box in its body part's frame (already grown by the armour's
     * thickness), the faces to use, and how many gems.
     */
    public enum Surface {
        CHEST("chest", -5.0f, -1.0f, -3.0f, 5.0f, 12.0f, 3.0f, 18,
                Face.FRONT, Face.BACK, Face.LEFT, Face.RIGHT, Face.TOP),
        RIGHT_ARM("right_arm", -4.0f, -3.0f, -3.0f, 2.0f, 10.0f, 3.0f, 10, Face.FRONT, Face.BACK, Face.LEFT, Face.TOP),
        LEFT_ARM("left_arm", -2.0f, -3.0f, -3.0f, 4.0f, 10.0f, 3.0f, 10, Face.FRONT, Face.BACK, Face.RIGHT, Face.TOP),
        BELT("belt", -4.5f, 9.0f, -2.5f, 4.5f, 12.0f, 2.5f, 6, Face.FRONT, Face.BACK, Face.LEFT, Face.RIGHT),
        RIGHT_THIGH("right_thigh", -2.5f, 0.0f, -2.5f, 2.5f, 8.0f, 2.5f, 7, Face.FRONT, Face.BACK, Face.LEFT),
        LEFT_THIGH("left_thigh", -2.5f, 0.0f, -2.5f, 2.5f, 8.0f, 2.5f, 7, Face.FRONT, Face.BACK, Face.RIGHT),
        RIGHT_BOOT("right_boot", -3.0f, 8.0f, -3.0f, 3.0f, 13.0f, 3.0f, 6, Face.FRONT, Face.BACK, Face.LEFT),
        LEFT_BOOT("left_boot", -3.0f, 8.0f, -3.0f, 3.0f, 13.0f, 3.0f, 6, Face.FRONT, Face.BACK, Face.RIGHT),
        HAT_BAND("hat_band", -4.6f, -9.0f, -4.6f, 4.6f, -7.0f, 4.6f, 8, Face.FRONT, Face.BACK, Face.LEFT, Face.RIGHT);

        private final String name;
        private final float minX;
        private final float minY;
        private final float minZ;
        private final float maxX;
        private final float maxY;
        private final float maxZ;
        private final int gems;
        private final Face[] faces;

        Surface(String name, float minX, float minY, float minZ, float maxX, float maxY, float maxZ, int gems,
                Face... faces) {
            this.name = name;
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
            this.gems = gems;
            this.faces = faces;
        }
    }

    private static final Map<SummonerArmorTier, EntityModelLayer> LAYERS = new EnumMap<>(SummonerArmorTier.class);

    static {
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            LAYERS.put(tier, new EntityModelLayer(
                    Identifier.of(BubbleGunMod.MOD_ID, "armor_inlay_" + tier.id()), "main"));
        }
    }

    private ArmorInlayModel() {
    }

    /** Model layer of one set's inlays. */
    public static EntityModelLayer layer(SummonerArmorTier tier) {
        return LAYERS.get(tier);
    }

    /** The inlays of one set: every surface covered with the set's own gem shape. */
    public static TexturedModelData getTexturedModelData(SummonerArmorTier tier) {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();
        for (Surface surface : Surface.values()) {
            ModelPartData group = root.addChild(surface.name, ModelPartBuilder.create(), ModelTransform.NONE);
            Random random = new Random(31L * tier.ordinal() + surface.ordinal());
            for (int i = 0; i < surface.gems; i++) {
                scatterGem(group, "gem_" + i, tier, surface, random);
            }
        }
        return TexturedModelData.of(data, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    /** Puts one gem at a random spot of a random face of the surface, pointing out of it with a random tilt. */
    private static void scatterGem(ModelPartData group, String name, SummonerArmorTier tier, Surface surface,
                                   Random random) {
        Face face = surface.faces[random.nextInt(surface.faces.length)];
        float x = lerp(random, surface.minX, surface.maxX);
        float y = lerp(random, surface.minY, surface.maxY);
        float z = lerp(random, surface.minZ, surface.maxZ);
        // Gems are built pointing along -z; these turns point -z out of the face.
        float pitch = 0.0f;
        float yaw = 0.0f;
        switch (face) {
            case FRONT -> z = surface.minZ;
            case BACK -> {
                z = surface.maxZ;
                yaw = MathHelper.PI;
            }
            case LEFT -> {
                x = surface.minX;
                yaw = MathHelper.HALF_PI;
            }
            case RIGHT -> {
                x = surface.maxX;
                yaw = -MathHelper.HALF_PI;
            }
            case TOP -> {
                y = surface.minY;
                pitch = -MathHelper.HALF_PI;
            }
            default -> throw new IllegalStateException("unknown face " + face);
        }
        pitch += (random.nextFloat() * 2 - 1) * MAX_TILT;
        yaw += (random.nextFloat() * 2 - 1) * MAX_TILT;
        float roll = random.nextFloat() * MathHelper.TAU;
        float scale = MIN_GEM_SCALE + random.nextFloat() * GEM_SCALE_JITTER;
        group.addChild(name, gemShape(tier, scale, random), ModelTransform.of(x, y, z, pitch, yaw, roll));
    }

    /** One gem of the set's material, sticking out along -z from its base at the origin. */
    private static ModelPartBuilder gemShape(SummonerArmorTier tier, float scale, Random random) {
        ModelPartBuilder builder = ModelPartBuilder.create().uv(0, 0);
        return switch (tier) {
            // A round-ish slime drop.
            case FOAM -> box(builder, 1.8f * scale, 1.8f * scale, 1.4f * scale);
            // A thin amethyst prism of random length.
            case JELLY -> box(builder, 0.8f * scale, 0.8f * scale, (1.6f + random.nextFloat() * 1.6f) * scale);
            // A flat pointed prismarine plate.
            case PEARL -> box(builder, 1.6f * scale, 0.5f * scale, (1.4f + random.nextFloat()) * scale);
            // A chunky diamond chip (the random roll turns it into a rhombus).
            case RAINBOW -> box(builder, 1.5f * scale, 1.5f * scale, 1.0f * scale);
            // A long thin echo spike.
            case BUBBLE_KING -> box(builder, 0.7f * scale, 0.7f * scale, (1.8f + random.nextFloat() * 1.8f) * scale);
        };
    }

    private static ModelPartBuilder box(ModelPartBuilder builder, float width, float height, float length) {
        return builder.cuboid(-width / 2, -height / 2, -length, width, height, length);
    }

    private static float lerp(Random random, float min, float max) {
        return min + random.nextFloat() * (max - min);
    }

    /** The group of a baked inlay model for one surface. */
    public static ModelPart group(ModelPart root, Surface surface) {
        return root.getChild(surface.name);
    }
}
