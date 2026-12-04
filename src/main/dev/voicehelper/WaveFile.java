package dev.voicehelper;

import de.maxhenkel.voicechat.VoicechatClient;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class WaveFile {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    static final Path DIRECTORY = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir()
            .resolve("voicechat").resolve("helper-recordings");

    static void cleanInterruptedExports() throws IOException {
        if (!Files.isDirectory(DIRECTORY)) return;
        try (var files = Files.newDirectoryStream(DIRECTORY, ".voice-helper-*.part")) {
            for (Path file : files) {
                String[] parts = file.getFileName().toString().split("-");
                if (parts.length < 4) continue;
                try {
                    if (ProcessHandle.of(Long.parseLong(parts[2])).isEmpty()) removePartial(file);
                } catch (NumberFormatException ignored) { }
            }
        }
    }

    private record Sample(int slot, short[] pcm) {}

    static Path write(History.Frame[] frames, int start, LocalDateTime endTime,
                      UUID localPlayer, String localName) throws IOException {
        Map<UUID, List<Sample>> tracks = new LinkedHashMap<>();
        for (int slot = start; slot < frames.length; slot++) {
            for (var frame = frames[slot]; frame != null; frame = frame.next()) {
                tracks.computeIfAbsent(frame.player(), player -> new ArrayList<>())
                        .add(new Sample(slot - start, frame.samples()));
            }
        }
        if (tracks.isEmpty()) return null;

        Files.createDirectories(DIRECTORY);
        String id = UUID.randomUUID().toString();
        Path partial = Files.createDirectory(DIRECTORY.resolve(".voice-helper-" + ProcessHandle.current().pid() + "-" + id + ".part"));
        try {
            Set<String> used = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for (var track : tracks.entrySet()) {
                UUID player = track.getKey();
                String name = player.equals(localPlayer) ? localName : VoicechatClient.USERNAME_CACHE.getUsername(player);
                String filename = trackName(player, name, used);
                writeTrack(partial.resolve(filename), track.getValue(), frames.length - start);
            }
            Path result = DIRECTORY.resolve("voice-" + DATE.format(endTime) + "-" + id.substring(0, 8));
            return Files.move(partial, result);
        } finally { removePartial(partial); }
    }

    private static void removePartial(Path path) throws IOException {
        if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            try (var files = Files.newDirectoryStream(path, "*.wav")) {
                for (Path file : files) Files.deleteIfExists(file);
            }
        }
        Files.deleteIfExists(path);
    }

    private static String trackName(UUID player, String name, Set<String> used) {
        String base = name == null || name.isBlank() ? "system-" + player
                : name.replaceAll("[^a-zA-Z0-9_ -]", "_").strip();
        if (base.matches("(?i)CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) base = "_" + base;
        String filename = base + ".wav";
        for (int suffix = 2; !used.add(filename); suffix++) filename = base + "_" + suffix + ".wav";
        return filename;
    }

    private static void writeTrack(Path path, List<Sample> samples, int length) throws IOException {
            int bytes = length * History.SAMPLES * 2;
            ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
            header.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(bytes + 36);
            header.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
            header.putShort((short)1).putShort((short)1).putInt(History.RATE).putInt(History.RATE * 2);
            header.putShort((short)2).putShort((short)16).put("data".getBytes(StandardCharsets.US_ASCII)).putInt(bytes);
            try (var out = new BufferedOutputStream(Files.newOutputStream(path, StandardOpenOption.CREATE_NEW))) {
                out.write(header.array());
                byte[] silence = new byte[64 * 1024];
                ByteBuffer buffer = ByteBuffer.allocate(History.SAMPLES * 2).order(ByteOrder.LITTLE_ENDIAN);
                int nextSlot = 0;
                for (int index = 0; index < samples.size();) {
                    Sample sample = samples.get(index++);
                    writeSilence(out, silence, sample.slot - nextSlot);
                    var pcm = buffer.asShortBuffer();
                    pcm.put(sample.pcm);
                    while (index < samples.size() && samples.get(index).slot == sample.slot) {
                        short[] extra = samples.get(index++).pcm;
                        for (int i = 0; i < History.SAMPLES; i++)
                            pcm.put(i, (short)Math.clamp(pcm.get(i) + extra[i], Short.MIN_VALUE, Short.MAX_VALUE));
                    }
                    out.write(buffer.array());
                    nextSlot = sample.slot + 1;
                }
                writeSilence(out, silence, length - nextSlot);
            }
    }

    private static void writeSilence(OutputStream out, byte[] silence, int slots) throws IOException {
        for (int bytes = slots * History.SAMPLES * 2; bytes > 0; bytes -= silence.length)
            out.write(silence, 0, Math.min(bytes, silence.length));
    }
}
