package com.egakh.familytree.mixin;

import com.egakh.familytree.data.HistoryWriter;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerSaveMixin {

    /** {@code /save-all flush} and a stopping server return with finished files, and backup tools copy them right after. */
    @Inject(method = "saveAllChunks", at = @At("RETURN"))
    private void familytree$finishHistory(boolean quiet, boolean flush, boolean force, CallbackInfoReturnable<Boolean> cir) {
        if (flush) HistoryWriter.awaitAll();
    }
}
