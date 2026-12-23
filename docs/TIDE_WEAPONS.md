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

## Divine Tidebreaker messages (WP-B server → WP-C effects, WP-D models)

### Draw stages (`ranger/core/TideChargeStages`, shared)

- The draw (0..1) grows with the time held at the shooter's draw speed over the spec's 32 charge ticks (as every
  bow's). Stage = `TideChargeStages.stageOf(draw)`: 0 `CONDENSATION` 0–20 %, 1 `BUBBLE_FORMATION` 20–40 %,
  2 `TIDAL_COMPRESSION` 40–60 %, 3 `ABYSSAL_PRESSURE` 60–80 %, 4 `DIVINE_AWAKENING` 80–100 %; `Stage.id()` names
  effects and sounds (`condensation`...); `progressInStage(draw)` animates within one.
- Sync: the weapon controller (`FireController`, run by the server and, predicted, by the shooter's client) emits
  `RangerEvent.CHARGE_STAGE` (variant = stage index, power = draw) whenever the stage changes; stage 0 is implied by
  `DRAW_START`, the top by `CHARGE_FULL` at 100 %. Players around get it as a `RangerEventPayload` like every
  weapon event; the shooter plays it from the prediction. Generic: any spec with `chargeStages(n)` reports stages.
- Never infinite: held at full for more than `OVERHOLD_TICKS` (60 = 3 s), the charge **spills**: the draw falls
  back to `SPILL_POWER` (0.7, Abyssal Pressure), a `CHARGE_STAGE` with a lower stage is sent (that is the spill
  cue), and it stays there until release (looses a Prismatic Tide). Cancel (`CHARGE_CANCEL`), switching items
  (`UNEQUIP`, a fresh controller), death (state reset), disconnect (state dropped) end the draw as for every bow.

### Arrows by the draw at release (`TideChargeStages.arrowOf`)

| draw | `ProjectileVisual` | model Look (`ProjectileModels`) | style / base profile | server behaviour |
|---|---|---|---|---|
| < 40 % | `TIDE_ARROW` | `tide_arrow` | `tide_arrow` | straight, base damage; pierces only with upgrades (penetration) |
| 40–80 % | `PRISMATIC_TIDE` | `prismatic_tide` | `prismatic_tide` | small blast (2 blocks), 3 small bubbles, a short foam film |
| 80–99 % | `ABYSSAL_PIERCE` | `abyssal_pierce` | `abyssal_pierce` | 1.3× speed, no drop, pierces 3, heavy push |
| 100 % | `TIDEBREAKER_SPEAR` | `tidebreaker_spear` | `tidal` | the Oceanic Cataclysm (below) |

The bow's plain visual becomes `TIDE_ARROW`; the tiers are `RangerWeaponSpec.chargeTier(...)` (generic). Hits of
all four carry weapon id `divine_tidebreaker` (`TidebreakerBlast` keys on it).

### Oceanic Cataclysm (full-draw spear, server)

The spear's own burst is unchanged (explosion 5.5, six large bubbles that burst again — cascade, soap, a 3-block
crater with a pool). Its trait `cataclysm` then runs a short staged sequence round the impact, server-side, drawn
with server particles (`VisualFx`) and the ranger explosion's own particles and sound — no extra packet: +3 ticks a
**water column** (radius 2, 8 high: strike + lift, bosses not lifted), +7/+11/+15 ticks three **secondary blasts**
on a ring 4 blocks out (radius 2.4 each, never overlapping). Bosses take 60 % of the column.

### LEVIATHAN TIDE (`SpecialKind.LEVIATHAN_TIDE`, `ranger/special/LeviathanTide`)

- Used with the special key **at full draw only** (`RangerWeaponSpec.specialAtFullCharge()`, checked by
  `FireController.trySpecial` on both sides; otherwise nothing happens and the shooter gets an action-bar hint).
  Spends the drawn arrow; cooldown 30 s.
- Stages (`RangerSpecialPayload`, profile `special/leviathan_tide`): `BEGIN` (muzzle, aim, 0, seed) → `EMERGE`
  (head, velocity, entity id, range 38) → `IMPACT` per foe passed (its middle, velocity, number 1..8, body size) →
  `BREATH` (mouth, axis × reach 7, 0, half-angle 28°) → `BURST` ×6 (where, 0..5 head→tail, radius 2.6, 3 ticks
  apart) → `WAVE` (body's middle, foam radius) → `END`. New `SpecialStage` values: `EMERGE`, `BREATH`, `BURST`.
- Entity `bubblegun:leviathan_tide` (`ranger/entity/LeviathanEntity`, `RangerEntities.LEVIATHAN`): the head only;
  not hittable, no gravity, never saved, tracked every tick (range 10 chunks). Tracked data:

  | field | type | meaning |
  |---|---|---|
  | `ATTACK_ID` | int | the special attack it belongs to (payload `attack`) |
  | `OWNER` | int | shooter entity id (`NO_OWNER` −1) |
  | `PHASE` | byte | `LeviathanPhase.id()`: 0 `FORM` (16 t), 1 `SWIM` (≤ 44 t), 2 `JAWS` (14 t, breath at t 5), 3 `BREAK` (bursts every 3 t, then 20 t of foam) |
  | `PHASE_START` | int | entity `age` when the phase began; animation time = `phaseTicks(tickDelta)` |
  | `SIZE` | float | 1.0: head 1.6 blocks, body 14 segments × 0.9 blocks |

  Yaw/pitch face its swim. The body is never sent: each client records the head's drawn position every tick in the
  entity's `path()` (`ranger/core/LeviathanPath`) and lays the body with `bodySegments()` (nearest the head first;
  a short path gathers the tail where it formed). `RangerSpecialVfx` draws a code stand-in (head, turquoise eyes,
  shrinking cores, turning rings); a model renderer (WP-D) may replace the empty entity renderer registered in
  `RangerClient`. Ends cleanly: the attack ends on the shooter's death, disconnect or change of world, and the
  entity discards itself on its next tick; a chunk unloading under it removes it and ends the attack.
- Damage (shares of the full-draw shot): pass 1.2 (direct, each foe once, at most 8), breath 0.9 (in sight, pushed),
  bursts 0.8 (once for all six). Bosses: 60 % and never pushed.

### Synergy hooks

`ranger/core/TideSynergy`: `register(Augment)` lets a future system (Living Projectiles) change a released arrow's
traits by its `Arrow`; at most `MAX_AUGMENTS`, and the result is capped against the arrow's own traits (damage and
size ≤ 1.5×, extra projectiles ≤ 8). `fusionBoost(requested)` clamps a Bubble Fusion multiplier to 1..1.5.

