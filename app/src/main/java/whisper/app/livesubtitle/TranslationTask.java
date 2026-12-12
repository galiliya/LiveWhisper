package whisper.app.livesubtitle;

import java.util.concurrent.atomic.AtomicLong;

/** One shared priority queue. FIFO within each class, normal requests always go first. */
final class TranslationTask implements Runnable, Comparable<TranslationTask> {
    private static final AtomicLong NEXT = new AtomicLong();
    private final long order = NEXT.getAndIncrement();
    private final boolean correction;
    private final Runnable work;

    TranslationTask(boolean correction, Runnable work) {
        this.correction = correction;
        this.work = work;
    }
    @Override public int compareTo(TranslationTask other) {
        return correction == other.correction ? Long.compare(order, other.order) : Boolean.compare(correction, other.correction);
    }
    @Override public void run() { work.run(); }
}
