package extepg.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Programmübersicht: Kanäle mit ihren Sendungen in einem Zeitfenster (get_epg_overview) und die Treffer der Filter
 * über den ganzen EPG-Zeitraum (get_epg_overview_hits).
 */
public final class EpgGridModel {

    private EpgGridModel() {
    }

    public record Channel(@JsonProperty("channel_id") String channelId,
                          @JsonProperty("name") String name,
                          @JsonProperty("events") List<Event> events) {

        public Channel {
            events = events == null ? List.of() : events;
        }
    }

    public record Event(@JsonProperty("start_time") long startTime,
                        @JsonProperty("stop_time") long stopTime,
                        @JsonProperty("title") String title,
                        @JsonProperty("short_text") String shortText,
                        @JsonProperty("category") List<String> categories,
                        @JsonProperty("season") Integer season,
                        @JsonProperty("episode") Integer episode,
                        // FSK in Jahren, null = keine Angabe
                        @JsonProperty("parental_rating") Integer parentalRating,
                        // "active", "inactive" oder null (kein Timer)
                        @JsonProperty("timer") String timer,
                        // beste Bewertung als Anteil 0..1, null = keine
                        @JsonProperty("rating") Double rating,
                        // wartender Umschalttimer
                        @JsonProperty("switch") boolean switchTimer) {

        public Event {
            categories = categories == null ? List.of() : categories;
        }
    }

    public record Hit(@JsonProperty("channel_id") String channelId,
                      @JsonProperty("channel_name") String channelName,
                      @JsonProperty("start_time") long startTime,
                      @JsonProperty("stop_time") long stopTime,
                      @JsonProperty("title") String title,
                      @JsonProperty("short_text") String shortText,
                      @JsonProperty("parental_rating") Integer parentalRating,
                      @JsonProperty("timer") String timer,
                      @JsonProperty("rating") Double rating) {
    }

    // total nur bei der Liste (mode "list"), sonst null
    public record HitResult(@JsonProperty("total") Long total,
                            @JsonProperty("hits") List<Hit> hits) {

        public HitResult {
            hits = hits == null ? List.of() : hits;
        }
    }
}
