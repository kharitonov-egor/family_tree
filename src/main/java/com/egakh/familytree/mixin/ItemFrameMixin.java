package com.egakh.familytree.mixin;

import com.egakh.familytree.frame.FramedTrees;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemFrame.class)
public abstract class ItemFrameMixin {

    //? if >=1.21.2 {
    @Inject(method = "dropItem(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Z)V",
            at = @At("HEAD"), cancellable = true)
    private void familytree$takeDownFramedTree(net.minecraft.server.level.ServerLevel level, Entity breaker, boolean dropSelf, CallbackInfo ci) {
        if (FramedTrees.takeDown((ItemFrame) (Object) this, breaker)) ci.cancel();
    }
    //?} else {
    /*@Inject(method = "dropItem(Lnet/minecraft/world/entity/Entity;Z)V", at = @At("HEAD"), cancellable = true)
    private void familytree$takeDownFramedTree(Entity breaker, boolean dropSelf, CallbackInfo ci) {
        if (FramedTrees.takeDown((ItemFrame) (Object) this, breaker)) ci.cancel();
    }
    *///?}

    //? if >=26.1 {
    @Inject(method = "interact(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true)
    private void familytree$keepFramedTreeUpright(Player player, InteractionHand hand, net.minecraft.world.phys.Vec3 location,
                                                  CallbackInfoReturnable<InteractionResult> cir) {
        if (FramedTrees.holdsTile((ItemFrame) (Object) this)) cir.setReturnValue(InteractionResult.CONSUME);
    }
    //?} else {
    /*@Inject(method = "interact(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true)
    private void familytree$keepFramedTreeUpright(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (FramedTrees.holdsTile((ItemFrame) (Object) this)) cir.setReturnValue(InteractionResult.CONSUME);
    }
    *///?}
}
