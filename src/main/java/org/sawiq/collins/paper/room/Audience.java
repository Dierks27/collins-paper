package org.sawiq.collins.paper.room;

import org.sawiq.collins.paper.model.Screen;
import org.sawiq.collins.paper.model.Viewing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The rules for what one player is told: which screens, and which of them
 * are heard. A message replaces everything the client mod knew before, so a
 * screen left out is gone for that player; and the mod multiplies a screen's
 * own volume into the loudness at once, so a screen sent with volume 0 goes
 * on playing silently and nothing starts over when it is heard again.
 */
public final class Audience {

    private Audience() {}

    public record Viewer(UUID id, String world, double x, double y, double z) {}

    /** A screen the player is told of; when not {@code heard}, they get the picture without sound. */
    public record Shown(Screen screen, boolean heard) {}

    /** Who is there and able to hear, asked of {@link Rooms}. */
    public interface Seats {
        boolean isIn(UUID player, Screen screen);

        /** In the room and with the client mod, which alone plays sound. */
        boolean canHear(UUID player, Screen screen);
    }

    /**
     * How much farther than where a picture appears it goes on. A screen that
     * goes and comes back starts over, so walking along the edge must not
     * switch it off and on.
     */
    public static final int PICTURE_MARGIN = 16;

    /** @param had whether the player has the screen already, and only loses it beyond the margin */
    public static List<Shown> shownTo(Viewer v, Collection<Screen> screens, Function<Screen, Viewing> viewings,
                                      Seats seats, int pictureRadius, Predicate<Screen> had) {
        List<Shown> shown = new ArrayList<>();
        for (Screen s : screens) {
            if (!s.world().equals(v.world())) continue;
            Viewing viewing = viewings.apply(s);
            if (seats.isIn(v.id(), s)) {
                shown.add(new Shown(s, hears(v.id(), s, viewing, seats)));
            } else if (!viewing.hidden() && distance(v, s) <= pictureRadius + (had.test(s) ? PICTURE_MARGIN : 0)) {
                shown.add(new Shown(s, false));
            }
        }
        return shown;
    }

    /**
     * Somebody in the room hears the screen when everybody does, when they
     * are its speaker, or when the chosen speaker is not there: then everybody
     * hears it until the speaker is back, rather than nobody knowing why it
     * is silent. The choice itself is kept.
     */
    private static boolean hears(UUID player, Screen s, Viewing viewing, Seats seats) {
        UUID speaker = viewing.speaker();
        return speaker == null || speaker.equals(player) || !seats.canHear(speaker, s);
    }

    public static double distance(Viewer v, Screen s) {
        return RoomSearch.distance(s, v.x(), v.y(), v.z());
    }
}
