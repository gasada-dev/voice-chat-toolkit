package dev.voicehelper.mixin;
import de.maxhenkel.voicechat.voice.client.*;
import dev.voicehelper.Helper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientVoicechat.class, remap = false)
abstract class SessionMixin {
    @Inject(method = "onVoiceChatConnected", at = @At("HEAD"))
    private void voiceHelper$connect(ClientVoicechatConnection link, CallbackInfo ci) {
        Helper.connected((ClientVoicechat)(Object)this, link);
    }
    @Inject(method = {"onVoiceChatDisconnected", "close"}, at = @At("HEAD"))
    private void voiceHelper$disconnect(CallbackInfo ci) {
        Helper.disconnected((ClientVoicechat)(Object)this);
    }
}
