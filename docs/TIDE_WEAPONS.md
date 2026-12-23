# Legendary tide weapons — contract

Two late-game legendary weapons from the user's brief "LEGENDARY WEAPON EXPANSION": the new warhammer **Tidal
Breaker** (warrior class) and a full rework of the existing bow **Divine Tidebreaker** (ranger class). Build on
the mod's systems; do not duplicate them.

## Tidal Breaker (`tidal_breaker`) — warrior weapon (WP-A server, WP-D model, WP-C VFX/sounds)

- Framework: `warrior/` — `WarriorWeaponSpec` (in `weapon/WarriorSpecs`), a `WeaponBehavior`
  (`weapon/TidalBreaker.java`), registration in `weapon/WarriorWeapons`, moves `WarriorMove` (EQUIP, COMBO_1..5,
  AIR, CHARGE, CHARGED, SPECIAL, BLOCK, PARRY, COUNTER, CANCEL, HIT, CRIT), `WarriorAnimationPayload`,
  `WarriorFx`, `WarriorMastery`. Reference: `CataclysmMaul` (heavy two-handed hammer), `HeavyMoves`,
  `ShockwaveEntity`.
- Moves (each with wind-up / strike / follow-through / recovery phases in the animation):
  - light attack = COMBO_1..3 (fast side swings, short water arc, local splash on hit);
  - heavy attack = COMBO_4 (two-handed overhead, glowing head, water rings, a wave on impact);
  - charged attack = CHARGE/CHARGED (whirlpool forms round the head; at full charge a pulsing shell); at full
    charge **with Ocean Pressure ≥ threshold** the release is **OCEAN BREAKER** (a forward crested wave that rolls
    on the ground, hits entities, leaves foam, ends in a big bubble blast; trail variants by charge level);
  - critical = CRIT (vertical slam, deep water pulse at the hit point);
  - landing: falling ≥ 3 blocks with pressure ≥ 1 stack makes a small landing wave (AIR move on landing);
  - SPECIAL = **TIDAL IMPACT** (raise, core spins faster, water circle, slam: ring wave, water cracks with foam
    jets, big bubbles rising and popping; AoE damage, knockback, slowness, a temporary film of soap solution via
    `SolutionPools` / puddles);
  - **WORLD TIDEBREAKER** (weapon ultimate): SPECIAL while sneaking with full Ocean Pressure (consumes it, own long
    cooldown): hammer raised, a massive water structure gathers over the arena, huge rings round the hammer, slam:
    primary blow, great ring wave, water columns, big bubbles rising out of the ground, a chain of secondary blasts,
    a wide zone of soap solution (dries). Grand but must not hide the arena.
- Passive **Ocean Pressure**: each landed hit adds a stack (max 5, decays after ~6 s out of combat); shown on the
  weapon's core glow and small rotating water rings (client reads it from the weapon's synced state / item
  component); unlocks the enhanced variants above.
- Synergies (extension points, no fake dependencies): `TideSynergies` — Ocean God cast by a player with Ocean
  Pressure gets extra wave layers (via `UltimateEvents.CAST`); hammer impacts on soap solution / soap puddles throw
  extra jets / spread foam a little (bounded); a public event `TideWeaponEvents` (combo hit, big impact) for future
  Combo Destruction / Environmental Reactions / Bubble Fusion / Living Projectiles.

## Divine Tidebreaker (`divine_tidebreaker`) — ranger bow rework (WP-B server, WP-D model, WP-C VFX/sounds)

- Charge stages by actual hold time (`charge` ticks of the spec), each with its own visuals and sounds:
  0–20 % Condensation, 20–40 % Bubble Formation, 40–60 % Tidal Compression, 60–80 % Abyssal Pressure,
  80–100 % Divine Awakening. A pure `TideChargeStages` class in `ranger/core` (shared with clients). Charge cannot
  grow forever (existing hold rules; define behaviour when held past full and on cancel / item switch / death).
- Arrows by the stage at release (new `ProjectileVisual`s + traits):
  - **TIDE_ARROW** (`tide_arrow`) — up to 40 %: elongated water arrow, dense shaft, bubble sheath, thin rainbow
    trail; straight flight, base damage; pierces more with upgrades (mastery / modifiers);
  - **PRISMATIC_TIDE** (`prismatic_tide`) — 40–80 %: rainbow-shelled; local blast, a few bubbles, small AoE, a
    short-lived foam film;
  - **ABYSSAL_PIERCE** (`abyssal_pierce`) — 80–99 %: dense dark-blue, faster, pierces targets, narrow energy trail,
    heavy hit effect;
  - **full charge (100 %)** — the existing giant spear `TIDEBREAKER_SPEAR` with the **Oceanic Cataclysm** impact
    (compress, shell cracks, water bursts out, huge shock wave, water column, big bubbles that burst into small
    ones, secondary blasts, foam and soap solution) — keep and enrich what exists (`TidebreakerBlast`, crater).
- **LEVIATHAN TIDE** — the bow's special (`SpecialKind.LEVIATHAN_TIDE("divine_tidebreaker")`, via
  `CinematicSpecial` and `ranger/special/LeviathanTide.java`), used at full draw: the core opens, a sea dragon of
  dense water forms (head, long body, fins from bubble membranes, water rings, turquoise eyes) and flies along the
  player's aim, steering slightly, passing through several targets with local water bursts; at its end it opens its
  jaws in a water stream, its body breaks into huge bubbles that explode and leave a foam area. A server entity
  `LeviathanEntity` (`bubblegun:leviathan_tide`): segments' positions are computed from its path (no entity per
  segment), lifetime limited, not saved, ends cleanly on unload/owner death.
- Synergy hooks: charged arrows expose a point where Living Projectiles traits could be added later; Bubble Fusion
  boosts capped (no infinite multiplication).

## Shared

- Sounds (WP-C), separate sets: hammer — equip, idle energy, light swing, heavy swing, ground impact, tidal impact,
  ocean breaker, world tidebreaker; bow — equip, bowstring formation, draw, charge stages, maximum charge, release,
  flight, impact, oceanic cataclysm, leviathan tide.
- Recipes (late game, from existing materials: sovereign core, heart of the sea, nether star, netherite…), icons,
  descriptions (en/ru), rarity, stats; upgrades through the existing mastery systems.
- CI showcase: the warrior and ranger showcases cover the new hammer moves/abilities and the bow's stages and
  Leviathan Tide with screenshots.
- Server authority, no double damage (HitLedger / strikes), bounded effects, VFX intensity settings honoured.
