package org.sawiq.collins.paper.store;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.sawiq.collins.paper.model.Screen;
import org.sawiq.collins.paper.model.Viewing;
import org.sawiq.collins.paper.room.PrivateRoom;
import org.sawiq.collins.paper.util.YouTubeQuality;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;
import java.util.logging.Logger;

public final class ScreenStore {
    private final Map<String, Screen> screens = new ConcurrentHashMap<>();

    /** Who made a screen. The name is only what they were called then, for display. */
    public record Owner(UUID id, String name) {}

    /**
     * Screen name (lower case) -> owner. Kept beside the screens instead of
     * inside {@link Screen}, so the many places that rebuild a Screen to
     * change one field cannot drop the owner. A screen without an entry has
     * no owner and is managed by admins only.
     */
    private final Map<String, Owner> owners = new ConcurrentHashMap<>();

    /** Screen name (lower case) -> who sees and hears it; kept beside the screens for the same reason. */
    private final Map<String, Viewing> viewings = new ConcurrentHashMap<>();

    /** The server-wide loudness and hear radius somebody set, or null = as shipped / as in config.yml. */
    private volatile Float globalVolume;
    private volatile Integer hearRadius;

    private final File file;
    private final Logger logger;
    private final IntSupplier defaultQuality;

    public ScreenStore(JavaPlugin plugin) {
        this(new File(plugin.getDataFolder(), "screens.yml"), plugin.getLogger(),
                () -> plugin.getConfig().getInt("video.defaultYouTubeQuality", YouTubeQuality.DEFAULT));
    }

    ScreenStore(File file, Logger logger, IntSupplier defaultQuality) {
        this.file = file;
        this.logger = logger;
        this.defaultQuality = defaultQuality;
    }

    public Collection<Screen> all() {
        return screens.values();
    }

    public Screen get(String name) {
        return screens.get(name.toLowerCase());
    }

    public void put(Screen screen) {
        screens.put(screen.name().toLowerCase(), screen);
    }

    public Screen remove(String name) {
        owners.remove(name.toLowerCase());
        viewings.remove(name.toLowerCase());
        return screens.remove(name.toLowerCase());
    }

    /** The screen's owner, or null when it has none. */
    public Owner ownerOf(String name) {
        return owners.get(name.toLowerCase());
    }

    /** Sets the screen's owner; null clears it. */
    public void setOwner(String name, Owner owner) {
        if (owner == null) owners.remove(name.toLowerCase());
        else owners.put(name.toLowerCase(), owner);
    }

    /** Who sees and hears the screen; never null. */
    public Viewing viewing(String name) {
        return viewings.getOrDefault(name.toLowerCase(), Viewing.DEFAULT);
    }

    public void setViewing(String name, Viewing viewing) {
        viewings.put(name.toLowerCase(), viewing);
    }

    public Float globalVolume() {
        return globalVolume;
    }

    public void setGlobalVolume(Float volume) {
        this.globalVolume = volume;
    }

    public Integer hearRadius() {
        return hearRadius;
    }

    public void setHearRadius(Integer radius) {
        this.hearRadius = radius;
    }

    public int countOwnedBy(UUID id) {
        int n = 0;
        for (Owner o : owners.values()) {
            if (o.id().equals(id)) n++;
        }
        return n;
    }

