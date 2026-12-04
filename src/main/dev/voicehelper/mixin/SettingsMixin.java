package dev.voicehelper.mixin;
import de.maxhenkel.voicechat.gui.VoiceChatSettingsScreen;
import dev.voicehelper.Ui;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = VoiceChatSettingsScreen.class, remap = false)
abstract class SettingsMixin extends Screen {
    protected SettingsMixin(Component title) { super(title); }
    @Inject(method = {"init()V", "method_25426()V"}, at = @At("TAIL"))
    private void voiceHelper$settings(CallbackInfo ci) {
        int side = (width - 248) / 2;
        boolean top = (height - 219) / 2 >= 24;
        int w = top ? 122 : Math.clamp(side - 4, 20, 120);
        var label = Component.literal("Режим хелпера");
        var button = Button.builder(w < 80 ? Component.literal("Х") : label, b -> Ui.settings(this))
            .bounds(top ? (width - w) / 2 : 2, top ? 2 : height / 2 - 10, w, 20).build();
        button.setTooltip(Tooltip.create(label));
        addRenderableWidget(button);
    }
}
