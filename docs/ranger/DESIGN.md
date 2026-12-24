# Класс Стрелка (Ranger): общий контракт

Этот файл — договор между всеми, кто делает класс: программистами (сервер и клиент), 3D-модельером и дизайнером.
Если что-то нужно поменять в контракте, меняй здесь и пиши об этом в отчёте. Исходное ТЗ — `docs/ranger/SPEC.md`.

Стек (проверено по исходникам): Fabric, Minecraft 1.21.1, Yarn, Java 21. Сборка только в GitHub Actions
(`gradle build` + JUnit); локально компилируется только чистая Java без классов Minecraft. Модели — своя система
`client/geo` (Bedrock geo.json + animation.json, слои, сферы, якоря), эффекты — BubbleFX (`client/fx`, JSON в
`assets/bubblegun/fx/`). Опора — как сделаны воин (`warrior/`, `client/warrior/`) и броня призывателя
(`tools/summoner_armor/`, `client/armor/SummonerArmorGeo`).

## 1. Уже написанный общий код (не переписывать, только дополнять)

- `ranger/core/WeaponCategory` — BOW, CROSSBOW, PISTOL, RIFLE, SNIPER.
- `ranger/core/RangerRarity` — COMMON, UNCOMMON, RARE, EPIC, LEGENDARY, MYTHIC, SUPREME (цвет, свечение, этап).
- `ranger/core/RangerRoster` — 50 оружий: id, категория, редкость, этап, порядок. **Единственный источник id.**
- `ranger/core/RangerAction` — действия клиента; `ranger/core/RangerEvent` — события для анимаций/звуков.
- `ranger/net/RangerInputPayload` (C2S), `RangerStatePayload` (S2C своё состояние), `RangerEventPayload` (S2C всем).

## 2. Арсенал (id → облик → механика)

Этапы и редкости — в `RangerRoster`: порядок 1 Common/1, 2 Uncommon/1, 3 Uncommon/2, 4 Rare/2, 5 Rare/3,
6 Epic/3, 7 Epic/4, 8 Legendary/4, 9 Mythic/5, 10 Supreme/5.

Политика патронов: `BASE` — только базовые патроны семьи; `ANY` — любые совместимые; `INNATE` — свой снаряд,
расходует базовые патроны семьи (особые патроны не применяются).

### Луки (семья ARROW, натяжение = заряд)
| id | облик | механика | режимы | патроны |
|---|---|---|---|---|
| bubblewood_bow | дерево с мыльными вставками, полупрозрачная тетива, пузырьки в рукояти, тетива светлеет при натяжении | попадание ставит мыльную метку (ranger_mark, 4 с) | charged | ANY |
| serpent_longbow | изогнутая змея, бирюзовая чешуя, светящийся наконечник, дуга энергии на полном заряде | полный заряд — стрела мягко доворачивает к ближайшему врагу в конусе 25° | charged | ANY |
| rainbow_recurve | переливающийся корпус, радужные нити, пузырьки | полный заряд — стрела делится на 5 радужных снарядов веером | charged | ANY |
| frostfoam_bow | ледяные кристаллы, голубое/серебро, замороженные пузырьки | попадание оставляет морозную зону 3 блока на 4 с (замедление II) | charged | ANY |
| ember_bubble_bow | оранжево-красная энергия, камеры с раскалённой жидкостью, светящаяся тетива | попадание — огненная пузырьковая вспышка r=2 (поджог 3 с) | charged | ANY |
| hydra_splitter | три энергетические ветви, ядро, три сегмента тетивы | три стрелы: прямая и две по дугам, сходятся у цели | charged | ANY |
| abyssal_eclipse_bow | тёмно-фиолетовый, чёрный металл, бирюза, полупрозрачная тетива | попадание открывает разрыв на 2 с: тянет и режет (1 урон/0,5 с) | charged | ANY |
| celestial_starbow | бело-золотой, парящие звёздные кристаллы | полный заряд — звёздный след и 3 звезды падают на цель с неба | charged | ANY |
| draconic_annihilator | крупная чешуя, драконья голова в центре, красно-золотое ядро | полный заряд — драконий энергоснаряд (пробивает 4, огненный след, взрыв r=3) | charged, special | ANY |
| bubble_singularity_bow | кольца энергии, радужная сердцевина, тёмно-синий и золото, парящие кристаллы | полный заряд — сингулярность: 2 с притягивает (r=6), затем взрыв r=4 | charged, special | ANY |

### Арбалеты (семья BOLT; взвод → закладка болта → выстрел → возврат механизма)
| id | облик | механика | режимы | патроны |
|---|---|---|---|---|
| foam_repeater | компактный, пузырьковый магазин сверху, последовательная подача | магазин 6, очередь мелких пенных болтов (быстрая подача) | single, burst | ANY |
| twinshot_crossbow | две направляющие, два механизма, два индикатора | 2 болта: по очереди или одновременно (режим) | single, burst(=оба сразу) | ANY |
| hydra_crossbow | три направляющие, головы гидры | три болта по разным траекториям | single, spread | ANY |
| bubble_harpoon | усиленный, крупный пузырьковый наконечник, энергетический трос | гарпун на тросе: тянет мелких (≤20 hp) к игроку, по блоку — подтягивает игрока | single | INNATE |
| frostbite_launcher | серебристый, ледяные механизмы, синие вставки | ледяной болт — морозный взрыв r=3 (замедление III, 3 с) | single | ANY |
| explosive_foam_crossbow | толстая направляющая, камера нестабильной пены, оранжевые индикаторы | липкий пенный снаряд, взрыв через 1,5 с r=3 (блоки не ломает) | single, explosive | ANY |
| chain_reaper | цепные сегменты, тёмный металл, фиолетовая энергия | от попадания цепи бьют до 3 ближайших целей в 6 блоках | single | ANY |
| phantom_bolt | полупрозрачный корпус, светящиеся элементы, энергоподача | болт проходит сквозь 5 врагов, урон −10 % за каждого | single | ANY |
| bubble_beast_launcher | живая пузырьковая камера, глазки, подвижные части | вылетает пузырьковое существо: гонится 6 с, взрывается пеной r=2.5 | single | INNATE |
| draconic_cataclysm | массивная драконья конструкция, энергокамеры, ядро, сложный взвод | огромный болт; после попадания делится на 8 снарядов | single, charged, special | ANY |

