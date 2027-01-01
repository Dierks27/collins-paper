package org.sawiq.collins.paper.room;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.BoundingBox;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The blocks of a world, as {@link RoomSearch} wants to know them. */
final class WorldBlocks implements RoomSearch.Blocks {

    /** How deep to feel for the block behind a side: carpets are thin, chests and soul sand are not quite whole. */
    private static final double[] DEPTHS = {0.01, 0.13};

    /** Block states seen so far; there are only so many kinds. */
    private static final Map<BlockData, Integer> KNOWN = new ConcurrentHashMap<>();

    private final World world;

    WorldBlocks(World world) {
        this.world = world;
    }

    @Override
    public int sides(int x, int y, int z) {
        if (y < world.getMinHeight() || y >= world.getMaxHeight()) return RoomSearch.SKY;
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return RoomSearch.UNLOADED;
        Material type = world.getType(x, y, z);
        if (type.isAir()) return 0;
        return KNOWN.computeIfAbsent(world.getBlockData(x, y, z), data -> sidesOf(data, new Location(world, x, y, z)));
    }

    private int sidesOf(BlockData block, Location at) {
        Material m = block.getMaterial();
        String name = m.name();
        if (Tag.DOORS.isTagged(m) || Tag.FENCE_GATES.isTagged(m) || Tag.TRAPDOORS.isTagged(m)
                || Tag.FENCES.isTagged(m) || Tag.WALLS.isTagged(m)
                || name.endsWith("_PANE") || name.endsWith("_BARS")) {
            return RoomSearch.EDGE;
        }
        return sidesOf(block.getCollisionShape(at).getBoundingBoxes());
    }

    /** Which quarters of the six sides the boxes of a block shut (see {@link RoomSearch.Blocks#sides}). */
    static int sidesOf(Collection<BoundingBox> shape) {
        int sides = 0;
        for (int d = 0; d < RoomSearch.DIRECTIONS.length; d++) {
            int axis = d < 2 ? 1 : d < 4 ? 2 : 0; // down and up, north and south, west and east
            for (int first = 0; first <= 1; first++) {
                for (int second = 0; second <= 1; second++) {
                    for (double depth : DEPTHS) {
                        double across = d % 2 == 0 ? depth : 1 - depth;
                        double a = 0.25 + 0.5 * first, b = 0.25 + 0.5 * second;
                        double x = axis == 0 ? across : a;
                        double y = axis == 1 ? across : axis == 0 ? a : b;
                        double z = axis == 2 ? across : b;
                        for (BoundingBox box : shape) {
                            if (box.contains(x, y, z)) sides |= RoomSearch.quarter(d, first, second);
                        }
                    }
                }
            }
        }
        return sides;
    }
}
