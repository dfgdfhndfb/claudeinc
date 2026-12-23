package com.example.bubblegun.ranger.special;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.block.SoapyBlocks;
import com.example.bubblegun.fluid.ModFluids;
import com.example.bubblegun.ranger.RangerAttributes;
import com.example.bubblegun.ranger.RangerCombat;
import com.example.bubblegun.ranger.RangerComponents;
import com.example.bubblegun.ranger.RangerItems;
import com.example.bubblegun.ranger.RangerWeaponItem;
import com.example.bubblegun.ranger.ability.AbilityState;
import com.example.bubblegun.ranger.ability.RangerAbility;
import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.GateMode;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.ShotPlan;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.WeaponCategory;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/**
 * The projectile effects showcase (docs/ranger/VFX.md section 7), for operators: {@code /bubblegun vfx arena} builds
 * a test arena where the player stands (floor, back wall, a pool, training dummies of a normal and of a boss's size),
 * {@code /bubblegun vfx showcase} fires a fully charged shot of every ranger weapon at the dummies and then every
 * special attack in turn (each Phoenix Fuga variant, each Gate of Bubbles mode), and {@code /bubblegun vfx stress
 * <count>} looses a storm of projectiles over the arena. Its progress is logged and readable ({@link #running()},
 * {@link #step()}), which the CI client run uses to time its screenshots.
 */
public final class VfxShowcase {

    /** The tag of the arena's dummies (rebuilding the arena removes the old ones). */
    public static final String DUMMY_TAG = "bubblegun_vfx_dummy";
    /** The most projectiles one stress command looses. */
    public static final int MAX_STRESS = 600;
    private static final int WEAPON_GAP = 10;
    private static final int SPECIAL_GAP = 20;
    private static final int STRESS_PER_TICK = 20;
    private static final float DUMMY_HEALTH = 500.0f;
    private static final int HEAL_EVERY = 40;
    /** The longest the showcase waits for one special attack to end, ticks. */
    private static final int SPECIAL_TIMEOUT = 600;

    /** One step of the showcase: runs once its wait is over; true when it is done (a wait may take several ticks). */
    @FunctionalInterface
    private interface Action {
        boolean run(ServerPlayerEntity player, int waited);
    }

    private record Step(String name, int delay, Action action) {
    }

    /** Ticks between the legendary weapons' shots (beyond the line of ten) and the next one. */
    private static final int LEGENDARY_GAP = 90;
    /**
     * Where a legendary shot lands, from the arena's origin: the ground amid the husks, on the patch of natural blocks
     * ({@link #arena}), so its crater opens there.
     */
    private static final BlockPos LANDING = new BlockPos(0, -1, 17);
    /** How far round the landing the crater is surveyed, blocks. */
    private static final int SURVEY_REACH = 6;
    /** The name of the step that looks at the legendary shot's crater from above (the smoke run photographs it). */
    public static final String CRATER_VIEW = "crater view";
    /** Where the player hovers to look into the crater, from the arena's origin. */
    private static final BlockPos CRATER_VIEW_SPOT = new BlockPos(0, 6, 10);
    /** How long the look into the crater lasts before the next shot, ticks. */
    private static final int CRATER_VIEW_TICKS = 40;
    /** Where the arena was last built (null before). */
    @Nullable
    private static BlockPos arenaOrigin;
    /** How far the patch of natural ground reaches round the landing, blocks. */
    private static final int PATCH_REACH = 5;
    /** What the last legendary shot's crater held: soapy blocks and soap solution cells (-1: not surveyed). */
    private static int craterSoapy = -1;
    private static int craterSolution = -1;
    private static final Deque<Step> STEPS = new ArrayDeque<>();
    @Nullable
    private static UUID actor;
    private static int waited;
    private static int sinceHeal;
    private static volatile boolean running;
    private static volatile String step = "";

    private VfxShowcase() {
    }