### Пистолеты (семья BUBBLE; затвор/механизм, извлечение/убирание)
| id | облик | механика | режимы | патроны |
|---|---|---|---|---|
| soapshot | компактный, прозрачная камера с раствором, голубые вставки | мыльные пули, магазин 12 | single | ANY |
| bubble_revolver | вращающийся барабан на 6, металл, пузырьковые камеры | каждая камора — свой тип пузыря по кругу (обычный, отскок, липкий, взрывной, ледяной, электрический) при обычных патронах | single | ANY |
| double_trouble | две камеры (оранжевая и голубая), крупный | два мощных выстрела подряд (2 ствола), потом перезарядка | single | ANY |
| foamstorm | маленький корпус, большая пузырьковая камера, индикаторы | очереди по 4, магазин 24 | burst, auto | ANY |
| venom_popper | зелёно-фиолетовый, полупрозрачная камера, странный наконечник | пузыри оставляют ядовитое облако r=1.5 на 3 с | single | ANY |
| magma_pop | красно-оранжевая камера, термодетали, светящиеся вентиляции | раскалённые пузыри: огненный всплеск r=1.5, поджог | single | ANY |
| portal_pistol | два вращающихся кольца, сине-фиолетовый, энергоцентр | в точке попадания портал на 1 с, из него второй выстрел в ближайшего врага | single | ANY |
| jellyfish_blaster | купол, подвижные щупальца, голубое электричество | электрические пузыри цепляют до 2 доп. целей (шок) | single, auto | ANY |
| mimic_maw | живое существо-пистолет, пасть, глаза, пузырьковое ядро | каждый 5-й выстрел — пузырьковый мимик-снаряд, бросается на ближайшего | single | ANY |
| sovereign_handcannon | золото, тёмно-синий, радужное ядро, парящие детали | заряженный выстрел — гигантский пузырь, через 1 с 4 импульса r=4 | single, charged, special | ANY |

### Автоматические и штурмовые винтовки (семья BUBBLE; затвор, магазин, подача, режимы)
| id | облик | механика | режимы | патроны |
|---|---|---|---|---|
| bubble_carbine | компактный, пузырьковый магазин, голубая энергия | стабильный автомат, магазин 30 | single, auto | ANY |
| foamstorm_ar | длинный корпус, вентиляция, прозрачный магазин | высокая скорострельность, небольшой разброс | burst, auto | ANY |
| serpent_assault_rifle | изогнутые элементы, чешуя, бирюзовое ядро | пули ставят ядовитую метку (стакается до 5) | single, burst, auto | ANY |
| frostline | бело-голубой, морозные камеры, кристаллы | серия попаданий по цели наращивает замедление до IV | auto | ANY |
| emberstorm | красно-золотой, раскалённая камера, каналы | каждое 6-е попадание по цели — огненный всплеск | burst, auto | ANY |
| tri_bubble_rifle | три различимые камеры | режимы: одиночный крупный пузырь / очередь / веер из 5 | single, burst, spread | ANY |
| arc_jelly_rifle | фиолетово-голубой, пульсирующая камера, подвижные разрядники | цепной разряд на 2 цели от каждого попадания | auto | ANY |
| hivebreaker | пузырьковая камера, сегментированный магазин, насекомые элементы | каждый 8-й выстрел — пузырьковая пчела (наводится, 4 с) | single, auto | ANY |
| draconic_assault | тёмный металл, чешуя, энергоядро | шкала энергии от попаданий; полная — 6 с усиленной стрельбы (+50 % урона, огненные пули) | burst, auto, special | ANY |
| chaotic_bubble_rifle | тёмно-фиолетовый, радужные каналы, парящие детали, сердцевина | каждый выстрел — случайный тип хаоса (доп. снаряды, взрыв, цепь, мини-существо) из таблицы весов | auto, special | ANY |

### Снайперские винтовки (семья PEARL; тяжёлый подъём, оптика, затвор)
| id | облик | механика | режимы | оптика |
|---|---|---|---|---|
| pearlshot | длинный корпус, жемчужные детали, простая оптика | точные одиночные, затвор | single | простая (крест) |
| frostbite_sniper | морозная поверхность, кристаллический прицел | попадание — ледяной взрыв r=2.5 | single | кристаллическая |
| venom_longshot | зелёно-фиолетовый, прозрачная камера, странный прицел | ядовитая метка на 10 с (+15 % урона по цели) | single | органическая |
| bubble_rail | длинный энергоканал, парящие кольца, сердечник | заряд 1,5 с: рельсовый пузырь пробивает всех на линии 64 блока | charged | энергетическая |
| portal_piercer | двойная оптика, портальные кольца | снаряд уходит в портал и выходит над/за целью (бьёт в спину) | single | двойная |
| celestial_longbow_rifle | гибрид с плечами лука, механическая оптика, бело-золотой | заряженный выстрел — звёздный снаряд со звездопадом | charged | звёздная |
| abyssal_executioner | тёмное серебро, фиолетовое, массивный | попадание — пространственный разрез вокруг цели (урон по области 1 с) | single, charged | бездны |
| draconic_obliterator | огромный, драконья голова, красно-золотое ядро | мощный энергоснаряд с огненным следом, пробивает 3 | single, charged, special | драконья |
| timebreaker | тёмно-синий, золотые кольца времени | временная метка: через 2 с повтор урона 60 % импульсом | single | часовая |
| bubble_singularity_cannon | массивный, парящие пузырьковые ядра, тёмно-синий/золото/радуга, огромная оптика | заряд — сингулярность: воронка, притяжение, вращающиеся кольца, накопление 2,5 с, радужный взрыв r=6 | charged, special | сингулярная |

## 3. Боеприпасы (id предмета → совместимые категории)

