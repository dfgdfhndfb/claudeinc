# Ultimates expansion — contract

Four late-game ultimates join Bubble Apocalypse and Abyssal Singularity: **Ocean God**, **Gate of a Thousand
Bubbles**, **Heaven's Drop**, **Hands of the Abyss**. This file is the contract between the server (abilities),
the client effects (VFX, sounds) and the models. Everything named here exists in the scaffolding commit or is owned
by the work package listed next to it.

## What already exists and is reused

- `UltimateKind` (`OCEAN_GOD`, `THOUSAND_GATE`, `HEAVENS_DROP`, `ABYSS_HANDS`, all `expansion()`), sealed until the
  player breaks the ultimate's **sigil** (`ultimate/item/UltimateSigilItem`, items `<id>_sigil`, recipes need a
  sovereign core and a nether star). `UltimateData.unsealed` saves it; clients get an `available` mask in
  `UltimateStatePayload`.
- `ActiveUltimate`: timeline driver, `send`/`sendTimed` stages, `sendPlan` (batches for `UltimatePlanPayload`),
  `blast(...)` with `HitLedger` (each foe once per strike), `launch(...)` cascade bubbles, `bloom(...)` swarm,
  `later(...)`, `impact(at, radius)` → `UltimateEvents.IMPACT`. Events `UltimateEvents.CAST/IMPACT/END` are the
  hook for future systems (Bubble Fusion, Environmental Reactions, Combo Destruction, Weapon Awakening).
- World: `Craters` + `CraterShape` (with a custom `Lining`), `BubbleTerrain` rules (protection, mobGriefing, tags),
  `WorldWork` (budgeted block changes), `Spills`, `SoapPuddles`, `SoapCraters.soaped` (soapy-block lining),
  **`SolutionPools.pour/place`** (soap solution that dries after `world.poolSeconds`; off with
  `world.solutionPools`; never outlives the server). Puddles: respect `world.puddles`.
- Projectiles: `RangerProjectileEntity.launch` + `ProjectileTraits` (homing, pierce, explosion, flightSplit,
  hitSplit, field, soak...). New visuals: `BUBBLE_LANCE`, `PRISMATIC_ORB`, `ABYSSAL_SPHERE`, `FOAM_BOMB`,
  `HOMING_BUBBLE`, `CLUSTER_BUBBLE` → models `gate_lance`, `gate_prism_orb`, `gate_abyss_sphere`, `gate_foam_bomb`,
  `gate_homing_bubble`, `gate_cluster_bubble`; base profiles `base/gate_lance|gate_prism|gate_abyss|gate_foam|
  gate_homing|gate_cluster`; styles of the same names (`ranger/trail_<style>`, `ranger/hit_<style>`).
- The sovereign handcannon's special **Gate of Bubbles** (`GateMode`, `GateFormation`, `RangerSpecialVfx`) is the
  small version: reuse its modes and portal look, scaled up — do not duplicate it.
- Config: `UltimateConfig.ocean/gate/heaven/hands` + `world.puddles/solutionPools/poolSeconds`;
  `UltimateConfig.limits(kind)` gives range, blast radius (aim marker), cooldown.
- Client: `UltimateVfx` receives every stage; it must forward expansion kinds to their own classes
  (`client/ultimate/expansion/*Vfx`). Profiles: `vfx/projectile/ultimate/<id>.json`, stage keys = `UltimateStage`
  names in lower case.

## Stages and timings (server → client)

Every cast starts with `CAST` sent by `sendTimed(CAST, at, direction, index, 0, a, b, c, d, e)`; clients derive
everything between stages from these numbers with the ability's **pure timeline class** in `ultimate/core`
(shared by server and client, unit-tested). Times are ticks unless named seconds.

### Ocean God (`OceanTimeline`)
- `CAST`: at = wave start S (ground, centre of its width), direction = E − S (unnormalised: heading × length),
  index = seed (int), a = awaken ticks, b = gate ticks, c = travel ticks (full length), d = width, e = height.
- S = target − heading × length × 0.6; heading = caster → target, horizontal.
- `OCEAN_AWAKEN` (t 0, caster's feet), `OCEAN_GATE` (t a, gate centre = S + up·height·0.9), `OCEAN_SURGE` (t a+b;
  index = extra crest layers 0..2 rolling `OceanWave.FRONT_DEPTH` apart behind the first, from the Tidal Breaker),
  `OCEAN_BREAK` (when the front stops: end or an obstacle ≥ 3 blocks high across its middle; at = front position;
  value = collapse radius, index = collapse ticks) — may come before the planned end, clients then freeze the
  front there; the crash comes `OceanTimeline.crashDelay(index)` ticks later; `OCEAN_JET` ×n (index = jet, value =
  radius) during the collapse; `SHATTER_LAUNCH` + the cascade's `SHATTER_HIT`s for the big bubbles the crash flings
  out (cascade bubbles of kind `OCEAN_GOD`); `SETTLE`; `END`.
