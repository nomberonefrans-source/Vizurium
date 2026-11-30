package io.github.nomberonefrans.vizurium.mixin;

import io.github.nomberonefrans.vizurium.LiveBenchmark;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class BenchFrameMixin {
    @Inject(method = "renderFrame", at = @At("HEAD"))
    private void vizurium$frame(CallbackInfo ci) { LiveBenchmark.frame((Minecraft) (Object) this); }
}
