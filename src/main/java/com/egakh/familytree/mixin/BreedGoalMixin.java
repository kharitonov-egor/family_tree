package com.egakh.familytree.mixin;

import com.egakh.familytree.event.PetLifecycleListeners;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Animals from other mods lay eggs from this goal, or from a subclass that replaces {@code breed()}, so no baby
 * reaches {@code finalizeSpawnChildFromBreeding}. Wrapping the call in {@code tick()} catches both.
 */
@Mixin(BreedGoal.class)
public abstract class BreedGoalMixin {

    @Inject(method = "tick()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/BreedGoal;breed()V"))
    private void familytree$beforeBreeding(CallbackInfo ci) {
        BreedGoalAccessor goal = (BreedGoalAccessor) this;
        PetLifecycleListeners.breedingStarts(goal.familytree$animal(), goal.familytree$partner());
    }

    @Inject(method = "tick()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/BreedGoal;breed()V", shift = At.Shift.AFTER))
    private void familytree$afterBreeding(CallbackInfo ci) {
        PetLifecycleListeners.breedingEnds();
    }
}
