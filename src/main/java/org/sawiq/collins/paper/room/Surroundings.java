package org.sawiq.collins.paper.room;

import org.sawiq.collins.paper.model.Screen;
import org.sawiq.collins.paper.room.Room.Place;

import java.util.List;
import java.util.Set;

/**
 * What {@link RoomSearch} found around a screen, and who hears it there. Each
 * side of the screen is looked at by itself: where it has a closed room that
 * room counts, where it has none whoever is on that side and near enough.
 * Only the front is looked at, or both sides as long as it is not known.
 *
 * @param rooms the closed rooms
 * @param open  the sides (-1, +1) without one
 */
public record Surroundings(List<Room> rooms, Set<Integer> open) {

    public static final Surroundings NONE = new Surroundings(List.of(), Set.of());

    /** Where a player's eyes are; near enough on an open side counts as in. */
    public Place placeOf(Screen s, double x, double y, double z, int hearRadius) {
        Place place = Place.OUT;
        for (Room r : rooms) {
            Place here = r.placeOf(x, y, z);
            if (here.ordinal() < place.ordinal()) place = here;
        }
        boolean near = open.contains(RoomSearch.sideOf(s, x, y, z)) && RoomSearch.distance(s, x, y, z) <= hearRadius;
        return near ? Place.IN : place;
    }

    /**
     * The side somebody watches from, or 0 when that cannot be told. Being in
     * a closed room tells it; being near tells it only where there is no
     * closed room at all. Otherwise whoever points at the back of the theater's
     * wall from outdoors would take the sound out of the theater.
     */
    public int frontFor(Screen s, double x, double y, double z, int hearRadius) {
        for (Room r : rooms) {
            if (r.placeOf(x, y, z) == Place.IN) return r.side();
        }
        boolean near = rooms.isEmpty() && placeOf(s, x, y, z, hearRadius) == Place.IN;
        return near ? RoomSearch.sideOf(s, x, y, z) : 0;
    }

    /** How far from the middle of the screen somebody can be who hears it. */
    public double reach(int hearRadius) {
        double reach = open.isEmpty() ? 0 : hearRadius;
        for (Room r : rooms) reach = Math.max(reach, r.reach());
        return reach;
    }

    /** What of it is left once the front is known. */
    Surroundings on(int front) {
        return new Surroundings(rooms.stream().filter(r -> r.side() == front).toList(),
                open.contains(front) ? Set.of(front) : Set.of());
    }
}
