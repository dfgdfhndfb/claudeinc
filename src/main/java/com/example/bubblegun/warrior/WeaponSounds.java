package com.example.bubblegun.warrior;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/**
 * The sounds of one warrior weapon.
 *
 * @param equip   drawing it
 * @param swing   a move starting (whoosh)
 * @param hit     a blow landing
 * @param miss    a move landing on nothing
 * @param crit    a critical hit
 * @param charge  charging up (played as the charge starts)
 * @param charged the charged attack
 * @param special the special ability
 * @param block   a blow caught on the block
 * @param parry   a perfect parry
 */
public record WeaponSounds(SoundEvent equip, SoundEvent swing, SoundEvent hit, SoundEvent miss, SoundEvent crit,
                           SoundEvent charge, SoundEvent charged, SoundEvent special, SoundEvent block,
                           SoundEvent parry) {

    /** Registers the ten sounds of a weapon as {@code bubblegun:warrior.<weapon>.<kind>}. */
    public static WeaponSounds register(String weapon) {
        return new WeaponSounds(sound(weapon, "equip"), sound(weapon, "swing"), sound(weapon, "hit"),
                sound(weapon, "miss"), sound(weapon, "crit"), sound(weapon, "charge"), sound(weapon, "charged"),
                sound(weapon, "special"), sound(weapon, "block"), sound(weapon, "parry"));
    }

    private static SoundEvent sound(String weapon, String kind) {
        Identifier id = Identifier.of(BubbleGunMod.MOD_ID, "warrior." + weapon + "." + kind);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }
}
