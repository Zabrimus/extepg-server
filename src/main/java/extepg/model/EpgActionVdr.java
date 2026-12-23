package extepg.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * VDR für die Leiste im Detaildialog der Programmübersicht (get_epg_action_vdrs).
 *
 * @param timers        verarbeitet Timer (Plugin mit Timer-Synchronisation)
 * @param switchTimers  führt Umschalttimer aus (Plugin-Option -s)
 * @param switchTimerId wartender Umschalttimer dieses VDR für die Sendung, sonst null
 */
public record EpgActionVdr(@JsonProperty("name") String name,
                           @JsonProperty("timers") boolean timers,
                           @JsonProperty("switch") boolean switchTimers,
                           @JsonProperty("switch_timer_id") Integer switchTimerId) {
}
