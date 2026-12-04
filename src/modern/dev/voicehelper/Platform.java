package dev.voicehelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import de.maxhenkel.voicechat.voice.client.KeyEvents;
import java.nio.file.Path;

final class Platform {
    static KeyMapping key() {
        return new KeyMapping("key.voice_helper.save", InputConstants.KEY_RIGHT, KeyEvents.CATEGORY_VOICECHAT);
    }
    static Screen current() { return Minecraft.getInstance().gui.screen(); }
    static void show(Screen screen) { Minecraft.getInstance().gui.setScreen(screen); }
    static ClickEvent openFolder(Path folder) { return new ClickEvent.OpenFile(folder.toString()); }
}
