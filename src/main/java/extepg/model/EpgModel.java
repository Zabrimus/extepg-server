package extepg.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class EpgModel {
    @JsonProperty("start_time")
    private long startTime;

    @JsonProperty("stop_time")
    private Long stopTime;

    @JsonProperty("title")
    private String title;

    @JsonProperty("short_text")
    private String shortText;

    @JsonProperty("description")
    private String description;

    @JsonProperty("timezone")
    private String timeZone;

    // FSK in Jahren, null = keine Angabe
    @JsonProperty("parental_rating")
    private Integer parentalRating;

    @JsonProperty("channel_id")
    private String channelId;

    @JsonProperty("season")
    private Integer season;

    @JsonProperty("episode")
    private Integer episode;

    // Serie oder Sendung mit mehreren Folgen (nur aus get_epg_overview_entry)
    @JsonProperty("series")
    private boolean series;

    public String getChannelId() {
        return channelId;
    }

    public void setChannelId(String channelId) {
        this.channelId = channelId;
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

    public boolean isSeries() {
        return series;
    }

    public void setSeries(boolean series) {
        this.series = series;
    }

    public Integer getParentalRating() {
        return parentalRating;
    }

    public void setParentalRating(Integer parentalRating) {
        this.parentalRating = parentalRating;
    }

    public long getStartTime() {
        return startTime;
    }

    public void setStartTime(long startTime) {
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

    public String getTimeZone() {
        return timeZone;
    }

    public void setTimeZone(String timeZone) {
        this.timeZone = timeZone;
    }

    @Override
    public String toString() {
        return "EpgModel{" +
                "startTime=" + startTime +
                ", stopTime=" + stopTime +
                ", title='" + title + '\'' +
                ", shortText='" + shortText + '\'' +
                ", description='" + description + '\'' +
                ", timeZone='" + timeZone + '\'' +
                '}';
    }
}