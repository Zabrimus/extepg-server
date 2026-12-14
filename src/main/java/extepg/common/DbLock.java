package extepg.common;

import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

public class DbLock {
    public final static Lock lock = new ReentrantLock();
}