## Effects and sounds (WP-C client)

- **Hammer** — `client/tide/TidalBreakerVfx` draws every `TidalBreakerPayload` moment as layered water
  (`client/tide/logic/TideHammerShapes`) and Ocean Pressure on each held hammer's core (first person scaled down);
  the swings' water arcs are the `tidal_breaker` swing style (`SlashStyles`), the head and core follow the drawn
  weapon (`WeaponSlashes.weaponPoint`). Heavy swings, pressure gains and the wielder's hum are heard from the
  animations and the item component (no extra messages). From `WORLD_RAISE` the local wielder's weapon inputs wait
  `level + WORLD_RECOVERY_TICKS` (`WarriorInput.holdFor`), released on `WORLD_CANCEL`; movement is not held.
- **Bow** — `TidebreakerDrawFx` layers the five stages on the nocked arrow (`TideBowShapes.charge`; first person up
  to Abyssal Pressure, fainter) and plays the stage sounds from `CHARGE_STAGE`; a lower stage while drawing is the
  spill (sound + splash, the drawn draw held at the reported power). `client/tide/TideBowVfx` follows the four
  arrows in flight and draws their hits (tide splash, prismatic blast with three bubbles and a foam film, abyssal
  heavy hit) and the equip splash. `TidebreakerBlast` adds the Oceanic Cataclysm's ten steps
  (`CataclysmShapes`) under the spear's burst.
- **Cataclysm ring** — `ranger/core/CataclysmRing` (shared): the secondary blasts' turn is a hash of the impact
  point, which the server already sends with the impact, so the server's three blasts (`OceanicCataclysm`) and the
  client's water and sounds land at the same places and ticks (7/11/15).
- **Leviathan Tide** — `client/tide/LeviathanVfx` layers water round `LeviathanEntity` (formation head → body →
  fins → rings → eyes, skin, wake from the recorded path) and plays the special's `IMPACT`, `BREATH` and `BURST`
  stages where the server reported them; the profile `special/leviathan_tide` carries its particles and sounds.
- **Sounds** — `tools/tide_sounds.py` writes `tide.hammer.*`, `tide.bow.*` and the framework's
  `warrior.tidal_breaker.*` (with en/ru subtitles); `client/tide/TideAudio` plays them (at most 4 a tick, delayed
  ones bounded).
- **CI** — `client/TideShowcase` plays both weapons with real inputs after the expansion's showcase and saves
  `tide_*` screenshots.

## Models and animations (WP-D)

