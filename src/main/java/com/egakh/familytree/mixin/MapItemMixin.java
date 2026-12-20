package com.egakh.familytree.mixin;

import com.egakh.familytree.frame.FramedTrees;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MapItem.class)
public abstract class MapItemMixin {

    @Inject(method = "useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true)
    private void familytree$hangFramedTree(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        InteractionResult result = FramedTrees.useOn(context);
        if (result != null) cir.setReturnValue(result);
    }
}