    /** Hooks the showcase into the server's ticks. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(VfxShowcase::tick);
    }

    /** Registers the command. */
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("bubblegun")
                .requires(source -> source.hasPermissionLevel(2))
                .then(CommandManager.literal("vfx")
                        .then(CommandManager.literal("arena").executes(context -> {
                            arena(context.getSource().getPlayerOrThrow());
                            context.getSource().sendFeedback(() -> Text.translatable("command.bubblegun.vfx.arena"),
                                    false);
                            return 1;
                        }))
                        .then(CommandManager.literal("showcase").executes(context -> {
                            showcase(context.getSource().getPlayerOrThrow());
                            context.getSource().sendFeedback(
                                    () -> Text.translatable("command.bubblegun.vfx.showcase", STEPS.size()), false);
                            return 1;
                        }))
                        .then(CommandManager.literal("stress")
                                .then(CommandManager.argument("count", IntegerArgumentType.integer(1, MAX_STRESS))
                                        .executes(context -> {
                                            int count = IntegerArgumentType.getInteger(context, "count");
                                            stress(context.getSource().getPlayerOrThrow(), count);
                                            context.getSource().sendFeedback(() -> Text.translatable(
                                                    "command.bubblegun.vfx.stress", count), false);
                                            return count;
                                        })))));
    }

    /** Whether the showcase or a stress run is going on. */
    public static boolean running() {
        return running;
    }

    /** The step the showcase is at (empty when idle). */
    public static String step() {
        return step;
    }

    // ------------------------------------------------------------------------------------------------- Arena.

    /** Builds the arena where the player stands and turns them to face it (south, +z). */
    public static void arena(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        BlockPos origin = player.getBlockPos();
        arenaOrigin = origin.toImmutable();
        BlockState air = Blocks.AIR.getDefaultState();
        for (BlockPos pos : BlockPos.iterate(origin.add(-18, 0, -6), origin.add(18, 12, 38))) {
            world.setBlockState(pos, air);
        }
        for (BlockPos pos : BlockPos.iterate(origin.add(-18, -1, -6), origin.add(18, -1, 38))) {
            world.setBlockState(pos, Blocks.SMOOTH_STONE.getDefaultState());
        }
        for (BlockPos pos : BlockPos.iterate(origin.add(-18, 0, 38), origin.add(18, 7, 38))) {
            world.setBlockState(pos, Blocks.STONE_BRICKS.getDefaultState());
        }
        for (BlockPos pos : BlockPos.iterate(origin.add(8, -2, 6), origin.add(14, -1, 12))) {
            world.setBlockState(pos, Blocks.WATER.getDefaultState());
        }
        naturalPatch(world, origin.add(LANDING));
        for (LivingEntity old : dummies(world, origin, 96.0)) {
            old.discard();
        }
        int[][] husks = {{-6, 14}, {-2, 18}, {2, 18}, {6, 14}, {0, 23}};
        for (int[] spot : husks) {
            dummy(world, EntityType.HUSK.create(world), origin.add(spot[0], 0, spot[1]));
        }
        dummy(world, EntityType.GIANT.create(world), origin.add(10, 0, 30));
        player.networkHandler.requestTeleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0f, 5.0f);
        BubbleGunMod.LOGGER.info("VFX showcase: arena built at {}", origin.toShortString());
    }

    /**
     * Lays a patch of natural ground round where the legendary shot lands, so its crater can open (the ultimates' world
     * rules leave built blocks such as the arena's smooth stone alone): stripes of grass, sand, red sand, gravel and
     * stone on top, then soil and sandstone, then stone and deepslate.
     */
    private static void naturalPatch(ServerWorld world, BlockPos centre) {
        BlockState[] top = {Blocks.GRASS_BLOCK.getDefaultState(), Blocks.SAND.getDefaultState(),
                Blocks.RED_SAND.getDefaultState(), Blocks.GRAVEL.getDefaultState(), Blocks.STONE.getDefaultState()};
        BlockState[] under = {Blocks.DIRT.getDefaultState(), Blocks.SANDSTONE.getDefaultState(),
                Blocks.CLAY.getDefaultState(), Blocks.COBBLESTONE.getDefaultState(), Blocks.STONE.getDefaultState()};
        for (int dx = -PATCH_REACH; dx <= PATCH_REACH; dx++) {
            int stripe = Math.floorMod(dx + PATCH_REACH, top.length);
            for (int dz = -PATCH_REACH; dz <= PATCH_REACH; dz++) {
                BlockPos column = centre.add(dx, 0, dz);
                world.setBlockState(column, top[stripe]);
                world.setBlockState(column.down(), under[stripe]);
                world.setBlockState(column.down(2), Blocks.STONE.getDefaultState());
                world.setBlockState(column.down(3), Blocks.DEEPSLATE.getDefaultState());
            }
        }
    }

    /** Counts what the legendary shot's crater left round the landing, and logs it. */
    private static void surveyCrater(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        if (arenaOrigin == null) {
            return;
        }
        BlockPos centre = arenaOrigin.add(LANDING);
        int soapy = 0;
        int solution = 0;
        for (BlockPos pos : BlockPos.iterate(centre.add(-SURVEY_REACH, -5, -SURVEY_REACH),
                centre.add(SURVEY_REACH, 3, SURVEY_REACH))) {
            BlockState state = world.getBlockState(pos);
            if (SoapyBlocks.ALL.contains(state.getBlock())) {
                soapy++;
            } else if (state.getFluidState().isOf(ModFluids.SOAP_SOLUTION)
                    || state.getFluidState().isOf(ModFluids.FLOWING_SOAP_SOLUTION)) {
                solution++;
            }
        }
        craterSoapy = soapy;
        craterSolution = solution;
        StringBuilder column = new StringBuilder();
        for (int dy = 1; dy >= -4; dy--) {
            BlockState state = world.getBlockState(centre.up(dy));
            column.append(dy).append('=').append(Registries.BLOCK.getId(state.getBlock()).getPath()).append(' ');
        }
        BubbleGunMod.LOGGER.info("VFX showcase: the crater's centre column: {}", column.toString().trim());
        BubbleGunMod.LOGGER.info("VFX showcase: the legendary shot's crater has {} soapy blocks, {} solution cells",
                soapy, solution);
    }

    /** Soapy blocks the legendary shot's crater left (-1 until it is surveyed). */
    public static int craterSoapy() {
        return craterSoapy;
    }

    /** Soap solution cells pooled in the legendary shot's crater (-1 until it is surveyed). */
    public static int craterSolution() {
        return craterSolution;
    }

    private static void dummy(ServerWorld world, @Nullable MobEntity mob, BlockPos at) {
        if (mob == null) {
            return;
        }
        mob.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180.0f, 0.0f);
        mob.setAiDisabled(true);
        mob.setPersistent();
        mob.setSilent(true);
        mob.addCommandTag(DUMMY_TAG);
        EntityAttributeInstance health = mob.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(DUMMY_HEALTH);
        }
        mob.setHealth(mob.getMaxHealth());
        world.spawnEntity(mob);
    }

    private static List<LivingEntity> dummies(ServerWorld world, BlockPos around, double range) {
        return world.getEntitiesByClass(LivingEntity.class, Box.of(Vec3d.ofCenter(around), range * 2, range,
                range * 2), entity -> entity.getCommandTags().contains(DUMMY_TAG) && entity.isAlive());
    }

    // ---------------------------------------------------------------------------------------------- Showcase.

    /** Queues every weapon's shot and every special attack, building the arena first if it has no dummies. */
    public static void showcase(ServerPlayerEntity player) {
        STEPS.clear();
        actor = player.getUuid();
        if (dummies(player.getServerWorld(), player.getBlockPos(), 48.0).isEmpty()) {
            arena(player);
        }
        giveAmmo(player);
        RangerRoster.Entry previous = null;
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            // A step's delay comes before it. A legendary weapon (beyond the line of ten) is followed by a look at its
            // crater from above, once its burst and cascade have played out; the next shot comes after that look.
            boolean afterLegendary = previous != null && previous.order() > 10;
            int gap = afterLegendary ? CRATER_VIEW_TICKS : WEAPON_GAP;
            previous = entry;
            STEPS.add(new Step("weapon " + entry.id(), gap, (shooter, wait) -> {
                if (afterLegendary) {
                    leaveCraterView(shooter);
                }
                RangerWeaponItem weapon = RangerItems.weapon(entry.id());
                if (weapon != null) {
                    hold(shooter, weapon);
                    // A legendary shot goes into the ground amid the husks: its burst, cascade and crater.
                    if (entry.order() > 10) {
                        aimAt(shooter, Vec3d.ofCenter(shooter.getBlockPos().add(LANDING), 1.0));
                    } else {
                        aimAtDummy(shooter, entry.order());
                    }
                    RangerCombat.demoShot(shooter, weapon, AmmoKind.base(entry.category()));
                }
                return true;
            }));
            if (entry.order() > 10) {
                STEPS.add(new Step(CRATER_VIEW, LEGENDARY_GAP, (shooter, wait) -> {
                    surveyCrater(shooter);
                    viewCrater(shooter);
                    return true;
                }));
            }
        }
        float[] draws = {0.2f, 0.7f, 1.0f};
        for (float draw : draws) {
            special(SpecialKind.PHOENIX_FUGA, draw, null);
        }
        special(SpecialKind.INFINITY_BUBBLE, 1.0f, null);
        special(SpecialKind.PURPLE_COLLAPSE, 1.0f, null);
        for (GateMode mode : GateMode.values()) {
            special(SpecialKind.GATE_OF_BUBBLES, 1.0f, mode);
        }
        special(SpecialKind.BUBBLE_ARMAGEDDON, 1.0f, null);
        special(SpecialKind.LEVIATHAN_TIDE, 1.0f, null);
        running = true;
        waited = 0;
        BubbleGunMod.LOGGER.info("VFX showcase: started, {} steps", STEPS.size());
    }

    /** Queues a special attack and a wait for it to end. */
    private static void special(SpecialKind kind, float draw, @Nullable GateMode mode) {
        String name = "special " + kind.id() + (mode != null ? " " + mode.name().toLowerCase(Locale.ROOT)
                : kind == SpecialKind.PHOENIX_FUGA ? " draw " + draw : "");
        STEPS.add(new Step(name, SPECIAL_GAP, (shooter, wait) -> {
            RangerWeaponItem weapon = RangerItems.weapon(kind.weaponId());
            if (weapon == null) {
                return true;
            }
            ItemStack stack = hold(shooter, weapon);
            if (mode != null) {
                stack.set(RangerComponents.SPECIAL_MODE, mode.ordinal());
            }
            aimAtDummy(shooter, 0);
            RangerAbility.ShotContext context = new RangerAbility.ShotContext(shooter, shooter.getServerWorld(),
                    weapon.spec(), new AbilityState(), AmmoKind.base(weapon.spec().category()), 1,
                    shooter.getServerWorld().getTime());
            if (!SpecialAttacks.begin(context, kind, draw)) {
                BubbleGunMod.LOGGER.warn("VFX showcase: {} did not start", kind.id());
            }
            return true;
        }));
        STEPS.add(new Step("wait " + kind.id(), 1, (shooter, wait) -> !SpecialAttacks.running(shooter)
                || wait >= SPECIAL_TIMEOUT));
    }

    // ------------------------------------------------------------------------------------------------ Stress.

    /**
     * Looses {@code count} projectiles of random weapons from a ring over the arena at its dummies, {@value
     * #STRESS_PER_TICK} a tick.
     */
    public static void stress(ServerPlayerEntity player, int count) {
        actor = player.getUuid();
        int safe = Math.max(1, Math.min(MAX_STRESS, count));
        Random random = new Random(player.getRandom().nextLong());
        int batches = (safe + STRESS_PER_TICK - 1) / STRESS_PER_TICK;
        for (int batch = 0; batch < batches; batch++) {
            int size = Math.min(STRESS_PER_TICK, safe - batch * STRESS_PER_TICK);
            STEPS.add(new Step("stress " + (batch + 1) + "/" + batches, 1, (shooter, wait) -> {
                for (int index = 0; index < size; index++) {
                    stressShot(shooter, random);
                }
                return true;
            }));
        }
        running = true;
        waited = 0;
        BubbleGunMod.LOGGER.info("VFX stress: {} projectiles queued", safe);
    }

    private static void stressShot(ServerPlayerEntity player, Random random) {
        ServerWorld world = player.getServerWorld();
        List<LivingEntity> targets = dummies(world, player.getBlockPos(), 64.0);
        RangerRoster.Entry entry = RangerRoster.ALL.get(random.nextInt(RangerRoster.ALL.size()));
        RangerWeaponItem weapon = RangerItems.weapon(entry.id());
        if (weapon == null) {
            return;
        }
        ShotPlan plan = ShotPlan.plan(new ShotPlan.Request(weapon.spec(), weapon.spec().mode(0),
                AmmoKind.base(entry.category()), 1.0f, false, 1, 0,
                RangerAttributes.of(player), true, false, false, 0.0f), random);
        if (plan.projectiles().isEmpty()) {
            return;
        }
        ShotPlan.Projectile projectile = plan.projectiles().get(0);
        double angle = random.nextDouble() * Math.PI * 2.0;
        Vec3d centre = player.getPos().add(0.0, 0.0, 18.0);
        Vec3d from = centre.add(Math.cos(angle) * 14.0, 6.0 + random.nextDouble() * 4.0, Math.sin(angle) * 14.0);
        Vec3d aim = targets.isEmpty() ? centre : targets.get(random.nextInt(targets.size())).getBoundingBox()
                .getCenter();
        Vec3d velocity = aim.subtract(from).normalize().multiply(Math.max(0.6, projectile.speed()));
        RangerProjectileEntity.launch(world, player, from, velocity, new RangerProjectileEntity.Launch(entry.id(),
                plan.ammo(), projectile.damage(), projectile.gravity(), projectile.traits(), projectile.visual(),
                projectile.scale(), Math.max(20, projectile.lifetimeTicks()), 0.0f, 1.0f, plan.newBudget(), 0),
                aim);
    }

    // ------------------------------------------------------------------------------------------------ Ticks.

    private static void tick(MinecraftServer server) {
        if (!running) {
            return;
        }
        ServerPlayerEntity player = actor == null ? null : server.getPlayerManager().getPlayer(actor);
        if (player == null || !player.isAlive()) {
            stop("the player left");
            return;
        }
        if (++sinceHeal >= HEAL_EVERY) {
            sinceHeal = 0;
            for (LivingEntity dummy : dummies(player.getServerWorld(), player.getBlockPos(), 96.0)) {
                dummy.setHealth(dummy.getMaxHealth());
                dummy.extinguish();
            }
        }
        Step next = STEPS.peekFirst();
        if (next == null) {
            stop("done");
            return;
        }
        waited++;
        if (waited < next.delay()) {
            return;
        }
        if (!step.equals(next.name())) {
            step = next.name();
            BubbleGunMod.LOGGER.info("VFX showcase: {}", step);
        }
        boolean done;
        try {
            done = next.action().run(player, waited - next.delay());
        } catch (RuntimeException exception) {
            BubbleGunMod.LOGGER.error("VFX showcase: step '{}' failed", next.name(), exception);
            done = true;
        }
        if (done) {
            STEPS.pollFirst();
            waited = 0;
        }
    }

    private static void stop(String why) {
        STEPS.clear();
        running = false;
        step = "";
        BubbleGunMod.LOGGER.info("VFX showcase: finished ({})", why);
    }

    // ---------------------------------------------------------------------------------------------- Helpers.

    private static ItemStack hold(ServerPlayerEntity player, RangerWeaponItem weapon) {
        ItemStack stack = new ItemStack(weapon);
        player.getInventory().setStack(player.getInventory().selectedSlot, stack);
        return player.getMainHandStack();
    }

    private static void giveAmmo(ServerPlayerEntity player) {
        for (WeaponCategory category : WeaponCategory.values()) {
            ItemStack ammo = new ItemStack(RangerItems.ammo(AmmoKind.base(category)), 64);
            if (!player.getInventory().insertStack(ammo)) {
                BubbleGunMod.LOGGER.warn("VFX showcase: no room for {} ammunition", category);
            }
        }
    }

    /** Turns the player to look at one of the dummies (the {@code pick}-th of them, round the list). */
    private static void aimAtDummy(ServerPlayerEntity player, int pick) {
        List<LivingEntity> targets = new ArrayList<>(dummies(player.getServerWorld(), player.getBlockPos(), 64.0));
        if (targets.isEmpty()) {
            return;
        }
        targets.sort(Comparator.comparingDouble(entity -> entity.getX() * 31.0 + entity.getZ()));
        LivingEntity target = targets.get(Math.floorMod(pick, targets.size()));
        aimAt(player, target.getBoundingBox().getCenter());
    }

    /** Turns the player to look at a point. */
    private static void aimAt(ServerPlayerEntity player, Vec3d point) {
        moveAndLook(player, player.getPos(), point);
    }

    /** Puts the player at {@code feet}, looking at {@code point}. */
    private static void moveAndLook(ServerPlayerEntity player, Vec3d feet, Vec3d point) {
        Vec3d to = point.subtract(feet.add(0.0, player.getStandingEyeHeight(), 0.0));
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        float pitch = (float) Math.toDegrees(-Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
        player.networkHandler.requestTeleport(feet.x, feet.y, feet.z, yaw, pitch);
    }

    /** Lifts the player (flying) above and before the legendary shot's crater, looking down into it. */
    private static void viewCrater(ServerPlayerEntity player) {
        if (arenaOrigin == null) {
            return;
        }
        setFlying(player, true);
        Vec3d landing = Vec3d.ofCenter(arenaOrigin.add(LANDING), 0.5);
        moveAndLook(player, Vec3d.ofBottomCenter(arenaOrigin.add(CRATER_VIEW_SPOT)), landing);
    }

    /** Brings the player back down to the arena's origin, facing the dummies. */
    private static void leaveCraterView(ServerPlayerEntity player) {
        if (arenaOrigin == null) {
            return;
        }
        setFlying(player, false);
        player.networkHandler.requestTeleport(arenaOrigin.getX() + 0.5, arenaOrigin.getY(), arenaOrigin.getZ() + 0.5,
                0.0f, 5.0f);
    }

    private static void setFlying(ServerPlayerEntity player, boolean flying) {
        if (player.getAbilities().allowFlying) {
            player.getAbilities().flying = flying;
            player.sendAbilitiesUpdate();
        }
    }
}
