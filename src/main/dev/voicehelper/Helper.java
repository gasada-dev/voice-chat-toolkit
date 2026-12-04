package dev.voicehelper;

import de.maxhenkel.voicechat.voice.client.*;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class Helper {
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("voice-helper.enabled");
    private static ClientVoicechat owner;
    private static ClientVoicechatConnection link;
    private static History history;
    private static Mark pending;
    private static History.Frame[] selection;
    private static boolean enabled, exporting;

    static synchronized void load() {
        enabled = Files.exists(CONFIG);
        refresh();
        try { WaveFile.cleanInterruptedExports(); }
        catch (IOException e) { System.getLogger("VoiceHelper").log(System.Logger.Level.WARNING, "Cleaning partial recordings", e); }
    }

    static synchronized void toggle() throws IOException {
        if (enabled) Files.deleteIfExists(CONFIG);
        else {
            Files.createDirectories(CONFIG.getParent());
            Files.writeString(CONFIG, "true\n");
        }
        enabled = !enabled;
        refresh();
    }
    static synchronized boolean enabled() { return enabled; }

    public static synchronized void connected(ClientVoicechat client, ClientVoicechatConnection connection) {
        owner = client;
        link = connection;
        refresh();
    }
    public static synchronized void disconnected(ClientVoicechat client) {
        if (owner == client) {
            owner = null;
            link = null;
            refresh();
        }
    }
    private static boolean allowed() { return link != null && link.getData().allowRecording(); }
    private static void refresh() {
        pending = null;
        selection = null;
        history = enabled && allowed() ? new History() : null;
    }
    static synchronized String status() {
        if (!enabled) return "Режим хелпера выключен";
        if (link == null) return "Ожидание подключения к голосовому чату";
        if (!allowed()) return "На сервере запрещена запись";
        return exporting ? "Сохранение WAV…" : "Идёт запись";
    }
    static synchronized void tick() { if (history != null) history.expire(); }

    public static synchronized void incoming(ClientVoicechat client, UUID player, Object channel, java.util.function.Supplier<short[]> samples) {
        if (history != null && owner == client) history.append(player, channel, samples.get(), 2);
    }
    public static synchronized void microphone(ClientVoicechatConnection connection, Object channel, short[] samples) {
        if (history != null && link == connection) history.append(link.getData().getPlayerUUID(), channel, samples, 1);
    }

    record Mark(LocalDateTime date) {}
    static synchronized boolean canSave() { return history != null && !exporting; }
    static synchronized Mark mark() {
        if (!canSave()) return null;
        pending = new Mark(LocalDateTime.now());
        selection = history.snapshot(history.mark(), 60);
        return pending;
    }
    static synchronized int available(Mark mark) {
        return mark != null && mark == pending ? selection.length : 0;
    }
    static synchronized void dismiss(Mark mark) {
        if (mark == pending) {
            pending = null;
            selection = null;
        }
    }
    static synchronized boolean save(Mark mark, int minutes) {
        if (exporting || minutes < 1 || minutes > 60 || available(mark) == 0) return false;
        int start = Math.max(0, selection.length - minutes * 60 * 50);
        History.Frame[] snapshot = selection;
        UUID localPlayer = link.getData().getPlayerUUID();
        String localName = net.minecraft.client.Minecraft.getInstance().getUser().getName();
        dismiss(mark);
        exporting = true;
        CompletableFuture.runAsync(() -> {
            Path folder;
            try {
                folder = WaveFile.write(snapshot, start, mark.date, localPlayer, localName);
            }
            catch (Exception e) {
                Ui.notifyPlayer("Ошибка сохранения записи: " + e.getMessage());
                return;
            }
            finally { synchronized (Helper.class) { exporting = false; } }
            if (folder == null) Ui.notifyPlayer("За выбранный интервал голосов не было");
            else Ui.notifyRecording(folder);
        });
        return true;
    }
}
