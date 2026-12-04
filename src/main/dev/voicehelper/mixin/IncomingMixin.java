package dev.voicehelper.mixin;
import de.maxhenkel.voicechat.voice.client.*;
import dev.voicehelper.Helper;
import java.util.UUID;
import java.util.function.Supplier;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AudioChannel.class, remap = false)
abstract class IncomingMixin {
    @Shadow @Final private ClientVoicechat client;
    @Shadow @Final private UUID uuid;
    @Inject(method = "appendRecording", at = @At("HEAD"))
    private void voiceHelper$incoming(Supplier<short[]> stereo, CallbackInfo ci) {
        Helper.incoming(client, uuid, this, stereo);
    }
}