- Front position at tick t of travel: S + (E − S) × smoothstep-free linear t/c (`OceanTimeline.front`,
  `OceanWave.frontDistance` with the stop).

### Gate of a Thousand Bubbles (`ThousandGatePlan`)
- `CAST`: at = caster eye, direction = target − eye (unnormalised), index = seed (int), a = pattern ticks,
  b = charge ticks, c = large portals, d = small portals, e = area radius.
- `ThousandGatePlan.plan(seed, eye, yaw, target, patternTicks, chargeTicks, large, small)` → portals (centre,
  facing, radius, large/small, open tick — large ones first, then small, never all at once) and the pattern
  schedule SINGLE → BARRAGE → SPIRAL → RAIN → (CHARGE) → JUDGMENT. Pure and deterministic: server and clients
  compute the same portals. Owned by WP-B, committed first.
- `GATE_PATTERN` (index = `GateMode` ordinal), `GATE_CHARGE`, `GATE_JUDGMENT` (index = shots). Shots are real
  `RangerProjectileEntity`s with the six visuals above; the Judgment's shots gather (held near their portals) and
  are loosed together.

### Heaven's Drop (`HeavenTimeline`)
- `CAST`: at = area centre (ground), direction = up, index = seed, a = dome ticks, b = align ticks, c = waves,
  d = wave ticks, e = divine form ticks.
- `HEAVEN_DOME` (value = dome radius; dome centre = at + up·domeHeight), `HEAVEN_ALIGN`, `HEAVEN_WAVE` ×waves
  (index = wave) each followed by **one** `UltimatePlanPayload` on `CHANNEL_METEORS`: records of
  `METEOR_FIELDS` = 8 floats: x, y, z (landing on the ground), size (0 small, 1 medium, 2 large, 3 special),
  spawn tick, impact tick (cast ticks), radius, variant (0..3). Clients draw marks from spawn, the fall, and time
  the impact themselves; the server applies damage at the impact tick (no entities). Large ones: impact − spawn ≥
  `largeWarningSeconds`.
- `HEAVEN_DIVINE_FORM` (value = radius, index = form ticks), `HEAVEN_DIVINE_FALL` (value = fall seconds),
  `HEAVEN_DIVINE_IMPACT` (value = blast radius), `SETTLE`, `END`.

### Hands of the Abyss (`HandsTimeline`)
- `CAST`: at = area centre, direction = up, index = seed, a = mark ticks, b = grasp ticks, c = clutch ticks,
  d = area radius, e = hands.
- `HANDS_MARK` (index = hands, value = radius), then the hands are **entities** (below); `HANDS_CLUTCH` (value =
  radius), `HANDS_CRUSH` (value = radius), `SETTLE`, `END`.
- The dark circles: one `UltimatePlanPayload` on `HandsTimeline.CHANNEL_MARKS` (1) per wave of grasps (the cast's
  first, then each batch of newcomers), records of `HandsTimeline.MARK_FIELDS` (6) floats: x, y, z (the ground the
  hand rises from), circle radius, role (`HandRole` id), the cast tick it rises at.

## The abyss hand entity (WP-A server, WP-D model and renderer, WP-C liquid layers)

`ultimate/entity/AbyssHandEntity`, type `bubblegun:abyss_hand`, registered in `UltimateEntities`. A non-living
entity with a real hitbox (about 1.8 × 5.0 blocks × `scale`), no gravity, moved by the server only; it can be hurt
(`hands.handHealth`): at 0 it breaks, lets go and dissolves. Tracked data (public static accessors):

| field | type | meaning |
|---|---|---|
| `CAST_ID` | int | the cast it belongs to |
| `ROLE` | byte | 0 grip, 1 twin left, 2 twin right, 3 rising, 4 crushing left, 5 crushing right, 6 cage |
| `ACTION` | byte | 0 emerge, 1 idle, 2 grab, 3 hold, 4 lift, 5 slam, 6 throw, 7 clash, 8 clutch raise, 9 clutch close, 10 sink, 11 break |
| `ACTION_START` | int | the entity's `age` when the action began (animation time = age − start + tickDelta) |
| `TARGET` | int | entity id held or reached for, −1 for none |
| `SCALE` | float | size (1.0 ≈ 5 blocks tall) |