Семьи: ARROW (луки), BOLT (арбалеты), BUBBLE (пистолеты и винтовки), PEARL (снайперские).
Базовые: `foam_arrow` (BOW), `reinforced_bolt` (CROSSBOW), `standard_bubble_ammo` (PISTOL, RIFLE),
`dense_pearl_round` (SNIPER).

Особые патроны — это **пузырьковые заряды**, которые надеваются на снаряд любого совместимого оружия. Они
расходуются вместо базового патрона.

| id | эффект | категории |
|---|---|---|
| frost_bubble_ammo | замедление, ледяной след, морозный взрыв | все |
| ember_bubble_ammo | поджог, огненный всплеск | все |
| venom_bubble_ammo | яд (существующий soap_venom), ядовитый след | все |
| electric_bubble_ammo | шок (существующий shocked), 1 прыжок разряда | все |
| abyssal_ammo | фиолетовый пространственный след, маленький разрыв | все |
| celestial_ammo | звёздный след, +10 % крит. шанса | все |
| bouncing_bubble_ammo | 3 рикошета | PISTOL, RIFLE, CROSSBOW |
| piercing_bubble_ammo | +3 пробития | BOW, CROSSBOW, RIFLE, SNIPER |
| splitter_bubble_ammo | делится на 3 при попадании | BOW, CROSSBOW, PISTOL, RIFLE |
| homing_bubble_ammo | самонаведение | BOW, PISTOL, RIFLE |
| explosive_bubble_ammo | взрыв r=2 (блоки не ломает) | CROSSBOW, RIFLE, SNIPER, PISTOL |
| sticky_bubble_ammo | прилипает, лопается через 1 с | PISTOL, RIFLE, CROSSBOW |
| gravity_bubble_ammo | 1 с притягивает врагов r=4 | CROSSBOW, SNIPER |
| rainbow_ammo | цвет и эффект меняются по кругу (лёд → огонь → яд → ток) | все |
| phantom_ammo | проходит сквозь 4 цели и блоки толщиной 1 | BOW, CROSSBOW, SNIPER |
| chain_lightning_ammo | цепной разряд на 3 цели | PISTOL, RIFLE, CROSSBOW |
| bubble_bee_ammo | выпускает пузырьковую пчелу | PISTOL, RIFLE, CROSSBOW |
| jellyfish_ammo | превращается в медузку (жалит 3 с) | PISTOL, CROSSBOW, RIFLE |
| foam_hound_ammo | пёс из пены: гонится, прыгает, взрывается облаком | CROSSBOW, RIFLE |
| hydra_burst_ammo | делится на 3 головы гидры с наведением | BOW, CROSSBOW, RIFLE |
| bubbleception_ammo | пузырь со снарядом внутри: лопнув, выпускает второй | PISTOL, RIFLE, SNIPER |
| gunshot_bubble_ammo | попав, выпускает 4 мини-пузыря, они добивают | PISTOL, RIFLE |
| soapworm_ammo | мыльный червь ползёт по земле 4 с и кусает | CROSSBOW, RIFLE, SNIPER |
| recursive_bubble_ammo | делится на 2, потом ещё раз (до 3 поколений, ≤ 7 снарядов на выстрел) | BOW, PISTOL, RIFLE |
| bubble_barrage_ammo | один выстрел — залп из 8 мелких пузырей | PISTOL, RIFLE, CROSSBOW |
| mimic_projectile_ammo | мимик-снаряд бросается на ближайшего | PISTOL, CROSSBOW |
| bubble_arsenal_ammo | раскрывается в 3 мини-копии оружия, каждая стреляет 3 пузырями | RIFLE, SNIPER, CROSSBOW |

Ограничения, общие для всего: на одного игрока одновременно не больше 24 живых снарядов-«существ» (пчёлы, псы,
медузы, черви, мимики, головы гидры, мини-оружие) и 6 долгих полей (зоны, облака, разрывы, сингулярности, метки);
мгновенные поля (до 20 тиков: огненные всплески, порталы) считаются отдельно, не больше 12, и долгие не вытесняют.
Одним выстрелом — не больше 6 существ, игроком — не больше 8 существ в секунду. Деления ограничены поколениями и
бюджетом выстрела: всего снарядов за жизнь выстрела не больше, чем у одной его пули со всеми делениями (или чем он
выпустил сам), а с рекурсивными пузырями — не больше 7 при любом оружии. Сверх лимита — самые старые исчезают с
хлопком. Урон считает только сервер, один источник урона на попадание. Повторный удар по той же цели тем же снарядом —
не раньше 10 тиков (жертвы цепи этим снарядом тоже). Блоки ничего не ломает. Самонаведение, существа, взрывы, поля и
цепи бьют только врагов (`RangerHits.isFoe`: не свой транспорт и наездники, не приручённые животные и не ездовые с
хозяином, не стойки для брони, не жители и торговцы, не созданные игроком големы, не игроки без PvP или в творческом
режиме); прямое попадание может задеть и их (кроме своих). При выборе цели первыми идут мобы, нацеленные на
владельца, затем монстры. Ожидание выстрела, кулдаун особой атаки и клин помнятся по id оружия при смене слота.

## 4. Атрибуты (регистрируются в `ModAttributes`, добавляются игроку в `PlayerEntityMixin`)

`ranged_damage` (множитель, 1), `ranged_crit_chance` (доля, 0.04), `projectile_velocity` (×1), `reload_speed` (×1),
`draw_speed` (×1), `accuracy` (×1, делит разброс), `projectile_penetration` (+0), `ammo_efficiency` (шанс не
потратить, 0..0.9), `special_ammo_damage` (×1), `charged_shot_damage` (×1). Крит — ×1.75 урона с отдельным
звуком и вспышкой (событие CRITICAL).

## 5. Код: раскладка и ответственность

