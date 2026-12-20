package com.egakh.familytree.mixin;

import com.egakh.familytree.event.PetLifecycleListeners;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractHorse.class)
public abstract class AbstractHorseTameMixin {

    @Inject(method = "tameWithName(Lnet/minecraft/world/entity/player/Player;)Z", at = @At("RETURN"))
    private void familytree$onTameWithName(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() && player instanceof ServerPlayer serverPlayer) {
            PetLifecycleListeners.onHorseTamed((AbstractHorse) (Object) this, serverPlayer);
        }
    }

    @Unique
    private boolean familytree$wasTamed;

    @Inject(method = "setTamed(Z)V", at = @At("HEAD"))
    private void familytree$beforeSetTamed(boolean tamed, CallbackInfo ci) {
        familytree$wasTamed = ((AbstractHorse) (Object) this).isTamed();
    }

    @Inject(method = "setTamed(Z)V", at = @At("TAIL"))
    private void familytree$onSetTamed(boolean tamed, CallbackInfo ci) {
        if (tamed && !familytree$wasTamed) PetLifecycleListeners.onBecameTamed((AbstractHorse) (Object) this);
    }

    @Inject(method = "doPlayerRide(Lnet/minecraft/world/entity/player/Player;)V", at = @At("TAIL"))
    private void familytree$onPlayerRide(Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer serverPlayer) {
            PetLifecycleListeners.onMountRidden((AbstractHorse) (Object) this, serverPlayer);
        }
    }
}
