package org.sawiq.collins.paper.model;

import java.util.UUID;

/**
 * Who sees and hears a screen (since 1.11.0).
 *
 * @param hidden      a private screen: whoever is not in its room is not told of it at all
 * @param speaker     the one player who hears it, or null = everybody in the room
 * @param speakerName what the speaker was called when chosen, for display
 * @param front       the side people watch from: -1 or +1 along the screen's thin direction, 0 = not known
 */
public record Viewing(boolean hidden, UUID speaker, String speakerName, int front) {

    public static final Viewing DEFAULT = new Viewing(false, null, "", 0);

    public Viewing withHidden(boolean hidden) {
        return new Viewing(hidden, speaker, speakerName, front);
    }

    public Viewing withSpeaker(UUID speaker, String speakerName) {
        return new Viewing(hidden, speaker, speaker == null ? "" : speakerName, front);
    }

    public Viewing withFront(int front) {
        return new Viewing(hidden, speaker, speakerName, front);
    }
}
