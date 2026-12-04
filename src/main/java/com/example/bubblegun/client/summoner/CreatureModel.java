package com.example.bubblegun.client.summoner;

import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.RigSpec;
import com.example.bubblegun.client.anim.motion.CreatureInput;
import com.example.bubblegun.client.model.RigModels;
import com.example.bubblegun.summon.AnimatedCreature;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.entity.mob.MobEntity;

/**
 * Model of a summoner-expansion creature. Geometry and motion live in the creature's motion class (shared with
 * the animation preview); this model only feeds it the entity's state and puts the pose on the parts.
 *
 * @param <T> the creature's entity class
 */
@Environment(EnvType.CLIENT)
public class CreatureModel<T extends MobEntity & AnimatedCreature> extends SinglePartEntityModel<T> {

    /** A creature's motion: sets its pose for a moment. */
    @FunctionalInterface
    public interface Motion {
        void pose(CreatureInput input, Pose out);
    }

    private final ModelPart root;
    private final ModelPart[] parts;
    private final RigSpec spec;
    private final Motion motion;
    private final Pose pose;

    /**
     * @param root   the root part baked from {@code RigModels.texturedModelData(spec)}
     * @param spec   the creature's geometry
     * @param motion the creature's motion
     */
    public CreatureModel(ModelPart root, RigSpec spec, Motion motion) {
        super(RenderLayer::getEntityTranslucent);
        this.root = root;
        this.spec = spec;
        this.motion = motion;
        this.parts = RigModels.bind(root, spec);
        this.pose = new Pose(spec.rig());
    }

    @Override
    public ModelPart getPart() {
        return root;
    }

    @Override
    public void setAngles(T entity, float limbAngle, float limbDistance, float animationProgress, float headYaw,
                          float headPitch) {
        float tickDelta = animationProgress - entity.age;
        motion.pose(new CreatureInput(animationProgress, limbAngle, limbDistance, entity.attackProgress(tickDelta),
                entity.specialProgress(tickDelta), entity.hurtProgress(tickDelta), entity.deathProgress(tickDelta),
                headYaw, headPitch), pose);
        RigModels.apply(pose, parts, spec);
    }
}
