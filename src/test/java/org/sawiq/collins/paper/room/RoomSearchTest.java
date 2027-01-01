package org.sawiq.collins.paper.room;

import org.junit.jupiter.api.Test;
import org.bukkit.util.BoundingBox;
import org.sawiq.collins.paper.model.Screen;
import org.sawiq.collins.paper.room.Room.Place;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomSearchTest {

    private static final int MAX = 2_000;

    /** Real shapes: a slab in the lower or upper half, and a stair (its step) leaning on one side. */
    private static final BoundingBox LOWER = new BoundingBox(0, 0, 0, 1, 0.5, 1), UPPER = new BoundingBox(0, 0.5, 0, 1, 1, 1);
    private static final int SLAB = WorldBlocks.sidesOf(List.of(LOWER));
    private static final int TOP_SLAB = WorldBlocks.sidesOf(List.of(UPPER));
    private static final int STAIR_NORTH = WorldBlocks.sidesOf(List.of(LOWER, new BoundingBox(0, 0.5, 0, 1, 1, 0.5)));
    private static final int STAIR_EAST = WorldBlocks.sidesOf(List.of(LOWER, new BoundingBox(0.5, 0.5, 0, 1, 1, 1)));

    /** Air from y 0 to 40, sky above and below. */
    private static final class World implements RoomSearch.Blocks {
        final Map<String, Integer> blocks = new HashMap<>();

        @Override
        public int sides(int x, int y, int z) {
            if (y < 0 || y > 40) return RoomSearch.SKY;
            return blocks.getOrDefault(x + " " + y + " " + z, 0);
        }

        World set(int x, int y, int z, int sides) {
            blocks.put(x + " " + y + " " + z, sides);
            return this;
        }

        /** Walls, floor and ceiling round the air between the two corners. */
        World room(int x1, int y1, int z1, int x2, int y2, int z2) {
            for (int x = x1 - 1; x <= x2 + 1; x++) {
                for (int y = y1 - 1; y <= y2 + 1; y++) {
                    for (int z = z1 - 1; z <= z2 + 1; z++) {
                        boolean inside = x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2;
                        if (!inside) set(x, y, z, RoomSearch.WALL);
                    }
                }
            }
            return this;
        }
    }

    /** 4 x 3 in the north wall (z = -1) of the room built by {@link #theater}. */
    private static final Screen SCREEN = new Screen("tv", "world", 3, 11, -1, 6, 13, -1, (byte) 0, "", false, false, 1f, 720);

    /** 10 x 5 x 12 blocks of air, x 0..9, y 10..14, z 0..11. */
    private static World theater() {
        return new World().room(0, 10, 0, 9, 14, 11);
    }

    private static RoomSearch search(World w, int front) {
        RoomSearch s = new RoomSearch(w, SCREEN, front, MAX);
        int steps = 0;
        while (!s.step(50)) assertTrue(++steps < 1_000, "never ends");
        return s;
    }

    private static Room only(RoomSearch s) {
        List<Room> rooms = s.rooms();
        assertEquals(1, rooms.size());
        return rooms.get(0);
    }

    @Test
    void findsTheWholeRoomAndNothingElse() {
        Room r = only(search(theater(), 1));
        assertEquals(10 * 5 * 12, r.size());
        assertEquals(1, r.side());
        assertEquals(Place.IN, r.placeOf(9.9, 14.9, 11.9));
        assertEquals(Place.OUT, r.placeOf(10.5, 11, 5), "in the wall");
        assertEquals(Place.OUT, r.placeOf(5, 8, 5), "the room below");
        assertEquals(Place.OUT, r.placeOf(-0.1, 11, 5), "just past the edge");
        // from (5, 12.5, -0.5) to the middle of the block at (9, 10, 11) or (0, 10, 11)
        assertEquals(Math.sqrt(4.5 * 4.5 + 2 * 2 + 12 * 12), r.reach(), 1e-9);
    }

    @Test
    void aDoorIsAWallAlsoWhenOpen() {
        World w = theater();
        w.set(10, 10, 5, RoomSearch.EDGE).set(10, 11, 5, RoomSearch.EDGE);
        Room r = only(search(w, 1));
        assertEquals(10 * 5 * 12, r.size());
        assertEquals(Place.DOORWAY, r.placeOf(10.5, 11.6, 5.5));
        assertEquals(Place.OUT, r.placeOf(11.5, 11.6, 5.5));
    }

    @Test
    void aGapInTheWallMakesItNoRoom() {
        World w = theater();
        w.set(10, 10, 5, 0);
        RoomSearch s = search(w, 1);
        assertTrue(s.rooms().isEmpty());
        assertFalse(s.undecided());
    }

    @Test
    void anArchwayJoinsTwoRooms() {
        World w = new World().room(11, 10, 0, 15, 14, 11);
        w.blocks.putAll(theater().blocks);
        w.room(11, 10, 0, 15, 14, 11).set(10, 10, 5, 0);
        // the second room's walls were laid over the first one's side only
        assertEquals(10 * 5 * 12 + 5 * 5 * 12 + 1, only(search(w, 1)).size());
    }

    @Test
    void aRoomIsPartOfWhatItWasUntilItGrows() {
        World w = theater();
        Room before = only(search(w, 1));
        w.set(4, 10, 6, RoomSearch.WALL); // a table
        assertTrue(only(search(w, 1)).isPartOf(before));
        w.set(4, 10, 6, 0);
        assertTrue(only(search(w, 1)).isPartOf(before));
        w.set(10, 12, 5, 0).set(11, 12, 5, RoomSearch.WALL); // a niche knocked into the wall
        for (int y = 11; y <= 13; y++) for (int z = 4; z <= 6; z++) if (y != 12 || z != 5) w.set(11, y, z, RoomSearch.WALL);
        assertFalse(only(search(w, 1)).isPartOf(before));
    }

    @Test
    void outdoorsAndTooBigAreNoRooms() {
        assertTrue(search(new World(), 1).rooms().isEmpty());
        World hall = new World().room(-20, 5, 0, 20, 30, 40);
        assertTrue(search(hall, 1).rooms().isEmpty());
    }

    @Test
    void stairsAndSlabsCloseARoofOrAFloor() {
        World w = theater();
        // A roof of stairs: their flat bottom is turned to the room. A floor of slabs likewise.
        for (int x = 0; x <= 9; x++) {
            for (int z = 0; z <= 11; z++) {
                w.set(x, 15, z, STAIR_NORTH);
                w.set(x, 9, z, z % 2 == 0 ? SLAB : TOP_SLAB);
            }
        }
        Room r = only(search(w, 1));
        // The lower halves of the floor's slabs are part of the room, the upper ones are its floor.
        assertEquals(10 * 5 * 12 + 10 * 6, r.size());
        assertEquals(Place.IN, r.placeOf(3.5, 9.6, 4.5));
    }

    @Test
    void shapesShutTheirSides() {
        BoundingBox whole = new BoundingBox(0, 0, 0, 1, 1, 1);
        assertEquals(RoomSearch.WALL, WorldBlocks.sidesOf(List.of(whole)));
        assertEquals(0, WorldBlocks.sidesOf(List.of()));
        assertEquals(0, WorldBlocks.sidesOf(List.of(new BoundingBox(0.375, 0, 0.375, 0.625, 1, 0.625))), "a post");
        double p = 1 / 16.0;
        assertEquals(RoomSearch.WALL, WorldBlocks.sidesOf(List.of(new BoundingBox(p, 0, p, 1 - p, 1 - 2 * p, 1 - p))), "a chest");
        assertEquals(0xF, WorldBlocks.sidesOf(List.of(new BoundingBox(0, 0, 0, 1, p, 1))), "a carpet: only the floor");
        assertEquals(0xF, SLAB & 0xFF, "a slab: down, not up");
        assertEquals(0xF0, TOP_SLAB & 0xFF, "an upper slab: up, not down");
        assertEquals(0xF, STAIR_NORTH >> 8 & 0xF, "a stair: its back");
        assertTrue((STAIR_NORTH >> 12 & 0xF) != 0xF, "not its front");
    }

    @Test
    void oneWaySidesHoldFromBothDirections() {
        World w = theater();
        w.set(10, 12, 5, STAIR_EAST); // a stair in the gap, its back turned outwards
        assertEquals(10 * 5 * 12 + 1, only(search(w, 1)).size());
    }

    @Test
    void notLoadedIsNotDecided() {
        World w = theater();
        w.set(5, 12, 11, RoomSearch.UNLOADED);
        RoomSearch s = search(w, 1);
        assertTrue(s.rooms().isEmpty());
        assertTrue(s.undecided());
    }

    @Test
    void withTheFrontUnknownTheClosedSideWins() {
        // Behind the screen's wall is the open air.
        assertEquals(1, only(search(theater(), 0)).side());

        // Behind it is another closed room: both, until somebody shows the front.
        World w = theater();
        World behind = new World().room(0, 10, -8, 9, 14, -3);
        behind.blocks.forEach((k, v) -> w.blocks.putIfAbsent(k, v));
        for (int x = 0; x <= 9; x++) for (int y = 10; y <= 14; y++) w.set(x, y, -2, 0);
        assertEquals(2, search(w, 0).rooms().size());
        assertEquals(-1, only(search(w, -1)).side());
        assertEquals(1, only(search(w, 1)).side());
    }

    @Test
    void glassInFrontOfTheScreen() {
        World w = theater();
        for (int x = 0; x <= 9; x++) for (int y = 10; y <= 14; y++) w.set(x, y, 0, RoomSearch.WALL);
        assertEquals(10 * 5 * 11, only(search(w, 1)).size());
    }

    @Test
    void screensInEveryDirection() {
        Screen west = new Screen("w", "world", -1, 11, 3, -1, 13, 6, (byte) 2, "", false, false, 1f, 720);
        Screen ceiling = new Screen("c", "world", 2, 15, 2, 6, 15, 6, (byte) 1, "", false, false, 1f, 720);
        for (Object[] c : new Object[][]{{west, 1}, {ceiling, -1}}) {
            RoomSearch s = new RoomSearch(theater(), (Screen) c[0], 0, MAX);
            s.step(Integer.MAX_VALUE);
            assertEquals(600, only(s).size());
            assertEquals(c[1], only(s).side());
        }
        assertEquals(1, RoomSearch.sideOf(west, 4, 12, 4));
        assertEquals(-1, RoomSearch.sideOf(west, -3, 12, 4));
        assertEquals(-1, RoomSearch.sideOf(ceiling, 4, 12, 4));
        assertEquals(1, RoomSearch.sideOf(SCREEN, 4, 12, 4));
    }

    @Test
    void farAndNegativePositions() {
        for (int[] o : new int[][]{{-29_999_990, -60, 29_999_980}, {8_000, 300, -8_544}}) {
            World near = theater();
            RoomSearch.Blocks moved = (x, y, z) -> near.sides(x - o[0], y - o[1], z - o[2]);
            Screen s = new Screen("tv", "world", 3 + o[0], 11 + o[1], -1 + o[2], 6 + o[0], 13 + o[1], -1 + o[2],
                    (byte) 0, "", false, false, 1f, 720);
            RoomSearch search = new RoomSearch(moved, s, 1, MAX);
            search.step(Integer.MAX_VALUE);
            Room r = only(search);
            assertEquals(600, r.size());
            assertEquals(Math.sqrt(4.5 * 4.5 + 2 * 2 + 12 * 12), r.reach(), 1e-6);
            assertEquals(Place.IN, r.placeOf(o[0] + 0.5, o[1] + 10.5, o[2] + 0.5));
        }
    }

    @Test
    void touchesItsWallsAndNotWhatIsBehindThem() {
        Room r = only(search(theater(), 1));
        assertTrue(r.touches(10, 12, 5));
        assertTrue(r.touches(5, 12, 5));
        assertFalse(r.touches(11, 12, 5));
    }
}
