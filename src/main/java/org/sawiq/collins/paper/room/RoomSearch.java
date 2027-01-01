package org.sawiq.collins.paper.room;

import org.sawiq.collins.paper.model.Screen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds the closed room in front of a screen: from the air before the screen
 * it spreads from block to block until walls stop it on every side. Doors,
 * gates, trapdoors and windows count as walls, open or not, so a door
 * somebody left open does not change who hears the film.
 *
 * <p>Runs in small steps ({@link #step}), so a big hall is spread over some
 * ticks. Knows nothing of Bukkit; the blocks come through {@link Blocks}.</p>
 */
public final class RoomSearch {

    /** What stands at a position. */
    public interface Blocks {
        /**
         * What of the block's six sides is shut, in quarters: for the side
         * {@code d} of {@link #DIRECTIONS} the four bits from {@code 4 * d}
         * (see {@link #quarter}). 0 for air, {@link #WALL} for a whole block,
         * something between for stairs and slabs; or {@link #EDGE},
         * {@link #SKY} or {@link #UNLOADED}.
         */
        int sides(int x, int y, int z);
    }

    /** Down, up, north, south, west, east; each pair differs in the last bit. */
    static final int[][] DIRECTIONS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    public static final int WALL = 0xFFFFFF;
    /** A wall a player can stand in: a door, a gate, a window pane, a fence. */
    public static final int EDGE = 1 << 24;
    /** Above or below the world: there is no closed room here. */
    public static final int SKY = 1 << 25;
    /** Not loaded at the moment: nothing can be said. */
    public static final int UNLOADED = 1 << 26;

    private enum State { RUNNING, CLOSED, OPEN, UNLOADED }

    /** The search on one side of the screen. */
    private static final class Side {
        final int side;
        final Set<Long> cells = new HashSet<>();
        final Set<Long> edges = new HashSet<>();
        final ArrayDeque<int[]> queue = new ArrayDeque<>();
        State state = State.RUNNING;

        Side(int side, int[] start) {
            this.side = side;
            cells.add(key(start[0], start[1], start[2]));
            queue.add(start);
        }
    }

    private final Blocks blocks;
    private final int maxBlocks;
    private final double[] middle;
    private final List<Side> sides = new ArrayList<>();
    private final Set<Integer> wanted;

    /**
     * @param front     the side to look on, or 0 to try both
     * @param maxBlocks a room of more blocks than this is too big to be one
     */
    public RoomSearch(Blocks blocks, Screen screen, int front, int maxBlocks) {
        this.blocks = blocks;
        this.maxBlocks = maxBlocks;
        this.middle = middleOf(screen);
        this.wanted = front == 0 ? Set.of(-1, 1) : Set.of(front);
        // One block out; two when something like a pane of glass covers the screen.
        for (int out = 1; out <= 2 && sides.isEmpty(); out++) {
            for (int side = -1; side <= 1; side += 2) {
                if (!wanted.contains(side)) continue;
                int[] start = startOf(screen, side, out);
                if (start != null) sides.add(new Side(side, start));
            }
        }
    }

    /** The free block before the screen that is nearest to its middle, or null. */
    private int[] startOf(Screen s, int side, int out) {
        int[] best = null;
        double bestDistance = Double.MAX_VALUE;
        int dx = s.axis() == 2 ? side * out : 0, dy = s.axis() == 1 ? side * out : 0, dz = s.axis() == 0 ? side * out : 0;
        for (int x = Math.min(s.x1(), s.x2()); x <= Math.max(s.x1(), s.x2()); x++) {
            for (int y = Math.min(s.y1(), s.y2()); y <= Math.max(s.y1(), s.y2()); y++) {
                for (int z = Math.min(s.z1(), s.z2()); z <= Math.max(s.z1(), s.z2()); z++) {
                    double distance = Math.pow(x + 0.5 - middle[0], 2) + Math.pow(y + 0.5 - middle[1], 2)
                            + Math.pow(z + 0.5 - middle[2], 2);
                    if (distance >= bestDistance) continue;
                    int there = blocks.sides(x + dx, y + dy, z + dz);
                    if (there == WALL || there == EDGE) continue;
                    bestDistance = distance;
                    best = new int[]{x + dx, y + dy, z + dz};
                }
            }
        }
        return best;
    }

    /** Looks at up to {@code budget} more blocks. Returns true when the search is over. */
    public boolean step(int budget) {
        for (Side s : sides) {
            while (s.state == State.RUNNING && budget-- > 0) spread(s);
            if (s.state == State.RUNNING) return false;
        }
        return true;
    }

    private void spread(Side s) {
        int[] at = s.queue.poll();
        if (at == null) {
            s.state = State.CLOSED;
            return;
        }
        int here = blocks.sides(at[0], at[1], at[2]);
        if (here == UNLOADED || here == SKY) {
            s.state = here == SKY ? State.OPEN : State.UNLOADED;
            return;
        }
        for (int d = 0; d < DIRECTIONS.length; d++) {
            int shut = here >> 4 * d & 0xF;
            if (shut == 0xF) continue;
            int x = at[0] + DIRECTIONS[d][0], y = at[1] + DIRECTIONS[d][1], z = at[2] + DIRECTIONS[d][2];
            long key = key(x, y, z);
            if (s.cells.contains(key)) continue;
            int there = blocks.sides(x, y, z);
            if (there == EDGE) {
                s.edges.add(key);
            } else if (there >= SKY || (shut | there >> 4 * (d ^ 1) & 0xF) != 0xF) { // d ^ 1: the side turned towards us
                s.cells.add(key);
                s.queue.add(new int[]{x, y, z});
            }
        }
        if (s.cells.size() > maxBlocks) s.state = State.OPEN;
    }

    /**
     * The closed rooms found. Two only when the front is not known and both
     * sides of the screen look into a closed room.
     */
    public List<Room> rooms() {
        List<Room> rooms = new ArrayList<>();
        for (Side s : sides) {
            if (s.state != State.CLOSED) continue;
            double reach2 = 0;
            for (long key : s.cells) {
                reach2 = Math.max(reach2, Math.pow(x(key) + 0.5 - middle[0], 2) + Math.pow(y(key) + 0.5 - middle[1], 2)
                        + Math.pow(z(key) + 0.5 - middle[2], 2));
            }
            rooms.add(new Room(s.side, s.cells, s.edges, Math.sqrt(reach2)));
        }
        return rooms;
    }

    /** The closed rooms, and the sides that look into none. */
    public Surroundings surroundings() {
        Set<Integer> open = new HashSet<>();
        for (Side s : sides) {
            if (s.state != State.CLOSED) open.add(s.side);
        }
        // Everything before the screen is built over: no side to look from.
        return new Surroundings(rooms(), sides.isEmpty() ? wanted : open);
    }

    /** Part of the surroundings was not loaded: try again later. */
    public boolean undecided() {
        return sides.stream().anyMatch(s -> s.state == State.UNLOADED);
    }

    /**
     * The bit of one quarter of side {@code d}. The halves are those of the
     * two other directions in the order x, y, z: 0 the lower one, 1 the upper.
     */
    static int quarter(int d, int firstHalf, int secondHalf) {
        return 1 << 4 * d + 2 * firstHalf + secondHalf;
    }

    // ==================== Positions ====================

    /** The middle of the screen, as the client mod reckons it for the radius. */
    public static double[] middleOf(Screen s) {
        return new double[]{(s.x1() + s.x2() + 1) * 0.5, (s.y1() + s.y2() + 1) * 0.5, (s.z1() + s.z2() + 1) * 0.5};
    }

    /** From the middle of the screen, as the client mod measures it. */
    public static double distance(Screen s, double x, double y, double z) {
        double[] m = middleOf(s);
        return Math.sqrt(Math.pow(x - m[0], 2) + Math.pow(y - m[1], 2) + Math.pow(z - m[2], 2));
    }

    /** The side of the screen a position is on, -1 or +1. */
    public static int sideOf(Screen s, double x, double y, double z) {
        double[] m = middleOf(s);
        double off = switch (s.axis()) {
            case 0 -> z - m[2];
            case 1 -> y - m[1];
            default -> x - m[0];
        };
        return off < 0 ? -1 : 1;
    }

    /** x and z in 26 bits each, y in 12: every position a world can have. */
    static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }

    static int x(long key) {
        return (int) (key >> 38);
    }

    static int y(long key) {
        return (int) (key << 52 >> 52);
    }

    static int z(long key) {
        return (int) (key << 26 >> 38);
    }
}
