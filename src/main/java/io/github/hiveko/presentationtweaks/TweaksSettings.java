package io.github.hiveko.presentationtweaks;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The settings file, config/presentation-tweaks.properties: one line per switch, {@code key=true} or
 * {@code key=false}, and the values of the settings that are not plain switches. A missing key counts as on. The first time the game starts the file is written with every
 * switch, so the switches can be found and changed by hand; later only keys that are missing are added and the
 * player's own values stay. A switch that came over from Convenience Tweaks starts with the value that mod's file
 * holds for it, and the sky fade's settings with those of the separate Sky Fade mod ({@link #fromOtherFile}). Whenever the mod writes the file it writes it anew, so comment lines added by hand are
 * not kept. The file is read and written as UTF-8, and a backslash in a hand-added line survives a rewrite.
 * A file that cannot be read (a broken {@code \\u} escape, say) is left alone: the switches count as on and the
 * file is only written again when a switch is changed in the game.
 * <p>
 * The same code as Convenience Tweaks' settings file.
 */
public final class TweaksSettings {
    private static final Logger LOGGER = LoggerFactory.getLogger("Presentation Tweaks");
    private static Properties props = null;
    /** The file is there but could not be read: don't write over it just to add missing keys. */
    private static boolean unreadable = false;
    /** Values set in this session that the file does not have yet, because it could not be read or written. */
    private static final java.util.Map<String, String> PENDING = new java.util.HashMap<>();

    private TweaksSettings() {}

    public static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("presentation-tweaks.properties");
    }

    /**
     * The value of a key, or the fallback when the key is not in the file. Uses the file as it was last read:
     * {@link #writeMissing} (the first step of every reload) and {@link #set} read it anew, so a reload reads the
     * file once and not once per switch.
     */
    public static synchronized String get(String key, String fallback) {
        Properties p = props != null ? props : load();
        return p.getProperty(key, fallback);
    }

    /** Sets a key and writes the file. False when the file could not be written. */
    public static synchronized boolean set(String key, String value) {
        Properties p = load();
        p.setProperty(key, value == null ? "" : value);
        // Kept beside the file until a write has it: the settings are read again right after a change, and a value
        // that is not in the file would otherwise be gone at once.
        PENDING.put(key, value == null ? "" : value);
        if (unreadable) {
            // The file is there but could not be read. Writing now would replace all of it with this one line, so
            // the value is used from memory only.
            LOGGER.warn("{} was left as it is, because it could not be read; {} is kept for this session only", file(), key);
            return false;
        }
        return write(p);
    }

    /**
     * The value another settings file in the config folder holds for a key, or null when that file or the key is not
     * there or the file cannot be read. For what came over from Convenience Tweaks (that mod keeps lines it no longer
     * knows, so the old value is still there after it was updated) and from Sky Fade. The file is only read.
     */
    public static String fromOtherFile(String name, String key) {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(name);
        if (!Files.isRegularFile(file)) return null;
        try {
            Properties old = new Properties();
            old.load(new StringReader(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)));
            return old.getProperty(key);
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    /** Adds the keys that are not in the file yet, with {@link Tweaks#defaultValue}. */
    static synchronized void writeMissing(List<String> keys) {
        Properties p = load();
        boolean missing = false;
        for (String k : keys) {
            if (!p.containsKey(k)) {
                p.setProperty(k, Tweaks.defaultValue(k));
                missing = true;
            }
        }
        if (missing && !unreadable) write(p);
    }

    private static Properties load() {
        Properties loaded = new Properties();
        Path file = file();
        unreadable = false;
        if (Files.isRegularFile(file)) {
            try {
                // bytes that are not UTF-8 become a replacement character instead of an error
                loaded.load(new StringReader(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)));
            } catch (IOException | IllegalArgumentException e) { // IllegalArgumentException: a malformed unicode escape
                LOGGER.warn("Could not read {}; every switch counts as on until it is fixed", file, e);
                loaded = new Properties();
                unreadable = true;
            }
        }
        // changes that no write has taken yet stay in force (see set)
        PENDING.forEach(loaded::setProperty);
        props = loaded;
        return props;
    }

    /** Writes the file in the switches' order, with a short explanation, keeping keys the mod does not know. */
    private static boolean write(Properties p) {
        Path file = file();
        Path fresh = null;
        try {
            Files.createDirectories(file.getParent());
            // Written beside the file and moved over it, so a write that stops half way leaves the old file whole.
            fresh = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
            try (BufferedWriter w = Files.newBufferedWriter(fresh, StandardCharsets.UTF_8)) {
                w.write("# Presentation Tweaks: true = on, false = off. Read when the game starts.\n");
                for (String k : Tweaks.FILE_KEYS) {
                    if (p.containsKey(k)) w.write(line(k, p.getProperty(k)));
                }
                for (String k : p.stringPropertyNames()) {
                    if (!Tweaks.FILE_KEYS.contains(k)) w.write(line(k, p.getProperty(k)));
                }
            }
            try {
                Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException plain) {
                Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
            }
            PENDING.clear();
            return true;
        } catch (IOException e) {
            LOGGER.warn("Could not write {}", file, e);
            try {
                // only the file this try made; its name is its own
                if (fresh != null) Files.deleteIfExists(fresh);
            } catch (IOException ignored) {
                // nothing more to do; the next write replaces it
            }
            return false;
        }
    }

    /**
     * One {@code key=value} line that {@link Properties#load} reads back as the same key and value: backslashes, line
     * breaks, a leading space in the value and, in the key, the characters that would end it are escaped. The mod's own
     * keys and values need none.
     */
    static String line(String key, String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (c == '\\' || c == ' ' || c == '=' || c == ':' || c == '#' || c == '!') out.append('\\');
            appendEscaped(out, c);
        }
        out.append('=');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' || (i == 0 && c == ' ')) out.append('\\');
            appendEscaped(out, c);
        }
        return out.append('\n').toString();
    }

    private static void appendEscaped(StringBuilder out, char c) {
        switch (c) {
            case '\n' -> out.append("\\n");
            case '\r' -> out.append("\\r");
            case '\t' -> out.append("\\t");
            case '\f' -> out.append("\\f");
            default -> out.append(c);
        }
    }
}
