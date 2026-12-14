package extepg.gui;

import com.vaadin.flow.server.DefaultErrorHandler;
import com.vaadin.flow.server.ErrorEvent;
import extepg.common.ShutdownState;
import io.quarkus.logging.Log;

public class ShutdownAwareErrorHandler extends DefaultErrorHandler {

    @Override
    public void error(ErrorEvent event) {
        if (ShutdownState.isStopping()) {
            Log.debugf("Vaadin error during shutdown: %s", event.getThrowable());
            return;
        }

        super.error(event);
    }
}
