package com.example.bubblegun.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.CritterKind;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.WeaponCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sound events of the ranger class (the sounds themselves and {@code sounds.json} come from the client's sound
 * synthesis):
 *
 * <ul>
 *   <li>{@code bubblegun:ranger.<weapon>.<kind>} for every weapon, kinds {@link #COMMON_KINDS} plus those of its
 *       category ({@link #kinds(WeaponCategory)}). Played by clients from {@code RangerEventPayload}s.</li>
 *   <li>{@code bubblegun:ranger.ammo.<ammo>.hit} and {@code .fly} for every special charge.</li>
 *   <li>{@code bubblegun:ranger.hit}, {@code ranger.crit}, {@code ranger.explosion},
 *       {@code ranger.field.<field>} (a field opening), {@code ranger.critter.<critter>} (a critter attacking).</li>
 * </ul>
 */
public final class RangerSounds {

    /** Sound kinds every weapon has. */
    public static final List<String> COMMON_KINDS = List.of("fire", "fire_charged", "reload", "equip", "empty",
            "mode", "inspect");

    private static final Map<WeaponCategory, List<String>> CATEGORY_KINDS = categoryKinds();
    private static final Map<String, Map<String, SoundEvent>> WEAPONS = new HashMap<>();
    private static final Map<AmmoKind, SoundEvent> AMMO_HIT = new EnumMap<>(AmmoKind.class);
    private static final Map<AmmoKind, SoundEvent> AMMO_FLY = new EnumMap<>(AmmoKind.class);
    private static final Map<FieldKind, SoundEvent> FIELDS = new EnumMap<>(FieldKind.class);
    private static final Map<CritterKind, SoundEvent> CRITTERS = new EnumMap<>(CritterKind.class);

    /** Any ranger projectile hitting. */
    public static final SoundEvent HIT = register("ranger.hit");
    /** A critical ranger hit. */
    public static final SoundEvent CRIT = register("ranger.crit");
    /** A foam explosion of a ranger projectile (never breaking blocks). */
    public static final SoundEvent EXPLOSION = register("ranger.explosion");

    static {
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            Map<String, SoundEvent> sounds = new LinkedHashMap<>();
            for (String kind : COMMON_KINDS) {
                sounds.put(kind, register("ranger." + entry.id() + "." + kind));
            }
            for (String kind : CATEGORY_KINDS.get(entry.category())) {
                sounds.put(kind, register("ranger." + entry.id() + "." + kind));
            }
            WEAPONS.put(entry.id(), Collections.unmodifiableMap(sounds));
        }
        for (AmmoKind kind : AmmoKind.values()) {
            if (kind.isSpecial()) {
                AMMO_HIT.put(kind, register("ranger.ammo." + kind.id() + ".hit"));
                AMMO_FLY.put(kind, register("ranger.ammo." + kind.id() + ".fly"));
            }
        }
        for (FieldKind kind : FieldKind.values()) {
            FIELDS.put(kind, register("ranger.field." + kind.id()));
        }
        for (CritterKind kind : CritterKind.values()) {
            CRITTERS.put(kind, register("ranger.critter." + kind.id()));
        }
    }

    private RangerSounds() {
    }

    private static Map<WeaponCategory, List<String>> categoryKinds() {
        Map<WeaponCategory, List<String>> kinds = new EnumMap<>(WeaponCategory.class);
        kinds.put(WeaponCategory.BOW, List.of("draw", "full", "release", "whistle"));
        kinds.put(WeaponCategory.CROSSBOW, List.of("cock", "load", "close"));
        kinds.put(WeaponCategory.PISTOL, List.of("slide", "mag_out", "mag_in"));
        kinds.put(WeaponCategory.RIFLE, List.of("slide", "mag_out", "mag_in"));
        kinds.put(WeaponCategory.SNIPER, List.of("bolt", "flyby"));
        return kinds;
    }

    private static SoundEvent register(String name) {
        Identifier id = Identifier.of(BubbleGunMod.MOD_ID, name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    /** The sound kinds weapons of a category have besides {@link #COMMON_KINDS}. */
    public static List<String> kinds(WeaponCategory category) {
        return CATEGORY_KINDS.get(category);
    }

    /** A weapon's sound of a kind ({@code fire}, {@code draw}...), or {@code null} if it has none of that kind. */
    @Nullable
    public static SoundEvent weapon(String weaponId, String kind) {
        Map<String, SoundEvent> sounds = WEAPONS.get(weaponId);
        return sounds == null ? null : sounds.get(kind);
    }

    /** The hit sound of a special charge, or {@code null} for a basic round. */
    @Nullable
    public static SoundEvent ammoHit(AmmoKind kind) {
        return AMMO_HIT.get(kind);
    }

    /** The flight sound of a special charge, or {@code null} for a basic round. */
    @Nullable
    public static SoundEvent ammoFly(AmmoKind kind) {
        return AMMO_FLY.get(kind);
    }

    /** The sound of a field opening. */
    public static SoundEvent field(FieldKind kind) {
        return FIELDS.get(kind);
    }

    /** The sound of a critter attacking. */
    public static SoundEvent critter(CritterKind kind) {
        return CRITTERS.get(kind);
    }

    /** Registers the sounds (via class loading). */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered ranger sound events for {} weapons", WEAPONS.size());
    }
}
