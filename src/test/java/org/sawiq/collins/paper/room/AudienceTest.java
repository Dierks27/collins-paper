package org.sawiq.collins.paper.room;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sawiq.collins.paper.model.Screen;
import org.sawiq.collins.paper.model.Viewing;
import org.sawiq.collins.paper.room.Audience.Viewer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What each player is sent: "tv+" = with sound, "tv-" = the picture alone. */
class AudienceTest {

    private static final int PICTURE = 48;
    private static final UUID ANN = UUID.randomUUID(), BEN = UUID.randomUUID(), CAT = UUID.randomUUID();

    private final Map<String, Viewing> viewings = new HashMap<>();
    private final Set<String> seats = new HashSet<>();
    private final Set<Screen> had = new HashSet<>();
    private final Set<UUID> modded = new HashSet<>(Set.of(ANN, BEN, CAT));

    private static Screen screen(String name, String world, int x) {
        return new Screen(name, world, x, 64, 0, x + 3, 66, 0, (byte) 0, "https://youtu.be/x", true, false, 1f, 720);
    }

    private final Screen tv = screen("tv", "world", 0);

    private String sent(UUID player, String world, double x, Screen... screens) {
        Audience.Seats there = new Audience.Seats() {
            @Override
            public boolean isIn(UUID p, Screen s) {
                return seats.contains(p + s.name());
            }

            @Override
            public boolean canHear(UUID p, Screen s) {
                return modded.contains(p) && isIn(p, s);
            }
        };
        StringBuilder out = new StringBuilder();
        for (Audience.Shown s : Audience.shownTo(new Viewer(player, world, x, 64, 1), List.of(screens),
                s -> viewings.getOrDefault(s.name(), Viewing.DEFAULT), there, PICTURE, had::contains)) {
            out.append(s.screen().name()).append(s.heard() ? "+ " : "- ");
        }
        return out.toString().trim();
    }

    private void sit(UUID player, String screen) {
        seats.add(player + screen);
    }

    @BeforeEach
    void annAndBenAreInTheRoom() {
        sit(ANN, "tv");
        sit(BEN, "tv");
    }

    @Test
    void theRoomHearsAndNobodyElse() {
        assertEquals("tv+", sent(ANN, "world", 2, tv));
        assertEquals("tv-", sent(CAT, "world", 2, tv), "next door: the picture without sound");
        assertEquals("", sent(CAT, "world", 80, tv), "far away");
    }

    @Test
    void walkingAlongTheEdgeDoesNotSwitchThePictureOffAndOn() {
        // The middle of the screen is at 2; the picture comes at 48 blocks and goes at 64.
        assertEquals("", sent(CAT, "world", 51, tv));
        assertEquals("tv-", sent(CAT, "world", 49, tv));
        had.add(tv);
        assertEquals("tv-", sent(CAT, "world", 51, tv));
        assertEquals("tv-", sent(CAT, "world", 65, tv));
        assertEquals("", sent(CAT, "world", 67, tv));
        viewings.put("tv", Viewing.DEFAULT.withRoom(null));
        assertEquals("", sent(CAT, "world", 2, tv), "no such margin for a private one");
    }

    @Test
    void onlyScreensOfTheSameWorld() {
        Screen other = screen("other", "games", 0);
        assertEquals("tv-", sent(CAT, "world", 2, tv, other));
        assertEquals("other-", sent(CAT, "games", 2, tv, other));
        assertEquals("", sent(CAT, "world_nether", 2, tv, other));
        assertEquals("", sent(ANN, "games", 2, tv), "whoever just left the world, whatever the seats still say");
    }

    @Test
    void aPrivateScreenIsToldToItsRoomAlone() {
        viewings.put("tv", Viewing.DEFAULT.withRoom(null));
        assertEquals("tv+", sent(ANN, "world", 2, tv));
        assertEquals("", sent(CAT, "world", 2, tv));
        // Also when it has a speaker, and the speaker is outside.
        viewings.put("tv", Viewing.DEFAULT.withRoom(null).withSpeaker(CAT, "Cat"));
        assertEquals("", sent(CAT, "world", 2, tv));
        assertEquals("tv+", sent(ANN, "world", 2, tv));
    }

    @Test
    void oneSpeakerTheOthersSee() {
        viewings.put("tv", Viewing.DEFAULT.withSpeaker(BEN, "Ben"));
        assertEquals("tv-", sent(ANN, "world", 2, tv));
        assertEquals("tv+", sent(BEN, "world", 2, tv));
        assertEquals("tv-", sent(CAT, "world", 2, tv));
    }

    @Test
    void withTheSpeakerGoneEverybodyInTheRoomHearsUntilTheyAreBack() {
        viewings.put("tv", Viewing.DEFAULT.withSpeaker(BEN, "Ben"));
        seats.remove(BEN + "tv");
        assertEquals("tv+", sent(ANN, "world", 2, tv));
        assertEquals("tv-", sent(BEN, "world", 2, tv), "the speaker outside the room hears nothing either");
        sit(BEN, "tv");
        assertEquals("tv-", sent(ANN, "world", 2, tv));
        modded.remove(BEN);
        assertEquals("tv+", sent(ANN, "world", 2, tv), "a speaker without the mod would mean silence for all");
    }

    @Test
    void inAHugeRoomTheDistanceDoesNotMatter() {
        assertEquals("tv+", sent(ANN, "world", 70, tv));
    }
}