Generated, never edited by hand: `python3 -m tools.tide_weapons.build` (the hammer; `--check` verifies the files
are current), `python3 -m tools.ranger_weapons.build` (the bow, the three arrows, the Leviathan) and
`tools/generate_warrior_assets.py` (the hammer's box silhouette and swing anchors).

### Tidal Breaker

- Model `geo/warrior/tidal_breaker` (+ `.layers.json`), texture `textures/entity/warrior/tidal_breaker.png`,
  animations `animations/warrior/tidal_breaker` (`animation.warrior.tidal_breaker.<name>`), item model
  `models/item/tidal_breaker.json` (builtin/entity, the heavy weapons' display), Blockbench
  `blockbench/warrior/tidal_breaker.bbmodel`. Source `tools/tide_weapons/hammer.py`. The box model
  `item_models/tidal_breaker.json` (texture `textures/item/tidal_breaker_model.png`) is only its silhouette for
  ghosts, and `blade_anchors.json` its swing trail (through the core at z −36.5, edges on the tide face +y and the
  crest −y).
- Weapon space: grip at the origin, head along −z, core at (0, 0, −36.5); +y the tide face, −y the crest, flanks ±x.
  Bones that move: `head`, `core` (`orb_tide_shell`, `orb_core_tide`, `whirl`, `line_0/1`), `orbit` (`float_0..3`),
  `tide` / `crest` (pivots where they leave the core), `pressure_0..4` (gauge rings round the shaft's neck),
  `channel_*` veins.
- Drawn by `WarriorWeaponRenderer` with `.detailed(new TidalBreakerVisuals())` (registered in `WarriorClient`); the
  swing itself is `TidalBreakerMotion` (in `WeaponMotions`). Head animations by move (`TidalBreakerHead.forMove`):
  EQUIP `equip`, COMBO_1–2 `swing`, COMBO_3 `finisher`, COMBO_4+ `heavy`, AIR `landing`, CHARGE `charge` (scrubbed by
  the charge 0..1), CHARGED `charged`, SPECIAL `special` (Tidal Impact's slam at 0.9 s = tick 18), CRIT `crit`
  (flash layer), World Tidebreaker `ultimate` (slam at 2.0 s = `WORLD_RAISE_TICKS`); always `idle`, and `sprint`
  while sprinting with no move. Each one-shot is exactly its move's length.
- Ocean Pressure: `pressure` (5 s) is scrubbed by the stacks shown (`TidalBreakerHead.follow`, 4 stacks/s towards
  `OceanPressure.at(worldTime)`): ring *k* swells in between *k*+0.4 and *k*+1, the core glows brighter. A hammer
  nobody holds (inventory, frame, ground) shows its gauge still.
- Stages on the client: `TideStageReceiver` is the **one** receiver of `TidalBreakerPayload`; everything else
  listens with `TideStageReceiver.listen(listener)` (Fabric refuses a second global receiver for the same payload).
  `TidalBreakerVisuals.onPayload`: `WORLD_RAISE` plays World Tidebreaker (CHARGE at power
  `TidalBreakerMotion.WORLD_POWER`, held `WORLD_TICKS` = 56, then CANCEL) and holds the local player's inputs as
  long; `WORLD_CANCEL` ends it; `TIDAL_RAISE` and `LANDING_WAVE` join SPECIAL / AIR at their first impact if their
  start was not heard.

### Divine Tidebreaker

- The draw's stage bones (hidden by scale, shown only while held): `stage_drops` (drops round the core, gathering
  into it), `stage_bubbles_top/bottom`, `stage_threads_top/bottom`, `stage_membrane_top/bottom` (children of the
  string halves, so they bend with it), `stage_rings` (round the core), `stage_segments_top/bottom` (extra water
  blades on the limbs). They are keyed on `draw` (scrubbed by the real draw) at the stage bounds: drops 0.02–0.4,
  bubbles 0.2, threads 0.4, rings 0.6, segments 0.8, membrane 0.85–1.0; `draw_hold` pulses them at full draw, and a
  spill back to 0.7 hides the top stages again.
- Leviathan Tide's structure: `unfold_petals`, `unfold_jaw_top/bottom` — shown only while the `special` clip plays
  (the core opens, petals unfold, jaws gape, lunge with the shot at 72 %, fold back).
- Equip: the bow swells in, the core's shell blooms, the string's water grows from its tips, its glow kindles.

### Arrows and the Leviathan

- `geo/ranger/projectile/<name>` + texture `textures/entity/ranger/<name>.png` + `fly` loop, facing −z:
  `tide_arrow` (water shaft, bubble sheath, rainbow ribbon), `prismatic_tide` (rainbow shell `orb_prismatic`,
  `ring_0..2`, vanes), `abyssal_pierce` (dark needle, glowing core, spinning `ring_0..2`).
- The Leviathan: `leviathan_head` (jaw on `jaw`, turquoise eyes, crystal horns, membrane fins `fin_0/1`, water ring
  `ring_0`; animations `swim`, `form`, `jaws`, `break`), `leviathan_segment` (body, dorsal and side fins,
  `orb_burst_0..2`, `ring_0`; `swim`, `break`), `leviathan_tail` (fluke; `swim`, `break`).
- `LeviathanRenderer` (registered for `RangerEntities.LEVIATHAN`): the head at the entity (its position is the
  middle of the head, on the swim line), 1.5× larger, facing away from the first segment; one segment per
  `bodySegments()` point turned towards the part before it, thinning to 45 % across towards the tail, swaying out of
  step; the tail past the last. Timing from `phase()` / `phaseTicks()` (`client/ranger/logic/LeviathanLook`):
  FORM grows the parts head to tail, JAWS opens the jaw, BREAK bursts the parts head to tail so the tail goes as
  the phase ends; the swim loop runs a little later down the body. Water rings show on every third segment.
