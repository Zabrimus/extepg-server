package extepg.common;

import io.quarkus.logging.Log;
import io.quarkus.runtime.ShutdownEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

@ApplicationScoped
public class ShutdownState {

    private static volatile boolean stopping;

    public static boolean isStopping() {
        return stopping;
    }

    public static void logError(String message) {
        if (stopping) {
            Log.debugf("%s (during shutdown)", message);
        } else {
            Log.error(message);
        }
    }

    public static void logError(String message, Throwable t) {
        if (stopping) {
            Log.debugf("%s (during shutdown): %s", message, t);
        } else {
            Log.error(message, t);
        }
    }

    void onShutdown(@Observes @Priority(1) ShutdownEvent event) {
        stopping = true;
    }
}
