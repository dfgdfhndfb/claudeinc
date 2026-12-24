package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.ultimate.UltimateCutscene;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Moves the camera along an ultimate's cutscene ({@link UltimateCutscene}) after the game has placed it: the view
 * the game worked out is where the cutscene eases in from and glides back to. While it plays the camera counts as
 * third person, so the player's own body is drawn.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    private boolean thirdPerson;

    @Shadow
    protected abstract void setPos(Vec3d pos);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    public abstract Vec3d getPos();

    @Shadow
    public abstract float getYaw();

    @Shadow
    public abstract float getPitch();

    @Inject(method = "update", at = @At("TAIL"))
    private void bubblegun$cutscene(BlockView area, Entity focusedEntity, boolean thirdPerson, boolean inverseView,
                                    float tickDelta, CallbackInfo ci) {
        UltimateCutscene.Pose pose = UltimateCutscene.get().pose(getPos(), getYaw(), getPitch());
        if (pose == null) {
            return;
        }
        setRotation(pose.yaw(), pose.pitch());
        setPos(pose.position());
        this.thirdPerson = true;
    }
}
