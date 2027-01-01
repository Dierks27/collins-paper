package org.sawiq.collins.paper.room;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.BitSet;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * The room of a private screen as it was when somebody made the screen
 * private: the box around it, and which blocks of the box may ever belong to
 * it. Those are the room itself and what was solid then, so furniture can be
 * taken away. Air that was not in the room is somebody else's: a hole in the
 * wall never lets it in, not after a restart either, as this is kept in
 * screens.yml.
 *
 * @param x    the lowest corner of the box, like y and z
 * @param mine the blocks that may belong to the room, see {@link #index}
 */
public record PrivateRoom(int x, int y, int z, int sizeX, int sizeY, int sizeZ, BitSet mine) {

    /** A box with more blocks than this is none we keep: a very long and winding cave. */
    private static final long MAX_BOX = 2_000_000L;

    /** Keeps the room as it is now, or returns null when its box is too big. */
    static PrivateRoom of(Room room, RoomSearch.Blocks blocks) {
        int[] low = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
        int[] high = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (long key : room.cells()) {
            int[] at = {RoomSearch.x(key), RoomSearch.y(key), RoomSearch.z(key)};
            for (int i = 0; i < 3; i++) {
                low[i] = Math.min(low[i], at[i]);
                high[i] = Math.max(high[i], at[i]);
            }
        }
        PrivateRoom kept = new PrivateRoom(low[0], low[1], low[2],
                high[0] - low[0] + 1, high[1] - low[1] + 1, high[2] - low[2] + 1, new BitSet());
        if (kept.volume() > MAX_BOX) return null;
        for (int x = low[0]; x <= high[0]; x++) {
            for (int y = low[1]; y <= high[1]; y++) {
                for (int z = low[2]; z <= high[2]; z++) {
                    if (room.cells().contains(RoomSearch.key(x, y, z)) || blocks.sides(x, y, z) == RoomSearch.WALL) {
                        kept.mine.set(kept.index(x, y, z));
                    }
                }
            }
        }
        return kept;
    }

    /** The blocks as the search for this room is to see them: everything that is not ours is a wall. */
    RoomSearch.Blocks within(RoomSearch.Blocks blocks) {
        return (x, y, z) -> {
            int sides = blocks.sides(x, y, z);
            return has(x, y, z) || sides == RoomSearch.EDGE ? sides : RoomSearch.WALL;
        };
    }

    private boolean has(int x, int y, int z) {
        return x >= this.x && x < this.x + sizeX && y >= this.y && y < this.y + sizeY
                && z >= this.z && z < this.z + sizeZ && mine.get(index(x, y, z));
    }

    private int index(int x, int y, int z) {
        return ((x - this.x) * sizeY + y - this.y) * sizeZ + z - this.z;
    }

    private long volume() {
        return (long) sizeX * sizeY * sizeZ;
    }

    // ==================== In screens.yml ====================

    /** Corner and size of the box, then the blocks, packed. */
    public String toText() {
        var bytes = new ByteArrayOutputStream();
        try (var packed = new DeflaterOutputStream(bytes)) {
            packed.write(mine.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException(e); // not in memory
        }
        return x + "," + y + "," + z + "," + sizeX + "," + sizeY + "," + sizeZ + ","
                + Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    /** @throws IllegalArgumentException when the text is not one of {@link #toText} */
    public static PrivateRoom fromText(String text) {
        String[] parts = text.split(",");
        if (parts.length != 7) throw new IllegalArgumentException("not a room");
        int[] n = new int[6];
        for (int i = 0; i < 6; i++) n[i] = Integer.parseInt(parts[i].trim());
        long volume = 1;
        for (int i = 3; i < 6; i++) {
            if (n[i] < 1 || n[i] > MAX_BOX) throw new IllegalArgumentException("not a size: " + n[i]);
            volume *= n[i];
            if (volume > MAX_BOX) throw new IllegalArgumentException("too big");
        }
        try (var packed = new InflaterInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(parts[6].trim())))) {
            BitSet mine = BitSet.valueOf(packed.readNBytes((int) (volume / 8 + 1)));
            return new PrivateRoom(n[0], n[1], n[2], n[3], n[4], n[5], mine);
        } catch (IOException e) {
            throw new IllegalArgumentException("blocks not readable", e);
        }
    }
}
