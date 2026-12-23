package extepg.json;

import extepg.model.*;
import io.quarkus.runtime.annotations.RegisterForReflection;

@RegisterForReflection(targets = {
        ChannelMappingRecord.class,
        DryRunSearchTimerModel.class,
        EpgActionVdr.class,
        EpgModel.class,
        EpgGridModel.Channel.class,
        EpgGridModel.Event.class,
        EpgGridModel.Hit.class,
        EpgGridModel.HitResult.class,
        JsonChannels.class,
        SearchTimerModel.class,
        SwitchTimerModel.class,
        TimerDuplicateDoneModel.class,
        TimerModel.class,
        VDR.class,
        VdrChannelWithMappingsModel.class,
        VdrChannelWithMappingsModel.XmltvMapping.class,
        // Grid<>(VdrInfoModel.class, false) liest die Record-Komponenten per Reflection (VdrGridView)
        VdrInfoModel.class,
        XmltvChannelModel.class
})
final class ReflectionConfig {

    private ReflectionConfig() {
    }
}
