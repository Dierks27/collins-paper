package org.sawiq.collins.paper.room;

import org.junit.jupiter.api.Test;
import org.sawiq.collins.paper.room.Room.Place;
import org.sawiq.collins.paper.room.RoomSearchTest.World;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.sawiq.collins.paper.room.RoomSearchTest.only;
import static org.sawiq.collins.paper.room.RoomSearchTest.theater;
import static org.sawiq.collins.paper.room.RoomSearchTest.withBedroom;

class PrivateRoomTest {

    private static final int THEATER = 10 * 5 * 12;

    private final World w = withBedroom(theater());

    /** Made private as the world is now, saved, and read after a restart. */
    private PrivateRoom keptOverARestart() {
        PrivateRoom kept = PrivateRoom.of(only(RoomSearchTest.search(w, 1)), w);
        PrivateRoom again = PrivateRoom.fromText(kept.toText());
        assertEquals(kept, again);
        return again;
    }

    private Room now(PrivateRoom kept) {
        RoomSearch s = new RoomSearch(kept.within(w), RoomSearchTest.SCREEN, 1, RoomSearchTest.MAX);
        s.step(Integer.MAX_VALUE);
        return only(s);
    }

    @Test
    void aHoleToTheNextRoomTellsNobodyAfterARestart() {
        PrivateRoom kept = keptOverARestart();
        w.set(1, 11, -1, 0); // through the wall, beside the screen
        assertEquals(THEATER + 1 + 10 * 5 * 7, only(RoomSearchTest.search(w, 1)).size(), "to anybody else it is one room now");
        assertEquals(THEATER, now(kept).size());
        assertEquals(Place.OUT, now(kept).placeOf(1.5, 11.5, -3.5));
        assertEquals(Place.IN, now(kept).placeOf(1.5, 11.5, 3.5));
    }

    @Test
    void aHoleToTheOpenAirDoesNotSwitchItOff() {
        PrivateRoom kept = keptOverARestart();
        w.set(10, 12, 5, 0);
        assertEquals(THEATER, now(kept).size());
        assertEquals(Place.OUT, now(kept).placeOf(10.5, 12.5, 5.5));
    }

    @Test
    void whereFurnitureStoodIsPartOfTheRoom() {
        for (int x = 4; x <= 5; x++) for (int y = 10; y <= 12; y++) for (int z = 6; z <= 7; z++) w.set(x, y, z, RoomSearch.WALL);
        PrivateRoom kept = keptOverARestart();
        assertEquals(THEATER - 12, now(kept).size());
        for (int x = 4; x <= 5; x++) for (int y = 10; y <= 12; y++) for (int z = 6; z <= 7; z++) w.set(x, y, z, 0);
        assertEquals(THEATER, now(kept).size());
        assertEquals(Place.IN, now(kept).placeOf(5, 11.6, 7));
    }

    @Test
    void aClosetInACornerOfTheRoomStaysSomebodyElses() {
        // Walls round x 7..9, z 9..11, inside the box of the theater.
        for (int y = 10; y <= 14; y++) {
            for (int i = 0; i < 4; i++) w.set(6, y, 8 + i, RoomSearch.WALL).set(6 + i, y, 8, RoomSearch.WALL);
        }
        PrivateRoom kept = keptOverARestart();
        int before = now(kept).size();
        w.set(6, 11, 10, 0);
        assertEquals(before + 1, now(kept).size(), "the hole itself and no more");
        assertEquals(Place.OUT, now(kept).placeOf(8.5, 11.5, 10.5));
    }

    @Test
    void doorsStayDoors() {
        w.set(10, 11, 5, RoomSearch.EDGE);
        assertEquals(Place.DOORWAY, now(keptOverARestart()).placeOf(10.5, 11.5, 5.5));
    }

    @Test
    void brokenTextsAreRefused() {
        for (String text : new String[]{"", "1,2,3", "1,2,3,4,5,6,!", "1,2,3,0,5,6,AAAA", "1,2,3,4,5,6,AAAA",
                "1,2,3,2000000,2000000,2000000,AAAA", "a,2,3,4,5,6,AAAA"}) {
            assertThrows(IllegalArgumentException.class, () -> PrivateRoom.fromText(text), text);
        }
    }
}
