package extepg.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Programmübersicht: Kanäle mit ihren Sendungen in einem Zeitfenster (get_epg_overview).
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
                        // "active", "inactive" oder null (kein Timer)
                        @JsonProperty("timer") String timer,
                        // beste Bewertung als Anteil 0..1, null = keine
                        @JsonProperty("rating") Double rating) {

        public Event {
            categories = categories == null ? List.of() : categories;
        }
    }
}
