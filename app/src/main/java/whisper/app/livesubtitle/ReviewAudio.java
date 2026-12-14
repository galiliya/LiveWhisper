package whisper.app.livesubtitle;

import java.io.File;
import java.io.IOException;
import java.nio.file.StandardOpenOption;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** One private PCM file per session. Capture never waits on storage. */
final class ReviewAudio {
    private static final int RATE = 16000;
    private static final ThreadPoolExecutor IO = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(128), r -> new Thread(r, "subtitle-pcm"));
    private final File dir;
    private volatile FileChannel channel;
    private volatile boolean stopped, cleared;
    private volatile long saved;
    private long next;
    private final long capacity;
    private volatile long oldest;
    ReviewAudio(File dir, long capacity) {
        if (capacity <= 0) throw new IllegalArgumentException();
        this.dir = dir;
        this.capacity = capacity;
    }

    ReviewAudio(File dir) { this(dir, RATE * 1800L); }

    static final class Clip {
        final ReviewAudio store;
        final long start, end, onset, offset;
        Clip(ReviewAudio store, long start, long end, long onset, long offset) {
            this.store = store;
            this.start = start;
            this.end = end;
            this.onset = onset;
            this.offset = offset;
        }
        boolean ready() { return !store.cleared && start >= store.oldest && end > start && end <= store.saved; }
        short[] read() throws IOException {
            if (!ready() || end - start > 60 * RATE) throw new IOException();
            FileChannel ch = store.channel;
            if (ch == null) throw new IOException();
            short[] pcm = new short[(int)(end - start)];
            ByteBuffer b = ByteBuffer.allocate(2 * pcm.length).order(ByteOrder.LITTLE_ENDIAN);
            synchronized (store) {
                if (!ready()) throw new IOException();
                store.transfer(b, start, false);
            }
            b.flip();
            b.asShortBuffer().get(pcm);
            int from = quietEdge(pcm, (int)(onset - start), -1);
            int to = quietEdge(pcm, (int)(offset - start), 1);
            return java.util.Arrays.copyOfRange(pcm, from, to);
        }

        // Search only the extra margins for a quiet 40 ms frame, keeping all detected speech.
        private static int quietEdge(short[] pcm, int edge, int direction) {
            int available = direction < 0 ? edge : pcm.length - edge;
            int best = available;
            long least = Long.MAX_VALUE;
            for (int distance = available; distance >= 3200; distance -= 320) {
                int at = edge + direction * distance;
                long energy = 0;
                for (int i = 1; i <= 640; i++) energy += Math.abs((int)pcm[at - direction * i - (direction < 0 ? 1 : 0)]);
                if (energy < least) {
                    least = energy;
                    best = distance;
                }
            }
            return edge + direction * best;
        }
    }

    // A new range starts on resume. Never extend across a pause or another subtitle.
    final class Range {
        final long base = next;
        long until = base;
        long previous;
        void append(short[] samples, int n) {
            if (stopped || cleared) return;
            short[] copy = java.util.Arrays.copyOf(samples, n);
            try {
                IO.execute(() -> write(copy));
                next += n;
                until = next;
            } catch (java.util.concurrent.RejectedExecutionException full) {
                stopped = true; // Never skip bytes and silently shift later captions.
            }
        }
        Clip clip(long start, long end) {
            long from = Math.max(previous, start - 7680);
            long to = Math.min(until - base, end + 6400);
            previous = end;
            if (start < from || end > to || end <= start) return null;
            return new Clip(ReviewAudio.this, base + from, base + to, base + start, base + end);
        }
    }

    private void transfer(ByteBuffer bytes, long start, boolean writing) throws IOException {
        long size = capacity * 2;
        while (bytes.position() < bytes.capacity()) {
            long pos = (2 * start + bytes.position()) % size;
            bytes.limit((int)Math.min(bytes.capacity(), bytes.position() + size - pos));
            int count = writing ? channel.write(bytes, pos) : channel.read(bytes, pos);
            if (count <= 0) throw new IOException();
        }
    }

    private synchronized void write(short[] pcm) {
        if (cleared || stopped) return;
        try {
            if (channel == null) {
                File f = File.createTempFile("subtitle-", ".pcm", dir);
                channel = FileChannel.open(f.toPath(), StandardOpenOption.READ,
                        StandardOpenOption.WRITE, StandardOpenOption.DELETE_ON_CLOSE);
            }
            if (saved % RATE < pcm.length && dir.getUsableSpace() < 64L * 1024 * 1024) throw new IOException();
            ByteBuffer bytes = ByteBuffer.allocate(2 * pcm.length).order(ByteOrder.LITTLE_ENDIAN);
            bytes.asShortBuffer().put(pcm);
            oldest = Math.max(0L, saved + pcm.length - capacity);
            transfer(bytes, saved, true);
            saved += pcm.length;
        } catch (IOException | SecurityException | UnsupportedOperationException failure) {
            stopped = true;
        } finally {
            if (cleared) close();
        }
    }
    void close() {
        cleared = true;
        FileChannel ch = channel;
        if (ch != null) try { ch.close(); } catch (IOException ignored) { }
    }
}
