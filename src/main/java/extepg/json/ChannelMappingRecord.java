package extepg.json;

public record ChannelMappingRecord(String extId,
                                   String channelId,
                                   String source,
                                   int merge,
                                   String channelName,
                                   String format,
                                   int status) {
}
