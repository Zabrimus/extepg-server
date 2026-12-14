package extepg.common;

import jakarta.enterprise.context.ApplicationScoped;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

@ApplicationScoped
public class EpgMergeVersion {
    private final AtomicLong version = new AtomicLong();
    private final AtomicLong writeSequence = new AtomicLong();
    private final AtomicBoolean servedDuringWrite = new AtomicBoolean();

    public long get() {
        return version.get();
    }

    public void beginWrite() {
        writeSequence.incrementAndGet();
    }

    public void endWrite(boolean changed) {
        if (changed) {
            version.incrementAndGet();
        }
        writeSequence.incrementAndGet();
    }

    public long writeSequence() {
        return writeSequence.get();
    }

    public boolean isStable(long sequenceBeforeLoad) {
        return sequenceBeforeLoad % 2 == 0 && writeSequence.get() == sequenceBeforeLoad;
    }

    public void markServedDuringWrite() {
        servedDuringWrite.set(true);
    }

    public boolean consumeServedDuringWrite() {
        return servedDuringWrite.getAndSet(false);
    }
}
