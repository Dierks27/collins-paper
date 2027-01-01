package org.sawiq.collins.paper.room;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who is in the room with one screen. Whoever steps out still counts for a
 * short grace, so walking in and out of the door does not start the video
 * over; in the doorway itself everything stays as it was.
 */
public final class Presence {

    private final Map<UUID, Long> lastInAtMs = new ConcurrentHashMap<>();

    /** Notes where the player is now. Returns whether they count as being there. */
    public boolean update(UUID player, Room.Place place, long nowMs, long graceMs) {
        Long last = lastInAtMs.get(player);
        boolean counted = last != null && nowMs - last <= graceMs;
        if (place == Room.Place.IN || (place == Room.Place.DOORWAY && counted)) {
            lastInAtMs.put(player, nowMs);
            return true;
        }
        if (!counted) lastInAtMs.remove(player);
        return counted;
    }

    public boolean contains(UUID player) {
        return lastInAtMs.containsKey(player);
    }

    public Set<UUID> players() {
        return Set.copyOf(lastInAtMs.keySet());
    }

    /** No grace: the player went elsewhere by teleport, or left the server. */
    public void forget(UUID player) {
        lastInAtMs.remove(player);
    }

    public void keepOnly(Set<UUID> online) {
        lastInAtMs.keySet().retainAll(online);
    }
}
