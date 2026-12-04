package dev.voicehelper.mixin;
import de.maxhenkel.voicechat.voice.client.KeyEvents;
import dev.voicehelper.Ui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = KeyEvents.class, remap = false)
abstract class KeysMixin {
    @Inject(method = "registerKeyBinds", at = @At("TAIL"))
    private static void voiceHelper$register(CallbackInfo ci) { Ui.install(); }
}
