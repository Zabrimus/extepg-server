package extepg.json;

import extepg.model.*;
import io.quarkus.runtime.annotations.RegisterForReflection;

@RegisterForReflection(targets = {
        ChannelMappingRecord.class,
        DryRunSearchTimerModel.class,
        EpgModel.class,
        JsonChannels.class,
        RecordingModel.class,
        RecordingModel.Component.class,
        RecordingModel.Mark.class,
        SearchTimerModel.class,
        TimerDuplicateDoneModel.class,
        TimerModel.class,
        VDR.class,
        VdrChannelWithMappingsModel.class,
        VdrChannelWithMappingsModel.XmltvMapping.class,
        XmltvChannelModel.class
})
final class ReflectionConfig {

    private ReflectionConfig() {
    }
}