Yaw: facing its target (or the centre). The server moves the entity itself for the big motions (up through `lift`,
down into the ground through `slam`, towards the partner through `clash`, gathering, rising and closing for the
clutch); animations are the hand's gestures on top. Crushing hands (roles 4, 5) immobilise with `hold`. Byte values:
`HandAction`, `HandRole` in `ultimate/core`. Animations (geo, WP-D): `emerge` 0.6 s, `idle` loop, `grab` 0.35 s,
`hold` loop, `lift` 0.8 s, `slam` 0.5 s, `throw` 0.6 s, `clash` 0.5 s, `clutch_raise` 0.8 s, `clutch_close` 0.4 s,
`sink` 1.0 s, `break` 0.8 s. Bones at least: `root`, `wrist`, `palm`, `thumb_0..2`, `index_0..2`, `middle_0..2`,
`ring_0..2`, `pinky_0..2`, plus `shell` (outer translucent liquid layer) and `core` (dark energy spine).

### The hand's model (WP-D, as built)

`geo/ultimate/abyss_hand.geo.json` (+ `.layers.json`), texture `textures/entity/ultimate/abyss_hand.png`, animations
`animations/ultimate/abyss_hand.animation.json` (`animation.ultimate.abyss_hand.<action>`), generated by `python3 -m
tools.ultimate_models.build [--check]` (`tools/ultimate_models/hand.py`). File space: pixels, y up, the ground at 0;
the palm faces -z (the entity's facing), the thumb is on +x: a **right** hand, mirrored in x for the left roles. At
scale 1 the claw tips stand 73 pixels (4.6 blocks) high at rest, nearly 5 blocks with the fingers stretched; the
forearm runs 40 pixels under the ground, so a lifted hand still has an arm. Pivots: `root` (0, 0, 0) on the ground
(sways, leans, rises), `core` and `shell` (the forearm's dark spine and its water) and `splash` (foam where it
leaves the ground) under it; `wrist` (0, 20, 0.5) with its foam `cuff`; `palm` (0, 22, 0.5) with the `eye` (violet
core sphere `orb_core_abyss` at (0, 34, -4)); fingers `<finger>_0..2` pivot at their joints, knuckles at y ≈ 44–47,
the thumb's base at (8.8, 26.5, -1). The held fist closes round `AbyssHandEntity.palm()` (0.8 of the height over the
base, checked by the generator); the server's own moves (the lift, the slam's drop, the clash's swing, the clutch's
gather and rise) are not repeated in the animations, which only gesture on top of them. One-shots hold their last
frame; each starts from the pose its usual predecessor ends in (grab → hold → lift → slam/throw, clutch_raise →
clutch_close), and the renderer blends any other change over 0.15 s. `emerge` starts and `sink` ends 88 pixels down
(all of it under the ground); `break` shrinks every part to nothing. The pure mapping (actions, lengths, roles,
blend) is `client/ultimate/logic/AbyssHandLook`.

The gate projectiles are ranger projectile models (`tools/ranger_weapons/gate.py`, built with `python3 -m
tools.ranger_weapons.build --only gate_lance ...`), each with a `fly` loop; the sigils' icons are
`tools/generate_ultimate_sigils.py [--check]` (64×64, eight frames).

## Sounds (WP-C)

Each ultimate has its own set in `sounds.json`, `ultimate.<id>.<cue>`, for: activation, charge, formation, motion,
impact, secondary blasts, ending; layered (low rumble, water, soap pops, fizz, magical pulses, a bass hit). Volume
and reach checked for multiplayer (attenuation like the existing ultimates).

## Work packages

- **WP-A** (server): Ocean God, Hands of the Abyss, `OceanTimeline`, `HandsTimeline`, `AbyssHandEntity`, tests.
- **WP-B** (server): Gate of a Thousand Bubbles, Heaven's Drop, `ThousandGatePlan`, `HeavenTimeline`, tests.
- **WP-C** (client VFX + sounds): the four abilities' visuals and sounds, liquid layers on the hands, base profiles
  and styles of the six gate projectiles, client intensity setting, CI showcase screenshots of all four.
- **WP-D** (models): abyss hand (geo + animations + renderer driven by the tracked data), the six gate projectile
  models, the four sigils' item models and textures.
- Main: scaffolding, the choice screen with sealed cards, integration, CI.
