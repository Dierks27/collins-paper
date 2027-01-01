package org.sawiq.collins.paper.room;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.sawiq.collins.paper.model.Screen;
import org.sawiq.collins.paper.state.CollinsRuntimeState;
import org.sawiq.collins.paper.store.ScreenStore;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Keeps every screen's closed room ({@link RoomSearch}) and who is in it
 * ({@link Presence}) up to date. Where a screen stands in no closed room,
 * everybody within the hear radius counts as being there, unless the screen is
 * private: then nobody does, until it has a closed room again.
 *
 * <p>A room is looked for when a player comes near, again every
 * {@link #LOOK_AGAIN_MS} (not every plugin announces the blocks it changes)
 * and soon after a block near the screen changed. On Folia the blocks are
 * read on the region thread of the screen.</p>
 */
public final class Rooms implements Listener, Audience.Seats {

    private static final long LOOK_AGAIN_MS = 30_000L;
    private static final long AFTER_CHANGE_MS = 1_000L;
    private static final long REST_MS = 5_000L;
    /** Blocks looked at per tick and screen. */
    private static final int BLOCKS_PER_TICK = 4_000;
    /** How near a player or a changed block has to be to matter, in blocks. */
    private static final int NEARBY = 96;

    /** What is known about one screen. */
    private static final class Known {
        final Screen shape;
        final int front;
        final Presence presence;
        volatile List<Room> rooms = List.of();
        /** Of a private screen: the room as it was when it became private (or was first found after a start). */
        volatile Room agreed;
        /** Whether it was looked for at all yet. */
        volatile boolean looked;
        volatile boolean looking;
        volatile long lookAtMs;
        volatile long lookedAtMs;

        Known(Screen shape, int front, Known old) {
            this.shape = shape;
            this.front = front;
            if (old == null || !old.sameShape(shape)) {
                this.presence = new Presence();
                return;
            }
            // Only the front became known: whoever is in the room stays in it.
            this.presence = old.presence;
            this.rooms = old.rooms.stream().filter(r -> r.side() == front).toList();
            this.looked = old.looked && rooms.isEmpty() == old.rooms.isEmpty();
        }

        boolean sameShape(Screen s) {
            return shape.world().equals(s.world()) && shape.axis() == s.axis()
                    && shape.x1() == s.x1() && shape.y1() == s.y1() && shape.z1() == s.z1()
                    && shape.x2() == s.x2() && shape.y2() == s.y2() && shape.z2() == s.z2();
        }
    }

    private final JavaPlugin plugin;
    private final ScreenStore store;
    private final CollinsRuntimeState runtime;
    private final Predicate<UUID> hasMod;
    private final int maxBlocks;
    private final long graceMs;
    private final Map<String, Known> known = new ConcurrentHashMap<>();

    public Rooms(JavaPlugin plugin, ScreenStore store, CollinsRuntimeState runtime, Predicate<UUID> hasMod) {
        this.plugin = plugin;
        this.store = store;
        this.runtime = runtime;
        this.hasMod = hasMod;
        this.maxBlocks = Math.max(1, Math.min(200_000, plugin.getConfig().getInt("sound.maxRoomBlocks", 40_000)));
        this.graceMs = Math.max(0L, Math.min(60_000L,
                Math.round(plugin.getConfig().getDouble("sound.graceSeconds", 4) * 1000)));
    }

    // ==================== Asked by the others ====================

    @Override
    public boolean isIn(UUID player, Screen s) {
        return known(s).presence.contains(player);
    }

    @Override
    public boolean canHear(UUID player, Screen s) {
        return hasMod.test(player) && isIn(player, s);
    }

    /** Whether the player may know that this screen exists. */
    public boolean mayKnow(Player p, Screen s) {
        return !store.viewing(s.name()).hidden() || isIn(p.getUniqueId(), s);
    }

    /** The players in the room who have the client mod, as {@code viewer} can see them. */
    public List<Player> listeners(Player viewer, Screen s) {
        return known(s).presence.players().stream()
                .filter(hasMod)
                .map(Bukkit::getPlayer)
                .filter(p -> p != null && viewer.canSee(p))
                .sorted(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** The screen's closed rooms, empty when it has none. */
    public List<Room> roomsOf(Screen s) {
        return known(s).rooms;
    }

    /** The farthest corner of any room of this screen, for the radius the client mod is given. */
    public double reachOf(Screen s) {
        double reach = 0;
        for (Room r : known(s).rooms) reach = Math.max(reach, r.reach());
        return reach;
    }

    /**
     * Looks for the closed room the player is in, on their side of the screen,
     * right now and in one go. Returns null when there is none, or they are
     * not in it. For the rare moment somebody makes a screen private and
     * wants an answer.
     */
    public Room lookNow(Player p, Screen s) {
        World world = p.getWorld();
        if (!world.getName().equals(s.world())) return null;
        Location eye = p.getEyeLocation();
        int front = RoomSearch.sideOf(s, eye.getX(), eye.getY(), eye.getZ());
        RoomSearch search = new RoomSearch(new WorldBlocks(world), s, front, maxBlocks);
        search.step(Integer.MAX_VALUE);
        List<Room> rooms = search.rooms();
        if (rooms.isEmpty() || rooms.get(0).placeOf(eye.getX(), eye.getY(), eye.getZ()) == Room.Place.OUT) return null;
        return rooms.get(0);
    }

    /** Takes over the room {@link #lookNow} found; the screen's front has to be that side by now. */
    public void settle(Screen s, Room room) {
        Known k = known(s);
        k.rooms = List.of(room);
        k.agreed = room;
        k.looked = true;
        for (Player p : Bukkit.getOnlinePlayers()) place(p, s);
    }

    private Known known(Screen s) {
        int front = store.viewing(s.name()).front();
        return known.compute(s.name().toLowerCase(), (k, old) ->
                old != null && old.front == front && old.sameShape(s) ? old : new Known(s, front, old));
    }

    // ==================== Who is where ====================

    /** Looks where everybody is and searches the rooms that are due. Runs twice a second. */
    public void update(Collection<? extends Player> players) {
        known.keySet().removeIf(name -> store.get(name) == null);
        for (Screen s : store.all()) {
            boolean nearby = false;
            for (Player p : players) {
                Audience.Viewer v = viewer(p);
                if (s.world().equals(v.world()) && Audience.distance(v, s) <= NEARBY + reachOf(s)) nearby = true;
                place(p, s);
            }
            if (nearby) lookWhenDue(s);
        }
    }

    /** The same for one player, who just arrived somewhere else: what was before does not count. */
    public void moved(Player p) {
        for (Screen s : store.all()) {
            known(s).presence.forget(p.getUniqueId());
            place(p, s);
        }
    }

    private void place(Player p, Screen s) {
        Known k = known(s);
        UUID id = p.getUniqueId();
        if (!p.getWorld().getName().equals(s.world())) {
            k.presence.forget(id);
            return;
        }
        k.presence.update(id, placeOf(p, s, k), System.currentTimeMillis(), graceMs);
    }

    private Room.Place placeOf(Player p, Screen s, Known k) {
        if (k.rooms.isEmpty()) {
            // Not looked yet: nobody, for a moment. Otherwise every start
            // would begin with sound in the rooms next door.
            boolean open = k.looked && !store.viewing(s.name()).hidden();
            return open && Audience.distance(viewer(p), s) <= runtime.hearRadius ? Room.Place.IN : Room.Place.OUT;
        }
        // The eyes, not the feet: somebody sitting has their feet in the floor.
        Location eye = p.getEyeLocation();
        Room.Place place = Room.Place.OUT;
        for (Room r : k.rooms) {
            Room.Place here = r.placeOf(eye.getX(), eye.getY(), eye.getZ());
            if (here.ordinal() < place.ordinal()) place = here;
        }
        return place;
    }

    public static Audience.Viewer viewer(Player p) {
        Location at = p.getLocation();
        return new Audience.Viewer(p.getUniqueId(), p.getWorld().getName(), at.getX(), at.getY(), at.getZ());
    }

    public void forgetPlayer(UUID uuid) {
        for (Known k : known.values()) k.presence.forget(uuid);
    }

    public void forgetMissingPlayers(Set<UUID> online) {
        for (Known k : known.values()) k.presence.keepOnly(online);
    }

    // ==================== Searching ====================

    /** Search this screen's room again at the next opportunity, whatever it was before. */
    public void lookAgain(Screen s) {
        Known k = known(s);
        k.agreed = null;
        k.lookAtMs = 0L;
    }

    private void lookWhenDue(Screen s) {
        Known k = known(s);
        World world = Bukkit.getWorld(s.world());
        if (world == null || k.looking || System.currentTimeMillis() < k.lookAtMs) return;
        k.looking = true;
        k.lookAtMs = System.currentTimeMillis() + LOOK_AGAIN_MS;
        double[] middle = RoomSearch.middleOf(s);
        RoomSearch[] search = new RoomSearch[1];
        Bukkit.getRegionScheduler().runAtFixedRate(plugin, new Location(world, middle[0], middle[1], middle[2]), t -> {
            boolean done = false;
            try {
                if (search[0] == null) search[0] = new RoomSearch(new WorldBlocks(world), s, k.front, maxBlocks);
                done = search[0].step(BLOCKS_PER_TICK);
                if (done) found(s, k, search[0]);
            } catch (RuntimeException e) {
                done = true;
                plugin.getLogger().warning("Could not look for the room of a screen: " + e);
            } finally {
                if (done) {
                    t.cancel();
                    k.looking = false;
                    k.lookedAtMs = System.currentTimeMillis();
                }
            }
        }, 1L, 1L);
    }

    private void found(Screen s, Known k, RoomSearch search) {
        List<Room> rooms = search.rooms();
        boolean keep = search.undecided();
        if (store.viewing(s.name()).hidden()) {
            // The room of a private screen never grows by itself, so a hole in
            // the wall does not tell the neighbours.
            keep = rooms.isEmpty() || (k.agreed != null && !rooms.get(0).isPartOf(k.agreed));
            if (!keep && k.agreed == null) k.agreed = rooms.get(0);
        }
        if (!keep) k.rooms = rooms;
        k.looked = true;
        if (search.undecided()) k.lookAtMs = Math.min(k.lookAtMs, System.currentTimeMillis() + REST_MS);
    }

    private void changed(Block b) {
        long now = System.currentTimeMillis();
        for (Screen s : store.all()) {
            if (!s.world().equals(b.getWorld().getName())) continue;
            Known k = known(s);
            boolean matters = false;
            for (Room r : k.rooms) matters |= r.touches(b.getX(), b.getY(), b.getZ());
            if (k.rooms.isEmpty()) {
                matters = Audience.distance(new Audience.Viewer(null, s.world(), b.getX(), b.getY(), b.getZ()), s) <= NEARBY;
            }
            if (matters) k.lookAtMs = Math.min(k.lookAtMs, Math.max(now + AFTER_CHANGE_MS, k.lookedAtMs + REST_MS));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        changed(e.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        changed(e.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        e.getBlocks().forEach(this::changed);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        e.getBlocks().forEach(this::changed);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        e.blockList().forEach(this::changed);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().forEach(this::changed);
    }
}