Сервер и общий код (**coder-core**):
- `ranger/core/*` — чистая Java без Minecraft: `RangerWeaponSpec`, `RangerSpecs` (50 спецификаций),
  `AmmoKind` (27+4 боеприпаса, совместимость, модификаторы), `FireController` (машина состояний: курок, очередь,
  автомат, натяжение/заряд, взвод, магазин, перезарядка, клин, кулдауны), `ShotPlan` (сколько снарядов, углы,
  модификаторы: оружие + патрон + режим + заряд), `RecoilProfile` (числа отдачи на оружие для клиента),
  `SpreadModel`, `SplitBudget`. Покрыть JUnit-тестами (`src/test/java/.../ranger/`).
- `ranger/*` — предметы (`RangerWeaponItem`, `RangerAmmoItem`, `RangerItems`), компоненты стака
  (`RangerComponents`: магазин, режим, выбранный патрон), `RangerCombat` (серверный тик игрока), сущности
  (`RangerProjectileEntity`, `RangerFieldEntity`, `RangerCritterEntity`, `RangerEntities`), способности
  (`ranger/ability/*`), статус-эффекты, урон (damage type `bubblegun:ranger_shot`), атрибуты, сеть
  (`RangerNetworking`), звуки (`RangerSounds` — регистрация событий из §7), броня (`RangerArmorTier`,
  `RangerArmorItem`, `RangerSetBonus`, 6 сетов), рецепты, теги, лут, переводы (ru_ru и en_us), README.

Клиент (**coder-client**):
- `client/ranger/*`: `RangerClient` (регистрации), `RangerInput` (ЛКМ — огонь, ПКМ — прицел, R — перезарядка
  (клавиша способности швабры), V — режим, B — патроны, N — осмотр, G — особая атака), локальное предсказание
  через тот же `FireController`, `RangerFirstPerson` (рендер оружия в первом лице поверх `HeldItemRendererMixin`:
  экип/убирание, покой, бег, прицеливание, отдача пружинами по `RecoilProfile`, осмотр, руки игрока к якорям
  `grip_r`/`grip_l`), `RangerWeaponAnimator` (реализация `GeoArmorRenderer.Animator`), `RangerScope` (оптика:
  затемнение, свои сетки по типам из §2, индикатор заряда, вход/выход), `RangerHud` (патроны, режим, заряд,
  перезарядка, энергия), позы рук в третьем лице, рендеры снарядов/полей/существ, BubbleFX-эффекты
  (`tools/ranger_fx.py` → `assets/bubblegun/fx/ranger/*.json`), синтез звуков (`tools/generate_ranger_sounds.py`),
  доработка `AnimationController` (прокрутка анимации по параметру — для натяжения тетивы и заряда) с тестами.

Модели и анимации (**model-3d-designer**): `tools/ranger_weapons/` (geometry, parts, builders по категориям,
animations, build) → `assets/bubblegun/geo/ranger/<id>.geo.json` + `.layers.json`,
`assets/bubblegun/animations/ranger/<id>.animation.json`, `assets/bubblegun/models/item/<id>.json`
(`builtin/entity` + display), `blockbench/ranger/<id>.bbmodel`; снаряды и существа в `geo/ranger/projectile/`.
Позже — 6 сетов брони стрелка (`tools/ranger_armor/`, как броня призывателя).

Облик (**model-designer**): `tools/ranger_weapons/palette.py` (палитры 50 оружий), `paint.py` (материалы
оружия), `docs/ranger/LOOK.md` (концепты), иконки патронов (31), рамки редкостей, сетки оптики
(`textures/gui/ranger/scope_*.png`), HUD-текстуры, концепты и палитры 6 сетов брони; позже — иконки оружия
рендером с моделей (как `tools/summoner_armor/icons.py`).

Проверка (**code-tester**): ревью, тесты, CI, план проверки в игре.

## 6. Контракт моделей и анимаций

- Модель `bubblegun:ranger/<id>`, текстура `bubblegun:textures/item/ranger/<id>.png`, слои `geo/ranger/<id>.layers.json`.
- Файловое пространство Bedrock: пиксели, y вверх, **ствол/полёт стрелы — к −z**, основная рукоять в точке
  (0, 0, 0) (кость-якорь `grip_r` с pivot там). Луки держатся вертикально: тетива вдоль y, стрела вдоль −z.
  Размеры: пистолет 9–14 px в длину, винтовка 24–32, снайперская 32–44, лук 22–34 px в высоту, арбалет 18–28.
- Обязательные кости-якоря (пустые, только pivot): `grip_r`, `grip_l` (опорная рука; у луков на тетиве — её
  анимирует натяжение), `muzzle` (откуда летит снаряд, вспышка), `eject` (гильза/брызги у затворных). Для
  оптики — `scope_eye` (куда смотрит глаз при прицеливании).
- Механизмы (по необходимости): `string`, `string_top`, `string_bottom`, `limb_top`, `limb_bottom`, `arrow`
  (наложенная стрела/болт; видимость — масштабом), `slide`, `bolt`, `bolt_handle`, `hammer`, `trigger`,
  `cylinder`, `magazine`, `mag_round_<n>`, `feeder`, `crank`, `barrel_<n>`, `chamber_<n>`, `scope`, `lens`,
  `mode_light_<n>`, `charge_<n>`, `jaw`, `eye_<n>`, `tentacle_<n>`, `ring_<n>`, `float_<n>`, `orb_<n>`
  (сферы), `core`. Материалы — по именам, как у брони призывателя: `channel_*`, `crystal_*`, `pearl_*`,
  `film_*`, `glow_*`, `eye_*`, `membrane_*`, `orb_*` (сфера), `inclusion_*`; LOD — для мелочи.
- Анимации `animation.ranger.<id>.<name>`, обязательные: `idle`, `equip`, `unequip`, `fire`, `reload`,
  `inspect`. По механике: `draw` (луки, длина ровно 1.0 с — прокручивается по натяжению 0..1), `charge`
  (длина 1.0 с, прокрутка по заряду), `fire_charged`, `reload_empty`, `cock` (арбалеты: взвод + закладка),
  `empty` (щелчок пустого), `jam`, `mode_switch`, `special`, `critical`, `sprint` (мелкая механика во время
  бега, необязательно). Анимации двигают только механизмы и `grip_l`; положение оружия в руке, отдачу,
  прицеливание, бег и покачивания делает код (`RangerFirstPerson`) по `RecoilProfile` и `RangerWeaponSpec`.
