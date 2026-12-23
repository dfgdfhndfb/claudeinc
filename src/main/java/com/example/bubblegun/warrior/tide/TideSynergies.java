package com.example.bubblegun.warrior.tide;

import com.example.bubblegun.ModBlocks;
import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.fluid.ModFluids;
import com.example.bubblegun.ultimate.ActiveUltimate;
import com.example.bubblegun.ultimate.OceanGod;
import com.example.bubblegun.ultimate.UltimateConfig;
import com.example.bubblegun.ultimate.UltimateEvents;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * Where the Tidal Breaker meets the rest of the mod, as extension points rather than dependencies:
 *
 * <ul>
 *   <li>An <b>Ocean God</b> cast by a player whose hammer holds Ocean Pressure gets extra wave layers
 *       ({@link TideRules#oceanLayers}; the pressure is spent), through {@link UltimateEvents#CAST}.</li>
 *   <li>A hammer impact on <b>soap solution or soap puddles</b> throws up to {@link #MAX_JETS} extra jets out of the
 *       wet cells and spreads a little foam (bounded: a small area is looked at, a few jets, a small puddle).</li>
 * </ul>
 */
public final class TideSynergies {

    /** The most extra jets one impact throws. */
    public static final int MAX_JETS = 3;
    /** Wet cells are looked for this far round an impact (level) and this far up and down, blocks. */
    private static final int SCAN_REACH = 3;
    private static final int SCAN_DEPTH = 1;
    /** Each further this many wet cells add a jet. */
    private static final int CELLS_PER_JET = 6;
    private static final double JET_RADIUS = 1.2;
    private static final TideHits.Blow JET = new TideHits.Blow(0.3f, 0.2, 0.6, 0, 0);
    /** The foam spread: base radius, what each wet cell adds, and the most, blocks. */
    private static final double FOAM_BASE = 1.0;
    private static final double FOAM_PER_CELL = 0.1;
    private static final double FOAM_MAX = 2.5;

    private TideSynergies() {
    }

    /** Hooks the Ocean God synergy. Call once from the common entrypoint. */
    public static void initialize() {
        UltimateEvents.CAST.register(TideSynergies::onUltimateCast);
    }

    /** An ultimate started: an Ocean God gets the caster's Ocean Pressure as extra wave layers. */
    private static void onUltimateCast(ActiveUltimate ultimate) {
        if (!(ultimate instanceof OceanGod ocean)) {
            return;
        }
        ServerPlayerEntity caster = ultimate.owner();
        ItemStack hammer = TidePressure.strongest(caster);
        if (hammer == null) {
            return;
        }
        int stacks = TidePressure.of(hammer).at(caster.getWorld().getTime());
        int layers = TideRules.oceanLayers(stacks);
        if (layers > 0 && ocean.addTideLayers(layers)) {
            TidePressure.spend(caster, hammer, stacks);
        }
    }

    /**
     * A hammer impact struck the ground: if soap solution or soap puddles lie there, extra jets burst out of them
     * and a little foam spreads.
     *
     * @param radius how far the impact reached (only the cells within {@link #SCAN_REACH} are looked at), blocks
     * @return how many jets burst
     */
    public static int onImpact(ServerPlayerEntity player, Vec3d at, double radius) {
        ServerWorld world = player.getServerWorld();
        int reach = Math.max(1, Math.min(SCAN_REACH, (int) Math.ceil(radius)));
        BlockPos centre = BlockPos.ofFloored(at);
        if (!world.isChunkLoaded(centre)) {
            return 0;
        }
        List<BlockPos> wet = new ArrayList<>();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                for (int dy = -SCAN_DEPTH; dy <= SCAN_DEPTH; dy++) {
                    BlockPos cell = centre.add(dx, dy, dz);
                    if (wet(world.getBlockState(cell))) {
                        wet.add(cell);
                    }
                }
            }
        }
        if (wet.isEmpty()) {
            return 0;
        }
        int jets = Math.min(MAX_JETS, 1 + wet.size() / CELLS_PER_JET);
        for (int index = 0; index < jets; index++) {
            BlockPos cell = wet.get(index * wet.size() / jets);
            Vec3d spot = Vec3d.ofBottomCenter(cell);
            TideMessages.send(player, TideStage.SYNERGY_JET, spot, index, (float) JET_RADIUS);
            TideHits.blast(player, WarriorMove.SPECIAL, spot.add(0.0, 0.8, 0.0), JET_RADIUS, JET, new HashSet<>());
            WarriorFx.groundBurst(world, spot, JET_RADIUS, 1, player.getRandom().nextLong());
            WarriorFx.burst(world, spot.add(0.0, 0.12, 0.0), ParticleTypes.SPLASH, 3, 0.1, 0.07);
        }
        if (UltimateConfig.get().world.puddles) {
            SoapPuddles.spread(world, at, Math.min(FOAM_MAX, FOAM_BASE + wet.size() * FOAM_PER_CELL));
        }
        return jets;
    }

    private static boolean wet(BlockState state) {
        return state.isOf(ModFluids.SOAP_SOLUTION_BLOCK) || state.isOf(ModBlocks.SOAP_PUDDLE);
    }
}
