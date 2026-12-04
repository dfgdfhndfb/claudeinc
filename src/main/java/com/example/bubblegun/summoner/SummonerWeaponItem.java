package com.example.bubblegun.summoner;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionSummonItem;
import com.example.bubblegun.summon.MinionVariant;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/**
 * A summoner weapon of the expansion: summons one kind of battle minion, shows the minion's role in its
 * tooltip and greets every new minion with a puff of bubbles and the weapon's own accent particles.
 */
public class SummonerWeaponItem extends MinionSummonItem {

    private static final int FLOURISH_BUBBLES = 14;
    private static final int FLOURISH_ACCENTS = 8;

    private final MinionRole role;
    private final ParticleEffect accent;

    /**
     * @param variant     the minion this weapon summons
     * @param role        the minion's role, for the tooltip
     * @param summonSound played when the minion appears
     * @param accent      the weapon's accent particle for the summoning flourish
     */
    public SummonerWeaponItem(Settings settings, MinionVariant variant, MinionRole role, SoundEvent summonSound,
                              ParticleEffect accent) {
        super(settings, List.of(variant), summonSound);
        this.role = role;
        this.accent = accent;
    }

    @Override
    protected void onSummoned(ServerWorld world, PlayerEntity user, MinionEntity minion) {
        world.spawnParticles(ModParticles.SOAP_BUBBLE, minion.getX(), minion.getBodyY(0.5), minion.getZ(),
                FLOURISH_BUBBLES, 0.35, 0.35, 0.35, 0.06);
        world.spawnParticles(accent, minion.getX(), minion.getBodyY(0.5), minion.getZ(), FLOURISH_ACCENTS,
                0.3, 0.3, 0.3, 0.04);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        super.appendTooltip(stack, context, tooltip, type);
        tooltip.add(1, Text.translatable("tooltip.bubblegun.minion_role", Text.translatable(role.translationKey()))
                .formatted(Formatting.GOLD));
    }
}
