package com.example.bubblegun.client.slash;

import com.example.bubblegun.warrior.WarriorMove;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The swing style of every warrior weapon, by item id: each has its own character, so no two weapons cut the air
 * alike.
 *
 * <ul>
 *   <li>Abyssal Glaive: long, smooth, elegant arcs sweeping its whole reach, turquoise with violet magic.</li>
 *   <li>Dragon Slayer: a slab of light, wide and slow to fade, the air rippling behind every blow.</li>
 *   <li>Twin Abyss Blades: short, sharp crossing cuts, one per blade; a flurry leaves afterimages.</li>
 *   <li>Royal Chakrams: quick golden and turquoise sweeps (their flight has its own spinning trail).</li>
 *   <li>Cataclysm Maul: barely a smear of mass; its strength shows when it lands.</li>
 *   <li>Serpent Chainblade: a violet sickle cut with turquoise magic.</li>
 *   <li>Eclipse Scythe: a long crescent along its blade with a dark shadow behind the light.</li>
 *   <li>Quadruple Reaper: four crimson crescents, one behind each blade, each on its own path.</li>
 *   <li>Titanbreaker Axe: a short, hot band behind its broad edge.</li>
 *   <li>Bubblebreaker Gauntlets: brief streaks behind the fists.</li>
 *   <li>Worldsplitter Greatblade: vast pearl-white cuts shimmering through the rainbow.</li>
 *   <li>Tidal Breaker: heavy arcs of turquoise water with a deep-blue undertow, shedding bubbles.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class SlashStyles {

    private static final Map<String, SlashStyle> BY_ID = Map.ofEntries(
            Map.entry("abyssal_glaive", SlashStyle.builder(0xD8FFFB, 0x6EF5EB)
                    .magic(0xBE96FF, 0.55f).life(7.0f, 3.0f).halo(0.25f).taper(0.55f).speeds(0.5f, 1.6f)
                    .air(0.0f, 0.5f).ghosts(2, WarriorMove.SPECIAL, WarriorMove.COUNTER)
                    .sparks(SlashStyle.SparkKind.MAGIC, 2.0f).build()),
            Map.entry("dragon_slayer", SlashStyle.builder(0xE4F4FF, 0x78C8FF)
                    .wide().life(8.0f, 3.5f).halo(0.35f).taper(0.45f).speeds(0.35f, 1.1f)
                    .air(0.6f, 1.0f).ghosts(2, WarriorMove.SPECIAL)
                    .sparks(SlashStyle.SparkKind.STEEL, 2.5f).build()),
            Map.entry("twin_abyss_blades", SlashStyle.builder(0xDCFFFA, 0x5AF5E6).offGlow(0x6C84FF)
                    .life(3.5f, 2.0f).halo(0.12f).taper(0.7f).speeds(0.5f, 1.4f).air(0.0f, 0.35f)
                    .ghosts(2, WarriorMove.SPECIAL, WarriorMove.COUNTER, WarriorMove.COMBO_5, WarriorMove.AIR)
                    .sparks(SlashStyle.SparkKind.SHARD, 1.5f).build()),
            Map.entry("royal_chakrams", SlashStyle.builder(0xFFF4CC, 0xFFD76E).offGlow(0x46EBDC)
                    .life(3.5f, 2.0f).halo(0.1f).taper(0.65f).speeds(0.45f, 1.3f)
                    .ghosts(1, WarriorMove.SPECIAL, WarriorMove.COUNTER)
                    .sparks(SlashStyle.SparkKind.MAGIC, 1.5f).build()),
            Map.entry("tidal_breaker", SlashStyle.builder(0xE6FFFB, 0x40E8D8)
                    .wide().magic(0x2A6AD0, 0.5f).life(4.5f, 2.0f).halo(0.2f).taper(0.5f).speeds(0.5f, 1.6f)
                    .air(0.45f, 1.0f).ghosts(1, WarriorMove.CHARGED, WarriorMove.SPECIAL)
                    .sparks(SlashStyle.SparkKind.BUBBLE, 2.5f).build()),
            Map.entry("cataclysm_maul", SlashStyle.builder(0xF6E4FF, 0xC88CFF)
                    .wide().life(3.5f, 1.5f).halo(0.1f).taper(0.5f).speeds(0.6f, 2.0f).air(0.3f, 0.9f)
                    .sparks(SlashStyle.SparkKind.SHARD, 2.0f).build()),
            Map.entry("serpent_chainblade", SlashStyle.builder(0xF0DEFF, 0xAA64EB)
                    .magic(0x46EBDC, 0.5f).life(4.5f, 2.5f).halo(0.12f).taper(0.6f).speeds(0.5f, 1.4f)
                    .ghosts(1, WarriorMove.SPECIAL)
                    .sparks(SlashStyle.SparkKind.MAGIC, 1.5f).build()),
            Map.entry("eclipse_scythe", SlashStyle.builder(0xF2E6FF, 0xB070F0)
                    .dark(0x1C0C33, 0.7f).life(7.0f, 3.0f).halo(0.22f).taper(0.5f).speeds(0.45f, 1.4f)
                    .air(0.25f, 0.7f).ghosts(2, WarriorMove.SPECIAL)
                    .sparks(SlashStyle.SparkKind.SHADOW, 2.0f).build()),
            Map.entry("quadruple_reaper", SlashStyle.builder(0xFFE6EC, 0xF03C6E)
                    .dark(0x2A0614, 0.5f).life(6.0f, 3.0f).halo(0.2f).taper(0.5f).speeds(0.45f, 1.4f)
                    .air(0.2f, 0.7f).ghosts(2, WarriorMove.COMBO_3, WarriorMove.CHARGED, WarriorMove.SPECIAL)
                    .sparks(SlashStyle.SparkKind.MAGIC, 2.5f).build()),
            Map.entry("titanbreaker_axe", SlashStyle.builder(0xFFF2D2, 0xFFA850)
                    .edgeGlow().life(4.5f, 2.0f).halo(0.0f).taper(0.4f).speeds(0.5f, 1.5f).air(0.4f, 0.9f)
                    .ghosts(1, WarriorMove.SPECIAL)
                    .sparks(SlashStyle.SparkKind.EMBER, 2.0f).build()),
            Map.entry("bubblebreaker_gauntlets", SlashStyle.builder(0xEEFBFF, 0xAAF0FF).offGlow(0xE16EFF)
                    .edgeGlow().life(2.5f, 1.5f).halo(0.0f).taper(0.5f).speeds(0.35f, 1.0f).air(0.0f, 0.5f)
                    .ghosts(1, WarriorMove.SPECIAL, WarriorMove.COMBO_5, WarriorMove.COUNTER)
                    .sparks(SlashStyle.SparkKind.BUBBLE, 1.5f).build()),
            Map.entry("worldsplitter_greatblade", SlashStyle.builder(0xFFFFFF, 0xFFF0FF)
                    .wide().magic(0xFF9CE6, 0.6f).life(8.0f, 3.5f).halo(0.35f).taper(0.45f).speeds(0.35f, 1.1f)
                    .air(0.5f, 1.0f).ghosts(3, WarriorMove.CHARGED, WarriorMove.SPECIAL).rainbow()
                    .sparks(SlashStyle.SparkKind.PRISM, 3.0f).build()));

    private SlashStyles() {
    }

    /** The swing style of a warrior weapon by its item id, or {@code null} if it has none. */
    @Nullable
    public static SlashStyle of(String itemId) {
        return BY_ID.get(itemId);
    }
}
