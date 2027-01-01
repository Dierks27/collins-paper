package org.sawiq.collins.paper.net;

import org.sawiq.collins.paper.model.Screen;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * The message that tells one player's client mod everything it is to know:
 * protocol version 4, as the mod 1.6.0 reads it. It replaces all it knew.
 *
 * @param pictureRadius how far from a screen's middle the mod shows it at all
 * @param modded        online players with the mod (the sign in the player list)
 */
public record SyncMessage(float globalVolume, int pictureRadius, long nowMs, Collection<UUID> modded,
                          List<Entry> screens, Collection<UUID> outdated) {

    /** One screen; {@code volume} 0 = the player sees it without sound. */
    public record Entry(Screen screen, String url, boolean playing, float volume, long startEpochMs, long basePosMs) {}

    public byte[] toBytes() throws IOException {
        byte[] inner = inner();

        var bout = new ByteArrayOutputStream();
        var out = new DataOutputStream(bout);

        out.write("COLL".getBytes(StandardCharsets.US_ASCII));
        out.writeInt(inner.length);
        out.write(inner);
        out.flush();

        return bout.toByteArray();
    }

    private byte[] inner() throws IOException {
        var bout = new ByteArrayOutputStream();
        var out = new DataOutputStream(bout);

        out.writeByte(CollinsProtocol.MSG_SYNC);
        out.writeInt(CollinsProtocol.PROTOCOL_VERSION);

        out.writeFloat(globalVolume);
        out.writeInt(pictureRadius);
        out.writeLong(nowMs);

        writeIds(out, modded);

        out.writeInt(screens.size());

        for (Entry e : screens) {
            Screen s = e.screen();
            out.writeUTF(s.name());
            out.writeUTF(s.world());

            out.writeInt(s.x1());
            out.writeInt(s.y1());
            out.writeInt(s.z1());
            out.writeInt(s.x2());
            out.writeInt(s.y2());
            out.writeInt(s.z2());

            out.writeByte(s.axis());

            out.writeUTF(e.url());
            out.writeBoolean(e.playing());
            out.writeBoolean(s.loop());
            out.writeFloat(e.volume());
            out.writeInt(s.youtubeQuality());

            out.writeLong(e.startEpochMs());
            out.writeLong(e.basePosMs());
        }

        writeIds(out, outdated);

        out.flush();
        return bout.toByteArray();
    }

    private static void writeIds(DataOutputStream out, Collection<UUID> ids) throws IOException {
        out.writeInt(ids.size());
        for (UUID uuid : ids) {
            out.writeLong(uuid.getMostSignificantBits());
            out.writeLong(uuid.getLeastSignificantBits());
        }
    }
}
