package org.sawiq.collins.paper.room;

import java.util.Set;

/**
 * The closed room a screen stands in, as found by {@link RoomSearch}.
 *
 * @param side  the side of the screen it lies on, -1 or +1 (see {@link org.sawiq.collins.paper.model.Viewing})
 * @param cells every block position one can be in, see {@link RoomSearch#key}
 * @param edges the doors, gates, windows and bars around it
 * @param reach how far the room's farthest corner is from the middle of the screen
 */
public record Room(int side, Set<Long> cells, Set<Long> edges, double reach) {

    /** Where somebody is, as seen from a room. */
    public enum Place { IN, DOORWAY, OUT }

    public Place placeOf(double x, double y, double z) {
        long key = RoomSearch.key((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        if (cells.contains(key)) return Place.IN;
        return edges.contains(key) ? Place.DOORWAY : Place.OUT;
    }

    /** Whether the block is part of the room or of its walls. */
    public boolean touches(int x, int y, int z) {
        for (int[] d : RoomSearch.DIRECTIONS) {
            if (cells.contains(RoomSearch.key(x + d[0], y + d[1], z + d[2]))) return true;
        }
        return cells.contains(RoomSearch.key(x, y, z));
    }

    /** Whether nobody is in this room who was not in {@code other}: the same one, or a part of it. */
    public boolean isPartOf(Room other) {
        return side == other.side && other.cells.containsAll(cells);
    }

    public int size() {
        return cells.size();
    }
}
