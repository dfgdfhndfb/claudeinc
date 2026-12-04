package com.example.bubblegun.summoner;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summoner.minion.BubbleKrakenEntity;
import com.example.bubblegun.summoner.minion.BubblelingEntity;
import com.example.bubblegun.summoner.minion.AstralGuardianEntity;
import com.example.bubblegun.summoner.minion.CrystalGuardianEntity;
import com.example.bubblegun.summoner.minion.FoamSlimeBomberEntity;
import com.example.bubblegun.summoner.minion.FoamRamEntity;
import com.example.bubblegun.summoner.minion.GlowJellyfishEntity;
import com.example.bubblegun.summoner.minion.SoapDancerEntity;
import com.example.bubblegun.summoner.minion.SoapBeeEntity;
import com.example.bubblegun.summoner.minion.StormJellyfishEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Entity types of the summoner expansion: the battle minions and their shots.
 */
public final class SummonerEntities {

    /** Minions are tracked this many chunks away. */
    private static final int MINION_TRACKING_RANGE = 8;

    public static final EntityType<BubblelingEntity> BUBBLELING =
            minion("bubbleling", BubblelingEntity::new, 0.55f, 0.65f);
    public static final EntityType<FoamRamEntity> FOAM_RAM =
            minion("foam_ram", FoamRamEntity::new, 0.7f, 0.85f);
    public static final EntityType<GlowJellyfishEntity> GLOW_JELLYFISH =
            minion("glow_jellyfish", GlowJellyfishEntity::new, 0.55f, 1.1f);
    public static final EntityType<SoapBeeEntity> SOAP_BEE =
            minion("soap_bee", SoapBeeEntity::new, 0.35f, 0.35f);
    public static final EntityType<CrystalGuardianEntity> CRYSTAL_GUARDIAN =
            minion("crystal_guardian", CrystalGuardianEntity::new, 0.9f, 1.4f);
    public static final EntityType<FoamSlimeBomberEntity> FOAM_SLIME_BOMBER =
            minion("foam_slime_bomber", FoamSlimeBomberEntity::new, 1.0f, 0.8f);
    public static final EntityType<SoapDancerEntity> SOAP_DANCER =
            minion("soap_dancer", SoapDancerEntity::new, 0.5f, 1.0f);
    public static final EntityType<StormJellyfishEntity> STORM_JELLYFISH =
            minion("storm_jellyfish", StormJellyfishEntity::new, 0.7f, 1.0f);
    public static final EntityType<BubbleKrakenEntity> BUBBLE_KRAKEN =
            minion("bubble_kraken", BubbleKrakenEntity::new, 0.7f, 1.0f);
    public static final EntityType<AstralGuardianEntity> ASTRAL_GUARDIAN =
            minion("astral_guardian", AstralGuardianEntity::new, 0.8f, 0.9f);

    /** Every battle minion type, for registering their attributes. */
    private static final List<EntityType<? extends CombatMinionEntity>> MINIONS = List.of(BUBBLELING, FOAM_RAM,
            GLOW_JELLYFISH, SOAP_BEE, CRYSTAL_GUARDIAN, FOAM_SLIME_BOMBER, SOAP_DANCER, STORM_JELLYFISH, BUBBLE_KRAKEN,
            ASTRAL_GUARDIAN);

    public static final EntityType<MinionProjectileEntity> MINION_PROJECTILE = Registry.register(
            Registries.ENTITY_TYPE, Identifier.of(BubbleGunMod.MOD_ID, "minion_projectile"),
            EntityType.Builder.<MinionProjectileEntity>create(MinionProjectileEntity::new, SpawnGroup.MISC)
                    .dimensions(0.3f, 0.3f)
                    .maxTrackingRange(4)
                    .trackingTickInterval(10)
                    .build("minion_projectile"));

    private SummonerEntities() {
    }

    private static <T extends CombatMinionEntity> EntityType<T> minion(String id, EntityType.EntityFactory<T> factory,
                                                                     float width, float height) {
        return Registry.register(Registries.ENTITY_TYPE, Identifier.of(BubbleGunMod.MOD_ID, id),
                EntityType.Builder.create(factory, SpawnGroup.MISC)
                        .dimensions(width, height)
                        .makeFireImmune()
                        .maxTrackingRange(MINION_TRACKING_RANGE)
                        .build(id));
    }

    /** Registers the types and the minions' attributes. Call once during mod initialization. */
    public static void initialize() {
        MINIONS.forEach(type -> FabricDefaultAttributeRegistry.register(type,
                CombatMinionEntity.createCombatAttributes()));
    }
}
