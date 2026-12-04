package dev.voicehelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import java.nio.file.Path;

final class Platform {
    static KeyMapping key() { return new KeyMapping("key.voice_helper.save", 262, "key.categories.voicechat"); }
    static Screen current() { return Minecraft.getInstance().screen; }
    static void show(Screen screen) { Minecraft.getInstance().setScreen(screen); }
    static ClickEvent openFolder(Path folder) { return new ClickEvent(ClickEvent.Action.OPEN_FILE, folder.toString()); }
}