- Item model JSON с `display` для gui, ground, fixed, thirdperson_righthand/lefthand, firstperson (первое лицо
  всё равно рисует код).

### 6.1. Как это сделано (генератор `tools/ranger_weapons/`, дополнения к контракту)

Запуск: `python3 -m tools.ranger_weapons.build [--only id ...]`; превью настоящими шейдерами —
`python3 -m tools.ranger_weapons.preview.preview [--only ...] [--pose draw@0.5] [--sheets] [--hands]
[--projectiles]`; листы — `docs/ranger/previews/{bows,crossbows,pistols,rifles,snipers,projectiles,display}.png`.

**Корень и слои.** Корень модели — кость `weapon` (pivot 0,0,0), статичный корпус — `body` (у луков `riser`).
Материал выбирается по кубу, слой — по кости: часть (`Part`) кладёт кубы особых материалов в дочернюю кость
с префиксом слоя, которая двигается вместе с ней: `pearl_<кость>` (pearl, rainbow), `crystal_<кость>` (crystal,
ice, lens, inclusion — iridescent), `film_<кость>` (film, bubble — iridescent), `channel_<кость>`,
`glow_<кость>` (glow, magma, светящаяся тетива — emissive), `eye_<кость>`, `membrane_<кость>` (emissive),
`liquid_<кость>` (jelly, venom_glass, string — translucent). Остальное — cutout (правило `"*"`). Сферы:
`orb_*` — мыльные пузыри цвета `orb_tint` палитры, `orb_core_*` — энергоядра цвета `energy`. LOD: `fine_*`
(насечки, жалюзи) пропадают дальше 20 блоков.

**Дополнительные кости-механизмы** (к списку выше):
- арбалеты: `limb_l`, `limb_r` (плечи дуги, поворот по y у направляющей), `string_l`, `string_r` (половины
  тетивы; у кости есть поворот покоя, куб лежит вдоль её локального x — растяжение тетивы это масштаб по x),
  `string` (центр тетивы на защёлке, несёт `arrow`), `latch` (защёлка), `cover` (крышка жёлоба), `crank`
  (`crank_1`) — ворот/рычаг взвода, `feeder` — подача, `magazine`/`mag_round_<n>` у многозарядных; лишние
  банки (двухзарядный) — суффикс `_1`: `limb_l_1`, `string_1`, `arrow_1`...;
- огнестрел: `selector` (переводчик огня, рядом `mode_light_<n>`), `crane` (откидная рама барабана револьвера),
  `breech` (переламывающийся блок стволов), `latch` (рычаг перелома), `hammer_1` (второй курок);
- живые и особые: `jaw_<n>` и `head_*` (головы гидры), `petal_<n>` (лепестки раструба), `prong_<n>`
  (разрядники), `mandible_<n>`, `wing_<n>`, `chain_<l|r>_<n>` (звенья цепей), `blade` (штык), `gear`, `cradle`,
  `scope_upper` (вторая оптика), `arc` (дуга энергии змеиного лука), `riser`, `prong`.
- `eject` есть у всех пистолетов и винтовок (у револьвера — у барабана, у двустволки — у казённика); у луков и
  арбалетов его нет.

**Договорённости анимаций** (что должен знать `RangerWeaponAnimator`):
- Лук: в модели стрела `arrow` видна, но `draw` при прогрессе 0 прячет её (масштаб 0) и проявляет к 0.14. Пока
  лук в руке, слой `draw` всегда привязан к натяжению (0 — тетива в покое); `fire` (неполное натяжение) и
  `fire_charged` (полное) начинаются из натянутой позы — запускать их в момент, когда натяжение сброшено в 0.
  `reload` — накладывание новой стрелы (рука к колчану), в конце стрела снова скрыта до натяжения.
  Необязательный цикл `draw_hold` (длина 0,5 с, loop) — то, что лук делает, пока его держат на полном
  натяжении: `RangerWeaponAnimator` играет его слоем `pull_hold` поверх `draw` с весом
  `(натяжение − 0,8) / 0,2` (0 до 80 % натяжения, 1 на полном). Есть у Divine Tidebreaker: дрожь всего лука
  (`weapon`, ±0,8°/±0,08 px каждые 0,025 с), вихрь ядра `core` — оборот за 0,5 с, мерцание тетивы и плёнок.
- Divine Tidebreaker (`bows.divine_tidebreaker`, формы — `tidal.py`): стрела продета сквозь Abyssal Core —
  `core` (вихрь, вращается вокруг оси стрелы, pivot `(0, 2.2, -3.5)`) внутри сферы `orb_abyss_shell`, в нём
  `orb_core_abyss`; `muzzle` — перед ядром `(0, 2.2, -5.7)` (`BowShape.muzzle_z`). Гребни волн `wave_top`,
  `wave_bottom` (pivot у корня гребня в плече), плёнки в их «трубах» `veil_top`, `veil_bottom`, кольца
  `ring_0` (вода), `ring_1` (фиолетовый свет). Стрела собирается при натяжении из частей `arrow_shaft`
  (растёт от тетивы вперёд, 0,08→0,42), `arrow_fletch` (0,2→0,45), `arrow_head` (0,4→0,72, с «наплывом»),
  `arrow_spiral` (0,62→0,9); на полном натяжении наконечник стоит в вихре ядра.
- Арбалет: в покое взведён и заряжен. `fire`, `fire_charged` и `critical` держат последний кадр
  (`hold_on_last_frame`) — тетива спущена, болта нет, пока не сыграет `cock` (взвод + закладка, начинается из
  спущенной позы) или `reload` (полный цикл: открыть крышку — вложить болт — натянуть — закрыть). При их запуске
  код снимает слой выстрела. `charge` (заряд у Draconic Cataclysm) перетягивает дугу дальше взведённой.