    public void load() {
        screens.clear();
        owners.clear();
        viewings.clear();
        globalVolume = null;
        hearRadius = null;
        if (!file.exists()) return;

        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        if (cfg.isSet("globalVolume")) globalVolume = (float) Math.max(0, Math.min(2, cfg.getDouble("globalVolume", 1)));
        if (cfg.isSet("hearRadius")) hearRadius = Math.max(1, Math.min(512, cfg.getInt("hearRadius")));
        if (!cfg.isConfigurationSection("screens")) return;

        for (String key : Objects.requireNonNull(cfg.getConfigurationSection("screens")).getKeys(false)) {
            String path = "screens." + key + ".";
            String name = cfg.getString(path + "name", key);
            String world = cfg.getString(path + "world", "world");
            int defaultYoutubeQuality = YouTubeQuality.sanitize(
                    defaultQuality.getAsInt(),
                    YouTubeQuality.DEFAULT
            );

            int x1 = cfg.getInt(path + "x1");
            int y1 = cfg.getInt(path + "y1");
            int z1 = cfg.getInt(path + "z1");
            int x2 = cfg.getInt(path + "x2");
            int y2 = cfg.getInt(path + "y2");
            int z2 = cfg.getInt(path + "z2");

            int axis = cfg.getInt(path + "axis", 0);
            String url = cfg.getString(path + "mp4Url", "");
            boolean playing = cfg.getBoolean(path + "playing", false);
            boolean loop = cfg.getBoolean(path + "loop", false);
            double volumeD = cfg.getDouble(path + "volume", 1.0);
            int youtubeQuality = YouTubeQuality.sanitize(
                    cfg.getInt(path + "youtubeQuality", defaultYoutubeQuality),
                    defaultYoutubeQuality
            );

            put(new Screen(
                    name,
                    world,
                    x1, y1, z1,
                    x2, y2, z2,
                    (byte) axis,
                    url == null ? "" : url,
                    playing,
                    loop,
                    (float) volumeD,
                    youtubeQuality
            ));

            String ownerId = cfg.getString(path + "owner");
            if (ownerId != null) {
                try {
                    setOwner(name, new Owner(UUID.fromString(ownerId), cfg.getString(path + "ownerName", "?")));
                } catch (IllegalArgumentException e) {
                    logger.warning("screens.yml: screen '" + name + "' has a broken owner '" + ownerId
                            + "'; treating it as having no owner.");
                }
            }

            UUID speaker = null;
            try {
                if (cfg.isSet(path + "speaker")) speaker = UUID.fromString(cfg.getString(path + "speaker", ""));
            } catch (IllegalArgumentException e) {
                logger.warning("screens.yml: screen '" + name + "' has a broken speaker; everybody hears it.");
            }
            PrivateRoom room = null;
            boolean hidden = cfg.getBoolean(path + "private", false);
            try {
                if (hidden) room = PrivateRoom.fromText(cfg.getString(path + "privateRoom", ""));
            } catch (IllegalArgumentException e) {
                logger.warning("screens.yml: the room of the private screen '" + name + "' is missing or broken;"
                        + " nobody is shown the screen until its owner points the TV Remote at it in the room.");
            }
            setViewing(name, new Viewing(
                    hidden,
                    room,
                    speaker,
                    speaker == null ? "" : cfg.getString(path + "speakerName", "?"),
                    Integer.signum(cfg.getInt(path + "front", 0))));
        }
    }

    public void save() {
        File folder = file.getParentFile();
        if (!folder.exists() && !folder.mkdirs()) {
            logger.warning("Failed to create data folder");
            return;
        }

        YamlConfiguration cfg = new YamlConfiguration();
        if (globalVolume != null) cfg.set("globalVolume", Double.parseDouble(globalVolume.toString())); // 0.8, not 0.800000011920929
        if (hearRadius != null) cfg.set("hearRadius", hearRadius);
        for (Screen s : all()) {
            String key = safeKey(s.name());
            String path = "screens." + key + ".";
            cfg.set(path + "name", s.name());
            cfg.set(path + "world", s.world());
            cfg.set(path + "x1", s.x1());
            cfg.set(path + "y1", s.y1());
            cfg.set(path + "z1", s.z1());
            cfg.set(path + "x2", s.x2());
            cfg.set(path + "y2", s.y2());
            cfg.set(path + "z2", s.z2());
            cfg.set(path + "axis", (int) s.axis());
            cfg.set(path + "mp4Url", s.mp4Url());
            cfg.set(path + "playing", s.playing());
            cfg.set(path + "loop", s.loop());
            cfg.set(path + "volume", (double) s.volume());
            cfg.set(path + "youtubeQuality", s.youtubeQuality());
            Owner owner = ownerOf(s.name());
            if (owner != null) {
                cfg.set(path + "owner", owner.id().toString());
                cfg.set(path + "ownerName", owner.name());
            }
            // Only what differs from the default, so the file of a server that
            // uses none of it looks as before.
            Viewing viewing = viewing(s.name());
            if (viewing.hidden()) cfg.set(path + "private", true);
            if (viewing.room() != null) cfg.set(path + "privateRoom", viewing.room().toText());
            if (viewing.speaker() != null) {
                cfg.set(path + "speaker", viewing.speaker().toString());
                cfg.set(path + "speakerName", viewing.speakerName());
            }
            if (viewing.front() != 0) cfg.set(path + "front", viewing.front());
        }

        try {
            cfg.save(file);
        } catch (IOException e) {
            logger.warning("Failed to save screens.yml: " + e.getMessage());
        }
    }

    private String safeKey(String screenName) {
        String n = screenName == null ? "" : screenName.trim().toLowerCase(Locale.ROOT);
        if (n.isEmpty()) n = "screen";
        return Base64.getUrlEncoder().withoutPadding().encodeToString(n.getBytes(StandardCharsets.UTF_8));
    }
}
