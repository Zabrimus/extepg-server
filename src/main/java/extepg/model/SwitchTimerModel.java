package extepg.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Umschalttimer für die Übersicht (get_switch_timers). Zeiten eines wartenden Umschalttimers wie die Sendung jetzt im
 * EPG steht.
 *
 * @param status     P wartet, S umgeschaltet, D nicht umgeschaltet, F nicht möglich
 * @param statusTime Zeitpunkt der Rückmeldung des Plugins, null solange er wartet
 */
public record SwitchTimerModel(@JsonProperty("id") int id,
                               @JsonProperty("vdr_name") String vdrName,
                               @JsonProperty("channel_id") String channelId,
                               @JsonProperty("channel_name") String channelName,
                               @JsonProperty("start_time") long startTime,
                               @JsonProperty("stop_time") long stopTime,
                               @JsonProperty("title") String title,
                               @JsonProperty("short_text") String shortText,
                               @JsonProperty("status") String status,
                               @JsonProperty("status_time") Long statusTime) {
}
