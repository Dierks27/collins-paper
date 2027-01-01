package org.sawiq.collins.paper.room;

import org.junit.jupiter.api.Test;
import org.sawiq.collins.paper.model.Screen;
import org.sawiq.collins.paper.room.Room.Place;
import org.sawiq.collins.paper.room.RoomSearchTest.World;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.sawiq.collins.paper.room.RoomSearchTest.search;
import static org.sawiq.collins.paper.room.RoomSearchTest.theater;
import static org.sawiq.collins.paper.room.RoomSearchTest.withBedroom;

/** Who hears a screen, above all as long as its front is not known. */
class SurroundingsTest {

    private static final Screen TV = RoomSearchTest.SCREEN;
    private static final int RADIUS = 24;
    /** In the theater, in the bedroom behind the screen's wall, outdoors behind that, outdoors beside the theater. */
    private static final double[] THEATER = {5, 11.6, 5}, BEDROOM = {5, 11.6, -4}, BEHIND = {5, 11.6, -12}, BESIDE = {14, 11.6, 5};

    private static World withArchway(World w) {
        for (int y = 10; y <= 12; y++) w.set(10, y, 5, 0);
        return w;
    }

    private static Place at(Surroundings s, double[] p) {
        return s.placeOf(TV, p[0], p[1], p[2], RADIUS);
    }

    private static int front(Surroundings s, double[] p) {
        return s.frontFor(TV, p[0], p[1], p[2], RADIUS);
    }

    @Test
    void anOpenTheaterHearsItsFilmThoughTheRoomBehindIsClosed() {
        Surroundings s = search(withArchway(withBedroom(theater())), 0).surroundings();
        assertEquals(Place.IN, at(s, THEATER));
        assertEquals(Place.IN, at(s, BEDROOM), "until somebody shows the front");
        assertEquals(Place.OUT, at(s, BEHIND));
        assertEquals(0, front(s, THEATER), "might as well be somebody outdoors, at the back of the bedroom's wall");
        assertEquals(-1, front(s, BEDROOM));

        Surroundings shown = s.on(1);
        assertEquals(Place.IN, at(shown, THEATER));
        assertEquals(Place.OUT, at(shown, BEDROOM));
        assertEquals(shown, search(withArchway(withBedroom(theater())), 1).surroundings());
    }

    @Test
    void twoClosedRoomsBothHearUntilTheFrontIsShown() {
        Surroundings s = search(withBedroom(theater()), 0).surroundings();
        assertEquals(Place.IN, at(s, THEATER));
        assertEquals(Place.IN, at(s, BEDROOM));
        assertEquals(1, front(s, THEATER));
        assertEquals(Place.IN, at(s.on(1), THEATER));
        assertEquals(Place.OUT, at(s.on(1), BEDROOM));
    }

    @Test
    void nobodyOutdoorsTakesTheSoundOutOfAClosedTheater() {
        Surroundings s = search(theater(), 0).surroundings();
        assertEquals(1, front(s, THEATER));
        assertEquals(0, front(s, BEHIND));
        assertEquals(0, front(s, BESIDE));
    }

    @Test
    void outdoorsTheDistanceCountsOnTheSideOnePointedFrom() {
        Surroundings s = search(new World(), 0).surroundings();
        assertEquals(Set.of(-1, 1), s.open());
        assertEquals(Place.IN, at(s, BEHIND));
        assertEquals(Place.IN, at(s, BESIDE));
        assertEquals(Place.OUT, s.placeOf(TV, 5, 11.6, 25, RADIUS));
        assertEquals(Place.OUT, s.placeOf(TV, 5, 12.5, 0, -1), "never by distance for a private screen");
        assertEquals(1, front(s, BESIDE));
        assertEquals(0, s.frontFor(TV, 5, 11.6, 90, RADIUS), "from far away");
        assertEquals(Place.OUT, at(s.on(1), BEHIND));
        assertEquals(RADIUS, s.reach(RADIUS));
    }

    @Test
    void notLookedForYetNobodyHears() {
        assertEquals(Place.OUT, at(Surroundings.NONE, THEATER));
        assertEquals(Surroundings.NONE, search(theater(), 1).surroundings().on(-1));
    }
}
