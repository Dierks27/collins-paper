package org.sawiq.collins.paper.net;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.sawiq.collins.paper.model.Screen;
import org.sawiq.collins.paper.room.Audience;
import org.sawiq.collins.paper.room.Rooms;
import org.sawiq.collins.paper.state.CollinsRuntimeState;
import org.sawiq.collins.paper.store.ScreenStore;
import org.sawiq.collins.paper.util.UrlPolicy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tells every player's client mod which screens there are. Each player gets a
 * list of their own (see {@link Audience}): the screens near them in their
 * world, with sound only for those who are in the room, and no private screen
 * for anybody who is not in it.
 */
public final class CollinsMessenger {

    private final JavaPlugin plugin;
    private final ScreenStore store;
    private final CollinsRuntimeState runtime;
    private final Rooms rooms;
    private final Set<UUID> moddedPlayers;
    private final Set<UUID> outdatedModdedPlayers;
    private final UrlPolicy urlPolicy;
    private final int pictureRadius;

    /** What each player was told last, apart from the running time. */
    private final Map<UUID, Told> lastTold = new ConcurrentHashMap<>();

    private record Told(int radius, List<Audience.Shown> screens) {}

    private volatile boolean broadcastScheduled;

    public CollinsMessenger(JavaPlugin plugin, ScreenStore store, CollinsRuntimeState runtime, Rooms rooms,
                            Set<UUID> moddedPlayers, Set<UUID> outdatedModdedPlayers, UrlPolicy urlPolicy) {
        this.plugin = plugin;
        this.store = store;
        this.runtime = runtime;
        this.rooms = rooms;
        this.moddedPlayers = moddedPlayers;
        this.outdatedModdedPlayers = outdatedModdedPlayers;
        this.urlPolicy = urlPolicy;
        this.pictureRadius = Math.max(1, Math.min(512, plugin.getConfig().getInt("sound.pictureRadius", 48)));
    }

    public void sendSync(Player player) {
        send(player, toldTo(player));
    }

    /** Sends a player their list when it is another one than they have, e.g. after they left a room. */
    public void sendIfChanged(Player player) {
        Told told = toldTo(player);
        if (!told.equals(lastTold.get(player.getUniqueId()))) send(player, told);
    }

    /** Keeps the clock of everybody who has a playing screen in step. */
    public void sendActiveSync() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Told told = toldTo(p);
            if (told.screens().stream().anyMatch(s -> s.screen().playing())) send(p, told);
        }
    }

    /** Sends every online player their own list. */
    public void broadcastSync() {
        for (Player p : Bukkit.getOnlinePlayers()) sendSync(p);
    }

    public void forgetPlayer(UUID uuid) {
        if (uuid != null) lastTold.remove(uuid);
    }

    public void requestBroadcastSync() {
        if (broadcastScheduled) return;
        broadcastScheduled = true;

        // Folia-safe: coalesce broadcasts on the global region tick instead
        // of BukkitScheduler (unsupported on Folia). Plugin messaging and
        // iterating Bukkit.getOnlinePlayers() are fine from the global
        // region thread.
        Bukkit.getGlobalRegionScheduler().execute(plugin, () -> {
            broadcastScheduled = false;
            broadcastSync();
        });
    }

    private Told toldTo(Player p) {
        Told last = lastTold.get(p.getUniqueId());
        List<Audience.Shown> shown = Audience.shownTo(Rooms.viewer(p), store.all(),
                s -> store.viewing(s.name()), rooms, pictureRadius,
                s -> last != null && last.screens().stream().anyMatch(had -> had.screen().name().equals(s.name())));
        // The mod knows one radius for all its screens and switches a screen
        // off beyond it, so it must reach the far corner of any room they are in.
        double radius = pictureRadius + Audience.PICTURE_MARGIN;
        for (Audience.Shown s : shown) {
            if (!rooms.isIn(p.getUniqueId(), s.screen())) continue;
            radius = Math.max(radius, Math.ceil(rooms.reachOf(s.screen())) + 4);
        }
        return new Told((int) radius, shown);
    }

    private void send(Player player, Told told) {
        // No mod, or it has not introduced itself yet: the message would be
        // lost, and must not be remembered as told.
        if (!player.getListeningPluginChannels().contains("collins:main")) return;
        try {
            List<SyncMessage.Entry> entries = new ArrayList<>();
            for (Audience.Shown shown : told.screens()) entries.add(entry(shown));
            byte[] payload = new SyncMessage(runtime.globalVolume, told.radius(), System.currentTimeMillis(),
                    online(moddedPlayers), entries, online(outdatedModdedPlayers)).toBytes();
            player.sendPluginMessage(plugin, "collins:main", payload);
            lastTold.put(player.getUniqueId(), told);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to send SYNC to " + player.getName() + ": " + e.getMessage());
        }
    }

    private SyncMessage.Entry entry(Audience.Shown shown) {
        Screen s = shown.screen();
        // Last line of defence: an address that may not play is never
        // handed to a client, whatever the store says.
        boolean sendable = urlPolicy.mayPlay(s.mp4Url());
        CollinsRuntimeState.Playback pb = runtime.get(s.name());
        return new SyncMessage.Entry(s,
                s.mp4Url() == null || !sendable ? "" : s.mp4Url(),
                s.playing() && sendable,
                shown.heard() ? s.volume() : 0f,
                pb.startEpochMs,
                pb.basePosMs);
    }

    private static List<UUID> online(Set<UUID> players) {
        return Bukkit.getOnlinePlayers().stream().map(Player::getUniqueId).filter(players::contains).toList();
    }
}
