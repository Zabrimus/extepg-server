package extepg.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public class DryRunSearchTimerModel {
    @JsonProperty("channel_id")
    private String channelId;

    @JsonProperty("channel_name")
    private String channelName;

    @JsonProperty("channel_group")
    private String channelGroup;

    @JsonProperty("start_time")
    private Long startTime;

    @JsonProperty("stop_time")
    private Long stopTime;

    @JsonProperty("title")
    private String title;

    @JsonProperty("short_text")
    private String shortText;

    @JsonProperty("description")
    private String description;

    @JsonProperty("season")
    private Integer season;

    @JsonProperty("episode")
    private Integer episode;

    @JsonProperty("parental_rating")
    private Integer parentalRating;

    @JsonProperty("event_id")
    private Integer eventId;

    @JsonProperty("timer_flags")
    private Integer timerFlags;

    @JsonProperty("timer_start_time")
    private Long timerStartTime;

    @JsonProperty("timer_stop_time")
    private Long timerStopTime;

    @JsonProperty("timer_priority")
    private Integer timerPriority;

    @JsonProperty("timer_lifetime")
    private Integer timerLifetime;

    @JsonProperty("category")
    private String category;

    public DryRunSearchTimerModel() {
    }

    public String getChannelId() {
        return channelId;
    }

    public void setChannelId(String channelId) {
        this.channelId = channelId;
    }

    public String getChannelName() {
        return channelName;
    }

    public void setChannelName(String channelName) {
        this.channelName = channelName;
    }

    public String getChannelGroup() {
        return channelGroup;
    }

    public void setChannelGroup(String channelGroup) {
        this.channelGroup = channelGroup;
    }

    public Long getStartTime() {
        return startTime;
    }

    public void setStartTime(Long startTime) {
        this.startTime = startTime;
    }

    public Long getStopTime() {
        return stopTime;
    }

    public void setStopTime(Long stopTime) {
        this.stopTime = stopTime;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getShortText() {
        return shortText;
    }

    public void setShortText(String shortText) {
        this.shortText = shortText;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getSeason() {
        return season;
    }

    public void setSeason(Integer season) {
        this.season = season;
    }

    public Integer getEpisode() {
        return episode;
    }

    public void setEpisode(Integer episode) {
        this.episode = episode;
    }

    public Integer getParentalRating() {
        return parentalRating;
    }

    public void setParentalRating(Integer parentalRating) {
        this.parentalRating = parentalRating;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public Integer getEventId() {
        return eventId;
    }

    public void setEventId(Integer eventId) {
        this.eventId = eventId;
    }

    public Integer getTimerFlags() {
        return timerFlags;
    }

    public void setTimerFlags(Integer timerFlags) {
        this.timerFlags = timerFlags;
    }

    public Long getTimerStartTime() {
        return timerStartTime;
    }

    public void setTimerStartTime(Long timerStartTime) {
        this.timerStartTime = timerStartTime;
    }

    public Long getTimerStopTime() {
        return timerStopTime;
    }

    public void setTimerStopTime(Long timerStopTime) {
        this.timerStopTime = timerStopTime;
    }

    public Integer getTimerPriority() {
        return timerPriority;
    }

    public void setTimerPriority(Integer timerPriority) {
        this.timerPriority = timerPriority;
    }

    public Integer getTimerLifetime() {
        return timerLifetime;
    }

    public void setTimerLifetime(Integer timerLifetime) {
        this.timerLifetime = timerLifetime;
    }
}
