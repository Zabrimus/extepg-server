package extepg.common;

import io.vertx.core.eventbus.EventBus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Status;
import jakarta.transaction.Synchronization;
import jakarta.transaction.TransactionSynchronizationRegistry;

@ApplicationScoped
public class AfterCommitPublisher {

    @Inject
    EventBus bus;

    @Inject
    TransactionSynchronizationRegistry txRegistry;

    public void publish(String address, String message) {
        if (txRegistry.getTransactionKey() == null) {
            bus.publish(address, message);
            return;
        }

        txRegistry.registerInterposedSynchronization(new Synchronization() {
            @Override
            public void beforeCompletion() {
            }

            @Override
            public void afterCompletion(int status) {
                if (status == Status.STATUS_COMMITTED) {
                    bus.publish(address, message);
                }
            }
        });
    }
}