- Огнестрел: `fire` пистолета 0.3 с, винтовки 0.16 с (подходит для автомата), у снайперских с продольно-скользящим
  затвором (`bolt_handle` поднимается на 65°) `fire` длится 1.1 с и включает передёргивание затвора рукой
  (рукоять по кругу: вверх — назад — вперёд — вниз); `reload_empty` дольше `reload` и включает затворную задержку;
  `jam` — затвор застревает на полпути и передёргивается; `empty` — щелчок курка; `inspect` — проверка патронника и
  магазина, флип крышки линзы.
- Длины: `draw` и `charge` — ровно 1.0 с; `idle` — 6 с, цикл без рывка; прочие — 0.3–3.2 с.
- Скрытие масштабом (значение 0) используют только `arrow*`, `magazine` (во время смены), `mag_round_*`,
  `charge_*`, `mode_light_*`, `eye_*` (моргание), `arc`, `glow_string_*`.

**Снаряды и существа** (`geo/ranger/projectile/<name>`, текстуры `textures/entity/ranger/<name>.png`,
анимации `animation.ranger.projectile.<name>.<anim>`): летят к −z, центр в начале координат; существа стоят на
земле (y 0) мордой к −z. `foam_arrow`, `bolt`, `bubble_round`, `pearl_round`, `harpoon`, `dragon_bolt`, `star`,
`hydra_head`, `arsenal_gun`, `singularity_core`, `portal_ring`, `bubble_bee`, `jellyfish` — `fly` (цикл); плюс
`bubble_bee.sting`, `jellyfish.sting`, `hydra_head.bite`, `arsenal_gun.fire`, `singularity_core.collapse`,
`portal_ring.open`; `foam_hound` и `bubble_beast` — `idle`, `run`, `jump`, `burst`; `soapworm_head` —
`crawl`, `bite`; `soapworm_segment` — `crawl`; `mimic` — `hop`, `bite`; `tidebreaker_spear` (копьё полного
натяжения Divine Tidebreaker, 12 px, в игре ×2 по спеке) — `fly`: тело `body` медленно вращается, вихрь `vortex`
и `vortex_1` крутятся навстречу, спиральные струи `current_<n>` бегут вдоль, стержень `rod` пульсирует, хвостовые
ленты `ribbon_<n>` качаются. Свой снаряд лука (`shot/divine_tidebreaker`) — то же копьё без украшений
(`tidal.spear(rich=False)`): клиент рисует его и для полного натяжения, `tidebreaker_spear` — запасная модель.
Шесть снарядов Врат тысячи пузырей (`tools/ranger_weapons/gate.py`, палитры `palette.EXPANSION_PALETTES`):
`gate_lance`, `gate_prism_orb`, `gate_abyss_sphere`, `gate_foam_bomb`, `gate_homing_bubble`, `gate_cluster_bubble` —
у каждого цикл `fly`.

**Свой снаряд у каждого оружия** (`tools/ranger_weapons/shots.py`): модель `ranger/projectile/shot/<id>`
(`geo/ranger/projectile/shot/<id>.geo.json` + `.layers.json`), текстура `textures/entity/ranger/shot/<id>.png`,
анимация `animation.ranger.shot.<id>.fly` (цикл 1 с, файл `animations/ranger/projectile/shot/<id>.animation.json`).
Летит к −z, центр в начале координат; якоря `tail` (откуда шлейф, позади) и `core` (центр). Сложность растёт с
редкостью: Common — простой силуэт без свечения; Uncommon/Rare — светящиеся вставки; Epic — сфера `orb_*` и
кристаллы; Legendary/Mythic — кольца `ring_*`, парящие части `orbit`/`float_*`, `channel`; Supreme — несколько
слоёв колец, ядро `orb_core_*`, парящие кристаллы. Кости анимации: `body` (вращение по оси полёта), `ring_*`,
`orbit`, `float_*`, `heart`, `flare`, `orb_*`, `wing_*`, `jaw`, `tentacle_*_*`, `eye_*`, `head`, `crown`.

**Предмет.** `display` считается по габаритам модели: в слоте — по диагонали стволом вверх-вправо с наклоном к
зрителю, на всю клетку; в рамке — та же картинка со стороны рамки; на земле — горизонтально, ~0.6 блока; в
третьем лице — поворот 180° по y: ствол вдоль поднятой руки, рукоять (`grip_r`) в кулаке; в первом лице — та же
ориентация с доворотом 5° к прицелу (код всё равно рисует своё).

## 7. Звуки

События `bubblegun:ranger.<id>.<kind>`, kind: `fire`, `fire_charged`, `reload`, `equip`, `empty`, `mode`,
`inspect`, плюс по категории: луки — `draw`, `full`, `release`, `whistle`; арбалеты — `cock`, `load`, `close`;
пистолеты и винтовки — `slide`, `mag_out`, `mag_in`; снайперские — `bolt`, `flyby`. Общие для патронов —
`bubblegun:ranger.ammo.<ammo>.hit` и `.fly` у особых, плюс `ranger.hit`, `ranger.crit`. Файлы
`assets/bubblegun/sounds/ranger/...ogg` и `sounds.json` — от coder-client (синтез), регистрация — coder-core.

Кто проигрывает (дополнено coder-client): **звуки оружия играет клиент** по событиям `RangerEvent` (свои — из
предсказания, чужие — из `RangerEventPayload`), чтобы стрелок слышал выстрел сразу и никто не слышал его дважды.
Сервер звуки оружия не проигрывает; на сервере — только звуки там, где снаряды попадают и действуют
(`ranger.hit`, `ranger.crit`, `ranger.explosion`, `ranger.ammo.<ammo>.hit|fly`, `ranger.field.<field>`,
`ranger.critter.<critter>`); по событию `CRITICAL` клиент показывает только вспышку.
Субтитры — по категории и виду (`subtitles.bubblegun.ranger.<category>.<kind>`, `ranger.ammo.hit|fly`,
`ranger.hit`, `ranger.crit`); их ключи в ru_ru/en_us пишет `tools/generate_ranger_sounds.py`.

