package org.sawiq.collins.paper.net;

import org.junit.jupiter.api.Test;
import org.sawiq.collins.paper.model.Screen;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Reads the message the way the client mod 1.6.0 does (CollinsNet.parseInner). */
class SyncMessageTest {

    private static final UUID ANN = new UUID(1, 2), BEN = new UUID(-3, 4);

    private static List<String> read(byte[] bytes) throws IOException {
        List<String> out = new ArrayList<>();
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        out.add(new String(in.readNBytes(4)));
        assertEquals(bytes.length - 8, in.readInt(), "length");
        out.add("msg " + in.readByte() + " v" + in.readInt());
        out.add("volume " + in.readFloat() + " radius " + in.readInt() + " now " + in.readLong());
        ids(in, out, "mod ");
        for (int n = in.readInt(); n > 0; n--) {
            out.add(in.readUTF() + " " + in.readUTF() + " " + in.readInt() + " " + in.readInt() + " " + in.readInt()
                    + " " + in.readInt() + " " + in.readInt() + " " + in.readInt() + " axis " + in.readByte()
                    + " " + in.readUTF() + " playing " + in.readBoolean() + " loop " + in.readBoolean()
                    + " volume " + in.readFloat() + " quality " + in.readInt()
                    + " start " + in.readLong() + " base " + in.readLong());
        }
        ids(in, out, "old ");
        assertEquals(0, in.available(), "nothing left over");
        return out;
    }

    private static void ids(DataInputStream in, List<String> out, String what) throws IOException {
        for (int n = in.readInt(); n > 0; n--) out.add(what + new UUID(in.readLong(), in.readLong()));
    }

    private static SyncMessage message(float screenVolume) {
        Screen s = new Screen("Tv", "games", 1, 2, 3, 4, 5, 3, (byte) 0, "stored", true, true, 1f, 720);
        return new SyncMessage(0.5f, 48, 1000L, List.of(ANN, BEN),
                List.of(new SyncMessage.Entry(s, "https://youtu.be/x", true, screenVolume, 900L, 50L)), List.of(BEN));
    }

    @Test
    void theClientUnderstandsIt() throws IOException {
        assertEquals(List.of("COLL", "msg 1 v4", "volume 0.5 radius 48 now 1000", "mod " + ANN, "mod " + BEN,
                "Tv games 1 2 3 4 5 3 axis 0 https://youtu.be/x playing true loop true volume 1.0 quality 720 start 900 base 50",
                "old " + BEN), read(message(1f).toBytes()));
    }

    @Test
    void silentDiffersInNothingButTheVolume() throws IOException {
        // Address, playing, quality and times decide whether the client starts
        // a video over (VideoScreen.updateState); the volume does not.
        List<String> heard = read(message(1f).toBytes()), silent = read(message(0f).toBytes());
        assertEquals(heard.stream().map(l -> l.replace("volume 1.0", "volume 0.0")).toList(), silent);
    }

    @Test
    void anEmptyListTellsTheClientToForgetEverything() throws IOException {
        assertEquals(List.of("COLL", "msg 1 v4", "volume 1.0 radius 48 now 5"),
                read(new SyncMessage(1f, 48, 5L, List.of(), List.of(), List.of()).toBytes()));
    }
}
