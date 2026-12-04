package dev.voicehelper.mixin;
import de.maxhenkel.voicechat.voice.client.*;
import dev.voicehelper.Helper;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MicThread.class, remap = false)
abstract class MicMixin {
    @Shadow @Final private ClientVoicechatConnection connection;
    @Inject(method = "sendAudioPacket", at = @At(value = "INVOKE",
        target = "Lde/maxhenkel/voicechat/voice/client/ClientVoicechat;getRecorder()Lde/maxhenkel/voicechat/voice/client/AudioRecorder;", ordinal = 0))
    private void voiceHelper$sent(short[] mono, boolean whisper, CallbackInfo ci) {
        Helper.microphone(connection, this, mono);
    }
}
