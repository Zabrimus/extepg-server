package extepg.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** Eine Zeile der Tabelle {@code recordings} (siehe {@code get_recordings()}). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RecordingModel(
        @JsonProperty("id") Integer id,
        @JsonProperty("path") String path,
        @JsonProperty("name") String name,
        @JsonProperty("folder") String folder,
        @JsonProperty("title") String title,
        @JsonProperty("edited") boolean edited,
        @JsonProperty("pes") boolean pes,
        @JsonProperty("start_time") LocalDateTime startTime,
        @JsonProperty("channel_number") Integer channelNumber,
        @JsonProperty("resume_id") Integer resumeId,
        @JsonProperty("priority") Integer priority,
        @JsonProperty("lifetime") Integer lifetime,
        @JsonProperty("has_info") boolean hasInfo,
        @JsonProperty("channel_id") String channelId,
        @JsonProperty("channel_name") String channelName,
        @JsonProperty("event_id") Long eventId,
        @JsonProperty("event_start") Long eventStart,
        @JsonProperty("event_duration") Integer eventDuration,
        @JsonProperty("info_title") String infoTitle,
        @JsonProperty("short_text") String shortText,
        @JsonProperty("description") String description,
        @JsonProperty("genres") List<Integer> genres,
        @JsonProperty("parental_rating") Integer parentalRating,
        @JsonProperty("components") List<Component> components,
        @JsonProperty("vps") Long vps,
        @JsonProperty("fps") Double fps,
        @JsonProperty("frame_parameters") String frameParameters,
        @JsonProperty("errors") Integer errors,
        @JsonProperty("aux") String aux,
        @JsonProperty("info_unknown") Map<String, List<String>> infoUnknown,
        @JsonProperty("video_files") int videoFiles,
        @JsonProperty("video_size") long videoSize,
        @JsonProperty("frames") Long frames,
        @JsonProperty("length") Integer length,
        @JsonProperty("resume_frame") Long resumeFrame,
        @JsonProperty("marks") List<Mark> marks,
        @JsonProperty("recording") boolean recording,
        @JsonProperty("other_files") Map<String, Long> otherFiles,
        @JsonProperty("first_seen") OffsetDateTime firstSeen,
        @JsonProperty("last_seen") OffsetDateTime lastSeen) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Component(
            @JsonProperty("stream") int stream,
            @JsonProperty("type") int type,
            @JsonProperty("language") String language,
            @JsonProperty("description") String description) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Mark(
            @JsonProperty("position") String position,
            @JsonProperty("offset") double offset,
            @JsonProperty("comment") String comment) {
    }
}
