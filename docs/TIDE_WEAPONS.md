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

## Tidal Breaker messages (WP-A server → WP-C VFX/sounds, WP-D model/animations)

Spec `WarriorSpecs.TIDAL_BREAKER` (`tidal_breaker`): damage 15, attack speed 0.75, reach +0.5, HEAVY, legendary,
stage 5, combo of 4 (reset 28 ticks), full charge 40 ticks, special cooldown 360 ticks, no block. Moves (duration /
impact ticks): EQUIP 22/11, COMBO_1 16/7, COMBO_2 16/7, COMBO_3 18/8 (light side swings), COMBO_4 28/14 (two-handed
overhead), AIR 22/10, CHARGED 24/9, SPECIAL 32 with strikes at 2 (raise) and 18 (Tidal Impact's slam). Animations
come from the framework's `WarriorAnimationPayload` as for every warrior weapon; the stages below add what an
animation cannot know.

**Ocean Pressure** — item component `bubblegun:ocean_pressure` = `OceanPressure(stacks, last_gain)` on the hammer
(`warrior/tide/TideComponents`). Clients read `stack.get(TideComponents.OCEAN_PRESSURE)` and call
`at(world.getTime())` for the stacks now (0..5) or `share(time)` for the core's glow and the number of small water
rings; the component only changes when stacks are gained (+1 per strike that lands) or spent, draining (after
6 s, 1 stack/s) follows the world time, no messages. The item never bobs when it changes.

**Stages** — `TidalBreakerPayload(entityId, stage, x, y, z, dx, dy, dz, level, value, seed)`, `stage` =
`TideStage` ordinal, one message per moment (never per tick), sent to the wielder and everyone tracking them:

| stage | at / direction | level | value | seed |
|---|---|---|---|---|
| `CHARGE` | head / facing | band 1..3 (`TideRules.chargeBand`; 3 = full, pulsing shell) | pressure | 1 if the release will be Ocean Breaker |
| `SWING_SPLASH` | first foe hit / facing | combo step 1..3 | splash radius | 0 |
| `HEAVY_WAVE` | ground point / facing | 1 if enhanced (pressure ≥ 3) | wave radius | 0 |
| `CHARGED_SLAM` | ground point / facing | charge % | radius | 0 |
| `OCEAN_BREAKER` | wave start (ground) / facing × length | trail variant 1..3 (pressure spent 3/4/5) | travel ticks | width × 10 |
| `OCEAN_BREAKER_END` | end point / facing | variant | blast radius | 0 |
| `CRITICAL_PULSE` | the foe / up | 1 if enhanced (pressure ≥ 4) | pulse radius | 0 |
| `LANDING_WAVE` | feet / up | pressure | radius | 0 |
| `TIDAL_RAISE` | slam point / facing | ticks to the slam | ring radius | jets' seed |
| `TIDAL_SLAM` | slam point / facing | jets coming | ring radius | jets' seed |
| `TIDAL_JET` | jet (ground) / up | jet index | radius | 0 |
| `WORLD_RAISE` | arena centre / facing | ticks to the slam | arena radius | columns' seed |
| `WORLD_SLAM` | centre / facing | columns coming | ring radius | columns' seed |
| `WORLD_COLUMN` | column (ground) / up | index | radius | 0 |
| `WORLD_BLAST` | blast (ground) / up | index | radius | 0 |
| `WORLD_CANCEL` | centre / facing | 0 | 0 | 0 |
| `WORLD_COOLDOWN` (wielder only) | wielder / up | full cooldown ticks | ticks left | 0 |
| `SYNERGY_JET` | jet / up | index | radius | 0 |

Timings: `TideRules` (shared, tested) — jets `tidalJetDelay(i)` after the slam, columns `worldColumnDelay(i)`,
blasts `worldBlastDelay(i)` at `worldBlast(seed, i, n)`; World Tidebreaker raises for `WORLD_RAISE_TICKS` (40) and the
wielder can make no other move until the slam plus `WORLD_RECOVERY_TICKS`: clients should hold the player's own
inputs (and play the raised pose) from `WORLD_RAISE` until then, or until `WORLD_CANCEL`. The landing wave is the AIR
slam's landing: play the AIR move's impact pose on `LANDING_WAVE`.

**Server behaviour (for balance reviews and tests)** — multiples of the weapon's damage through the framework's hit
pipeline (momentum, mastery, enchantments, crits); every blow hits each creature once (`TideHits` struck sets);
waves away from the head are `ShockwaveEntity` looks only (damage 0) plus `TideHits` bands. Light 0.75× (splash
0.3× from 2 stacks), heavy 1.6× (+ wave 0.6× from 3 stacks), air 1.4×, charged 1.2–2.8× + slowness, Ocean Breaker
1.6× strike, wave 1.5/1.75/2.0×, end blast 1.2×; crit pulse 0.4× (0.6× from 4 stacks) on others round the foe;
landing wave 0.9×; Tidal Impact core 1.8× + stun, ring 1.0× + slowness II 3 s, 5 jets 0.35×; World Tidebreaker
primary 3.5×, ring 1.4× + slowness III 4 s, 6 columns 0.6×, 6 blasts 0.7×, soap zone (24 sources, dries). Bosses:
control halved and at most level I, never lifted, stuns only weaker creatures (`HeavyMoves.stun`). World Tidebreaker
also starts the special's own cooldown (it is the special). Synergies: `TideSynergies` (Ocean God: `OCEAN_SURGE`
index = extra crest layers, each 25 % of the crest's damage; soap solution / puddles under an impact: up to 3 jets
0.3× and a small foam puddle), events `TideWeaponEvents.COMBO_HIT` / `BIG_IMPACT`. Recipe: heart of the sea ×2,
sovereign core, netherite ×2, Cataclysm Maul, nautilus shell ×2, nether star (unlocked by a sovereign core).
