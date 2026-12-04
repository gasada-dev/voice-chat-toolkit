package dev.voicehelper;

import de.maxhenkel.voicechat.intercompatibility.ClientCompatibilityManager;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.io.IOException;
import java.nio.file.Path;

public final class Ui {
    private static KeyMapping saveKey;

    public static void install() {
        Helper.load();
        var manager = ClientCompatibilityManager.INSTANCE;
        saveKey = manager.registerKeyBinding(Platform.key());
        manager.onClientTick(() -> {
            Helper.tick();
            while (saveKey.consumeClick()) {
                if (Helper.enabled() && Platform.current() == null) openSave(null);
            }
        });
    }

    static void notifyPlayer(String text) {
        notifyPlayer(Component.literal(text));
    }

    static void notifyRecording(Path folder) {
        notifyPlayer(Component.literal("Дорожки сохранены. ").append(
                Component.literal("Открыть папку с записями").withStyle(style -> style.withUnderlined(true)
                        .withClickEvent(Platform.openFolder(folder.toAbsolutePath().normalize())))));
    }

    private static void notifyPlayer(Component message) {
        var mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.sendSystemMessage(message);
        });
    }
    public static void settings(Screen parent) { Platform.show(new Panel(parent, null)); }
    static void openSave(Screen parent) {
        var mark = Helper.mark();
        if (mark == null) notifyPlayer(Helper.status());
        else Platform.show(new Panel(parent, mark));
    }

    private static final class Panel extends Screen {
        private final Screen parent;
        private final Helper.Mark mark;
        private EditBox interval;
        private Button saveButton, toggle;
        private StringWidget status;
        private String draft = "10";
        Panel(Screen parent, Helper.Mark mark) {
            super(Component.literal(mark == null ? "Режим хелпера" : "Сохранить запись"));
            this.parent = parent;
            this.mark = mark;
        }
        private Button button(String text, int x, int y, int w, Button.OnPress action) {
            return addRenderableWidget(Button.builder(Component.literal(text), action).bounds(x, y, w, 20).build());
        }
        private StringWidget line(Component text, int y) {
            return addRenderableWidget(new StringWidget(0, y, width, 15, text, font));
        }
        @Override protected void init() {
            int x = width / 2 - 104, y = height / 2 - (mark == null ? 63 : 50);
            line(getTitle(), y);
            status = line(Component.literal(""), y + 18);
            if (mark == null) {
                toggle = button("", x, y + 40, 208, b -> {
                    try { Helper.toggle(); }
                    catch (IOException e) { notifyPlayer("Ошибка записи настройки: " + e.getMessage()); }
                    update();
                });
                saveButton = button("Сохранить запись", x, y + 64, 208, b -> openSave(this));
            } else {
                interval = addRenderableWidget(new EditBox(font, x + 1, y + 41, 38, 18, Component.literal("Минуты от 1 до 60")));
                interval.setMaxLength(2);
                interval.setValue(draft);
                saveButton = button("Сохранить (1–60 мин)", x + 44, y + 40, 164, b -> save(minutes()));
                interval.setResponder(value -> { draft = value; update(); });
            }
            button("Назад", x, y + (mark == null ? 98 : 74), 208, b -> onClose());
            update();
        }
        private int minutes() {
            try { return Integer.parseInt(draft); }
            catch (NumberFormatException ignored) { return 0; }
        }
        private void save(int minutes) {
            if (Helper.save(mark, minutes)) {
                notifyPlayer("Сохранение WAV…");
                onClose();
            } else update();
        }
        private void update() {
            if (mark == null) {
                toggle.setMessage(Component.literal("Режим хелпера: " + (Helper.enabled() ? "вкл." : "выкл.")));
                status.setMessage(Component.literal(Helper.status()));
                saveButton.active = Helper.canSave();
            } else {
                int ticks = Helper.available(mark);
                int secs = (ticks + 49) / 50;
                status.setMessage(Component.literal(ticks == 0 ? "Запись больше недоступна" :
                        "Доступно: %d мин %02d сек".formatted(secs / 60, secs % 60)));
                saveButton.active = ticks > 0 && minutes() >= 1 && minutes() <= 60;
            }
        }
        @Override public void tick() { update(); }
        @Override public void removed() { Helper.dismiss(mark); }
        @Override public void onClose() { Platform.show(parent); }
        @Override public boolean isPauseScreen() { return false; }
    }
}