## 8. Клиент: соглашения (дополнено coder-client)

- **Сеть.** `RangerNetworking` (coder-core) регистрирует типы всех трёх payload'ов в общем init (до клиентского
  — клиент вешает на них приёмники при старте). `RangerEventPayload` уходит игрокам, которые видят стрелка; самому
  стрелку — только `RangerEvent#corrective()` (клиент сам предсказывает остальное через `FireController` и сам
  отфильтровывает корректирующие из предсказания). `RangerStatePayload` — при каждом изменении; клиент сверяет с
  ним предсказание (магазин и режим) и при расхождении в покое начинает предсказание заново.
- **Первое лицо.** Модель рисуется кодом в пространстве файла Blockbench (рукоять в начале координат, y вверх,
  ствол к −z) так, как её видно в Blockbench (ось x файла зеркальна, как у брони). При прицеливании линия прицела
  (`WeaponShape.sight`) ложится на перекрестие: через кость `scope_eye`, если она есть; у лука — вдоль выстрела
  от `muzzle`, сбоку от перекрестия и с наклоном; у остальных — чуть выше самой высокой точки модели по её
  середине среди частей перед глазом. Рукоять при этом стоит в `HoldStyle.eyeDistance` перед камерой, так что
  приклад уходит под камеру, как при упоре в щёку. Руки (`ArmRig`) тянутся к `grip_r` (основная) и `grip_l`
  (опорная: у пистолетов — только при прицеливании, у луков — только у бедра; прицелившись, рука на тетиве уходит
  к щеке, из вида). Как это выглядит у всех 50 стволов — `python3 -m tools.ranger_weapons.preview.first_person`. Положение при прицеливании, отдача,
  бег, дыхание, инерция, осмотр — код (`WeaponPoseSolver`), анимации — только механизмы.
- **Текстуры GUI** (`textures/gui/ranger/`, model-designer, раскладка — `docs/ranger/LOOK.md` §5, §7, §8).
  Сетки прицелов названы по LOOK.md, а не по `ScopeType.id()`: `simple, crystal, organic, energy, double, star,
  abyss, dragon, clock, singularity` (соответствие — `RangerStyles.scopeTexture`, тест проверяет файлы); поверх —
  общий `scope_vignette.png`, всё на квадрате высотой с экран, остальное — чёрное. HUD-листы — 4 текселя на
  GUI-пиксель: `hud_ammo_panel`, `hud_ammo_pips`, `hud_mode_<RangerFireMode.id()>`, `hud_charge_bar`,
  `hud_energy_bar`, `hud_reload` (кадр по прогрессу). `rarity_<RangerRarity.id()>.png` — рамка 72×72 под оружием
  в слоте (у Supreme 16 кадров столбиком: обычные GUI-текстуры не анимируются по `.mcmeta`, кадр выбирает код).
  Если файла нет, код рисует замену сам (`Reticles`, трубу, полосы, подсветку слота).
- **Эффекты.** `assets/bubblegun/fx/ranger/*.json` (`tools/ranger_fx.py`): на каждое из 50 оружий
  `muzzle_<id>`, `trail_<id>`, `hit_<id>` — база категории (её дульный эффект в цветах оружия из
  `RangerLooks`) + слои редкости + подпись оружия (таблица `SIGNATURES` в генераторе); общие `muzzle_charged`,
  `muzzle_energy`, `trail_charged`, `charged_flash`, `crit`, `crit_<rarity>`, `eject`, `empty`, `jam`,
  `mode_switch`, `reload_done`, `special`, `equip`, `charge_1..3`, `charge_full`, `draw_full`, `charge_cancel`,
  `split`, `trail_<style>`, `hit_<style>`, `field_<kind>`, `critter_trail`, `critter_pop`, `pop`. Эффекты оружия
  несут свои цвета и играются без тонировки; стихия или особый патрон (`RangerStyles.layer`) — второй слой
  `trail_<style>`/`hit_<style>` поверх; на низком качестве вторые слои не играются. Экранные эффекты (тряска,
  аберрация, рябь) — в полную силу только у полного заряда (`FxParams.strength`).
- **Почерк выстрела** (`RangerShotLooks`, чистая логика — `ShotLooks`). Снаряд рисуется моделью оружия
  `ranger/projectile/shot/<id>` с циклом `animation.ranger.shot.<id>.fly`, если файл есть и форма снаряда —
  своя для оружия (`visual()` или `fullChargeVisual()` спеки); иначе — заменой формы из `ProjectileModels`,
  тонированной цветом оружия. Размер растёт с редкостью (+3 % за ступень), с Rare — bloom, заменители с Rare
  пульсируют, с Epic вращаются; у своих моделей с Mythic — лёгкая пульсация (остальное — их анимация). След
  висит на кости `tail`. Полный заряд лука, арбалета, снайперки и любого Supreme-оружия: снаряд ×1.35, второй
  след `trail_charged`, `muzzle_charged` крупнее, у Supreme — `charged_flash`. Заряженность клиент узнаёт по
  событию выстрела стрелка (≤ 10 тиков до появления снаряда) или по форме полного заряда. Крит: событие
  `CRITICAL` и уничтожение снаряда сводятся (≤ 4 тика в любом порядке) — `crit_<rarity>` в месте попадания.
  Звук: громкость файла выстрела растёт с редкостью (пик 0.72 у Common до 0.90 у Supreme), с Legendary —
  низкий рокочущий хвост; дальность слышимости — `ShotLooks.volume`.
- **Сущности** (рендеры — coder-client). Снаряд рисуется по `visual()`, `element()`, `scale()`, `weaponId()`,
  `ammoId()`; поле — по `kind()`, `radius()`, `duration()`, `element()`; существо — по `kind()`, `element()`,
  `targetId()`, `attached()`. Модели — от model-3d-designer под его именами:
  `geo/ranger/projectile/<name>.geo.json`, `textures/entity/ranger/<name>.png`,
  `animation.ranger.projectile.<name>.<anim>`; соответствие форм, существ и полей моделям —
  `ProjectileModels` (тест сверяет со списком модельера). Следы, взрывы, ауры полей и существ играет клиент сам,
  видя появление и уничтожение сущностей (`RangerEntityFx`), без пакетов.

