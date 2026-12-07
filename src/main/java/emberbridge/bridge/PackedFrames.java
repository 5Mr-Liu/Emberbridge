package emberbridge.bridge;

import java.util.Arrays;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import java.util.Iterator;

/** Lossless staging for a single static atlas frame and all its mip levels. */
public final class PackedFrames extends AbstractList<int[][]> {
    private static final ThreadLocal<int[][]> SCRATCH = new ThreadLocal<>();
    private int[] runs;
    private final int[] lengths;
    private List<int[][]> expanded;

    private PackedFrames(int[] runs, int[] lengths) {
        this.runs = runs;
        this.lengths = lengths;
    }

    public static List<int[][]> stage(List<int[][]> frames) {
        if (frames.size() != 1) return frames;
        int[][] levels = frames.get(0);
        if (levels == null || levels[0].length < 256) return frames;
        int[] lengths = new int[levels.length];
        int pixels = 0;
        for (int i = 0; i < levels.length; i++) {
            lengths[i] = levels[i] == null ? -1 : levels[i].length;
            if (lengths[i] > 0) pixels += lengths[i];
        }
        int count = 0;
        for (int[] level : levels) {
            if (level == null || level.length == 0) continue;
            count++;
            for (int i = 1; i < level.length; i++) if (level[i] != level[i - 1]) count++;
        }
        if (2L * count + 16 >= pixels) return frames;
        int[] runs = new int[2 * count];
        int at = 0;
        for (int[] level : levels) {
            if (level == null) continue;
            for (int i = 0; i < level.length;) {
                int start = i++;
                int color = level[start];
                while (i < level.length && level[i] == color) i++;
                runs[at++] = i - start;
                runs[at++] = color;
            }
        }
        return new PackedFrames(runs, lengths);
    }

    private int[][] decode(int[][] levels) {
        if (levels == null || levels.length != lengths.length) levels = new int[lengths.length][];
        int at = 0;
        for (int i = 0; i < lengths.length; i++) {
            if (lengths[i] < 0) {
                levels[i] = null;
                continue;
            }
            if (levels[i] == null || levels[i].length != lengths[i]) levels[i] = new int[lengths[i]];
            for (int j = 0; j < lengths[i];) {
                int end = j + runs[at++];
                Arrays.fill(levels[i], j, end, runs[at++]);
                j = end;
            }
        }
        return levels;
    }

    public static void endBatch() { SCRATCH.remove(); }

    /** The reverse location index belongs to this bake. Drop each group once its model was processed. */
    public static Iterator<?> bakeGroups(Iterator<?> groups) {
        return new Iterator<Object>() {
            private boolean processed;
            public boolean hasNext() {
                if (processed) {
                    groups.remove();
                    processed = false;
                }
                return groups.hasNext();
            }
            public Object next() {
                Object model = groups.next();
                processed = true;
                return model;
            }
        };
    }

    /** Atlas upload and the standard item bakers consume one frame synchronously. */
    public synchronized int[][] readOnly(int index) {
        if (expanded != null) return expanded.get(index);
        java.util.Objects.checkIndex(index, 1);
        int[][] pixels = decode(SCRATCH.get());
        SCRATCH.set(pixels);
        return pixels;
    }

    private synchronized List<int[][]> writable() {
        if (expanded == null) {
            List<int[][]> frames = new ArrayList<>(1);
            frames.add(decode(null));
            expanded = frames;
            runs = null;
        }
        return expanded;
    }

    @Override public int size() { return expanded == null ? 1 : expanded.size(); }
    @Override public int[][] get(int index) { return writable().get(index); }
    @Override public int[][] set(int index, int[][] value) { return writable().set(index, value); }
    @Override public void add(int index, int[][] value) { writable().add(index, value); modCount++; }
    @Override public int[][] remove(int index) {
        int[][] previous = writable().remove(index);
        modCount++;
        return previous;
    }
    @Override public synchronized void clear() {
        expanded = new ArrayList<>();
        runs = null;
        modCount++;
    }
}
