package extepg.gui;

import io.quarkus.runtime.annotations.RegisterForReflection;

@RegisterForReflection(classNames = {
        "com.vaadin.quarkus.graal.DelayedInitBroadcaster",
        "com.vaadin.quarkus.graal.DelayedInitBroadcaster$DelayedInitBroadcasterConfig"
})
final class AtmosphereReflectionConfig {

    private AtmosphereReflectionConfig() {
    }
}