## 9. API ядра и сервера (coder-core, ветка `ranger-core`)

Дополнения к контракту, на которые опираются клиент и данные.

**Спецификация и предсказание (чистая Java, `ranger/core`):**
- `RangerSpecs.get(String id)` / `RangerSpecs.find(String id)` → `RangerWeaponSpec`; по предмету —
  `RangerWeaponItem.held(PlayerEntity)` и `RangerWeaponItem#spec()`.
- `RangerWeaponSpec#recoil()` → `RecoilProfile` (pitchKick, yawKick, kickBack, roll, stiffness, damping, shake,
  energyPulse, chargedScale; `pitchFor(boolean charged, float power)`), `#scope()` → `ScopeType` (сетка
  `textures/gui/ranger/scope_<id>.png`, `scoped()`), `#aimZoom()`, `#aimMoveSpeed()`, `#modes()`, `#chargeTicks()`,
  `#magazine()` (0 — лук из колчана), `#intervalFor(RangerFireMode)`, `#equipTicks()`.
- `new FireController(spec, magazine, modeIndex)`; методы `press(rng, out)`, `release(clientHeldTicks, rng, out)`,
  `reload(reserve, stats, out)`, `cycleMode(out)`, `trySpecial(cooldownScale, out)`, `tick(reserve, stats, rng, out)`;
  выход — `List<FireController.Output(RangerEvent event, float power, int variant)>`. Геттеры для HUD/анимаций:
  `magazine()`, `magazineSize()`, `charge()`, `charging()`, `reloading()`, `reloadLeft()`, `reloadTotal()`,
  `jammed()`, `bloom()`, `mode()`, `modeIndex()`, `specialLeft()`, `shotsFired()`.
- `RangerStats` клиента — `RangerAttributes.of(player)` (атрибуты синхронизируются).
- Событие `FIRE_CHARGED` — любой выстрел после натяжения/заряда (сила в `power`); `RELOAD_START.variant == 1` —
  перезарядка с пустого магазина (анимация `reload_empty`); `MODE_SWITCH.variant` — новый индекс режима;
  `AMMO_SWITCH.variant` — `AmmoKind.ordinal()`; у двуствольного оружия `FIRE.variant` — ствол 0/1.
- `RangerStatePayload.energy`: шкала драконьей энергии, всплеск хаоса, счётчик до мимика/пчелы, камора револьвера.
  Обратные отсчёты (`reloadLeft`, `specialLeft`) приходят раз в 10 тиков и на старте/конце — клиент считает сам.
  `ammo` — патрон, которым оружие выстрелит сейчас (выбранный, пока он есть, иначе обычный своей семьи), `reserve` —
  сколько его в инвентаре (9999 в творческом режиме). Выбранный игроком патрон лежит в компоненте стака
  `bubblegun:ranger_ammo`; магазин — `bubblegun:ranger_magazine`, режим — `bubblegun:ranger_mode`
  (`RangerComponents`).

**Сущности (tracked data):**
- `bubblegun:ranger_projectile` (`RangerProjectileEntity`): `visual()` → `ProjectileVisual` (arrow, bolt,
  foam_bolt, bubble, mini_bubble, giant_bubble, pearl, harpoon, dragon_bolt, rail_bubble, star, singularity_orb,
  foam_glob), `element()` → `Element` (none, frost, ember, venom, electric, abyssal, celestial, rainbow; `color()`),
  `scale()`, `weaponId()`, `ammoId()`, `power()`, `stuck()`; владелец — `getOwner()` (для троса гарпуна). Yaw/pitch
  повёрнуты по скорости, как у ванильных снарядов.
- `bubblegun:ranger_field` (`RangerFieldEntity`): `kind()` → `FieldKind` (frost_zone, venom_cloud, rift, portal,
  singularity, time_mark, ember_burst, pulse_bubble), `radius()`, `duration()` (прогресс — `age / duration()`),
  `element()`, `weaponId()`, `attachedId()` (метка времени на существе).
- `bubblegun:ranger_critter` (`RangerCritterEntity`): `kind()` → `CritterKind` (bee, hound, jellyfish, worm, mimic,
  hydra_head, bubble_beast, arsenal_gun; `movement()`, `lifetimeTicks()`), `element()`, `targetId()`, `attached()`,
  `weaponId()`.
- Рендеры всех трёх регистрирует клиент (без них игра упадёт при появлении сущности на клиенте).

**Звуки (дополнение к §7):** `ranger.explosion`, `ranger.field.<field_kind>`, `ranger.critter.<critter_kind>`.
Выстрел, перезарядку и прочие звуки оружия играет клиент по событиям; сервер играет попадания, криты, взрывы, поля
и существ. Поиск события: `RangerSounds.weapon(weaponId, kind)`.

**Ресурсы:** иконки боеприпасов — `textures/item/<ammo>.png`; брони — `textures/item/ranger/armor/
<set>_<piece>.png`, слои надетой брони — `textures/models/armor/<set>_layer_1.png`/`_layer_2.png`; новые материалы —
`textures/item/<id>.png`. JSON-модели этих предметов и переводы делает `tools/generate_ranger_data.py`.
Комплекты брони: `bubble_ranger`, `serpent_marksman`, `frostfoam_ranger`, `abyssal_sniper`, `draconic_ranger`,
`chaotic_sovereign`.

## 10. Правила для всех

- Код как для продакшна: без TODO и заглушек, понятные имена, типизация, обработка ошибок, javadoc у публичного,
  без голого catch. Перед коммитом мысленно прогнать: границы, деление на ноль, неинициализированное, лишние
  импорты. Из двух решений — более читаемое.
- Не трогать чужие файлы и существующие классы других классов (воин, призыватель) сверх точечных регистраций.
- Коммиты с трейлерами `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` и
  `Claude-Session: https://claude.ai/code/session_01SNvVNB3LYmiZz4zWhMVQcH`.
