package org.sawiq.collins.paper.room;

import org.junit.jupiter.api.Test;
import org.sawiq.collins.paper.room.Room.Place;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PresenceTest {

    private static final long GRACE = 4_000;
    private final UUID p = UUID.randomUUID();
    private final Presence presence = new Presence();

    private boolean at(Place place, long ms) {
        boolean there = presence.update(p, place, ms, GRACE);
        assertEquals(there, presence.contains(p));
        return there;
    }

    @Test
    void steppingOutAndInIsNoBreak() {
        assertFalse(at(Place.OUT, 0));
        assertTrue(at(Place.IN, 1_000));
        assertTrue(at(Place.OUT, 1_500));
        assertTrue(at(Place.OUT, 5_000));
        assertTrue(at(Place.IN, 5_000));
        assertTrue(at(Place.OUT, 9_000));
        assertFalse(at(Place.OUT, 9_001));
    }

    @Test
    void theDoorwayChangesNothing() {
        assertFalse(at(Place.DOORWAY, 0), "coming from outside");
        assertTrue(at(Place.IN, 1_000));
        assertTrue(at(Place.DOORWAY, 1_500));
        assertTrue(at(Place.DOORWAY, 5_000));
        assertTrue(at(Place.DOORWAY, 8_500), "stands in the door for long");
        assertTrue(at(Place.OUT, 12_000));
        assertFalse(at(Place.OUT, 12_600));
        assertFalse(at(Place.DOORWAY, 13_000));
    }

    @Test
    void whoIsTakenElsewhereHasNoGrace() {
        assertTrue(at(Place.IN, 0));
        presence.forget(p);
        assertFalse(at(Place.OUT, 1));
        assertTrue(at(Place.IN, 2));
        presence.keepOnly(Set.of());
        assertTrue(presence.players().isEmpty());
    }
}
