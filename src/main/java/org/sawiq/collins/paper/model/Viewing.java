package org.sawiq.collins.paper.model;

import org.sawiq.collins.paper.room.PrivateRoom;

import java.util.UUID;

/**
 * Who sees and hears a screen (since 1.11.0).
 *
 * @param hidden      a private screen: whoever is not in its room is not told of it at all
 * @param room        the room of a private screen; null = not known, so nobody is told of it
 * @param speaker     the one player who hears it, or null = everybody in the room
 * @param speakerName what the speaker was called when chosen, for display
 * @param front       the side people watch from: -1 or +1 along the screen's thin direction, 0 = not known
 */
public record Viewing(boolean hidden, PrivateRoom room, UUID speaker, String speakerName, int front) {

    public static final Viewing DEFAULT = new Viewing(false, null, null, "", 0);

    /** Private, for those in {@code room}. */
    public Viewing withRoom(PrivateRoom room) {
        return new Viewing(true, room, speaker, speakerName, front);
    }

    public Viewing asPublic() {
        return new Viewing(false, null, speaker, speakerName, front);
    }

    public Viewing withSpeaker(UUID speaker, String speakerName) {
        return new Viewing(hidden, room, speaker, speaker == null ? "" : speakerName, front);
    }

    public Viewing withFront(int front) {
        return new Viewing(hidden, room, speaker, speakerName, front);
    }
}
