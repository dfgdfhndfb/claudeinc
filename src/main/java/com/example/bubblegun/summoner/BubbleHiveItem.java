package com.example.bubblegun.summoner;

import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionSummoning;
import com.example.bubblegun.summon.MinionVariant;
import com.example.bubblegun.summoner.minion.SoapBeeEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;

/**
 * The Bubble Hive: summons a whole swarm of soap bees for one minion slot. The first bee leads the swarm and
 * takes the slot; the others follow it and pop when it is gone.
 */
public class BubbleHiveItem extends SummonerWeaponItem {

    /** How far around the leader its followers appear, in blocks. */
    private static final double FOLLOWER_SPREAD = 0.6;

    public BubbleHiveItem(Settings settings, MinionVariant variant, MinionRole role, SoundEvent summonSound,
                         ParticleEffect accent) {
        super(settings, variant, role, summonSound, accent);
    }

    @Override
    protected void onSummoned(ServerWorld world, PlayerEntity user, MinionEntity minion) {
        super.onSummoned(world, user, minion);
        if (!(minion instanceof SoapBeeEntity leader)) {
            return;
        }
        int followers = SoapBeeEntity.SWARM_SIZE - 1;
        for (int i = 0; i < followers; i++) {
            SoapBeeEntity bee = SummonerEntities.SOAP_BEE.create(world);
            if (bee == null) {
                return;
            }
            double angle = Math.PI * 2.0 * i / followers;
            bee.refreshPositionAndAngles(leader.getX() + Math.cos(angle) * FOLLOWER_SPREAD, leader.getY(),
                    leader.getZ() + Math.sin(angle) * FOLLOWER_SPREAD, leader.getYaw(), 0.0f);
            bee.followLeader(leader);
            MinionSummoning.summonFollower(world, user, bee);
        }
    }
}
