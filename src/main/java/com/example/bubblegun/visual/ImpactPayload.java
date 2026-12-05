package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Server to clients: a blow of one of the mod's weapons landed, for the clients to show (one small message per
 * hit; each client builds the sparks itself, as richly as its settings allow).
 *
 * @param at        where the blow landed (on the struck side of the target)
 * @param direction which way the blow travelled (unit vector, attacker to target)
 * @param drop      how far below {@code at} the target's feet are (ground effects)
 * @param width     the target's width (spread of the effects)
 * @param material  what the target is made of ({@link ImpactFx.Material})
 * @param family    the weapon's family ({@link WeaponVisuals.Family})
 * @param accent    the weapon's main colour (0xRRGGBB)
 * @param secondary the weapon's second colour (0xRRGGBB)
 * @param strength  how heavy the blow was, 0.3 (a tap) to 1.5 (a crushing blow)
 * @param legendary whether the weapon is legendary (rainbow sparks)
 * @param attacker  the entity id of who struck (so the client can line the cut up with their swing)
 */
public record ImpactPayload(Vec3d at, Vec3d direction, float drop, float width, ImpactFx.Material material,
                            WeaponVisuals.Family family, int accent, int secondary, float strength,
                            boolean legendary, int attacker) implements CustomPayload {

    public static final CustomPayload.Id<ImpactPayload> ID =
            new CustomPayload.Id<>(Identifier.of(BubbleGunMod.MOD_ID, "impact"));

    public static final PacketCodec<RegistryByteBuf, ImpactPayload> CODEC =
            CustomPayload.codecOf(ImpactPayload::write, ImpactPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeDouble(at.x);
        buf.writeDouble(at.y);
        buf.writeDouble(at.z);
        buf.writeFloat((float) direction.x);
        buf.writeFloat((float) direction.y);
        buf.writeFloat((float) direction.z);
        buf.writeFloat(drop);
        buf.writeFloat(width);
        buf.writeByte(material.ordinal());
        buf.writeByte(family.ordinal());
        buf.writeInt(accent);
        buf.writeInt(secondary);
        buf.writeFloat(strength);
        buf.writeBoolean(legendary);
        buf.writeVarInt(attacker);
    }

    private static ImpactPayload read(RegistryByteBuf buf) {
        Vec3d at = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
        Vec3d direction = new Vec3d(buf.readFloat(), buf.readFloat(), buf.readFloat());
        float drop = buf.readFloat();
        float width = buf.readFloat();
        ImpactFx.Material[] materials = ImpactFx.Material.values();
        WeaponVisuals.Family[] families = WeaponVisuals.Family.values();
        ImpactFx.Material material = materials[MathHelper.clamp(buf.readByte(), 0, materials.length - 1)];
        WeaponVisuals.Family family = families[MathHelper.clamp(buf.readByte(), 0, families.length - 1)];
        int accent = buf.readInt();
        int secondary = buf.readInt();
        float strength = buf.readFloat();
        boolean legendary = buf.readBoolean();
        int attacker = buf.readVarInt();
        return new ImpactPayload(at, direction, drop, width, material, family, accent, secondary, strength, legendary,
                attacker);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
