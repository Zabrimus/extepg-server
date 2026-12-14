package extepg.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public class TimerDuplicateDoneModel {

    @JsonProperty("id")
    private Integer id;

    @JsonProperty("vdr_name")
    private String vdrName;

    @JsonProperty("channel_id")
    private String channelId;

    @JsonProperty("channel_name")
    private String channelName;

    @JsonProperty("start_time")
    private Long startTime;

    @JsonProperty("stop_time")
    private Long stopTime;

    @JsonProperty("title")
    private String title;

    @JsonProperty("short_text")
    private String shortText;

    @JsonProperty("season")
    private Integer season;

    @JsonProperty("episode")
    private Integer episode;

    @JsonProperty("searchtimer_id")
    private Integer searchtimerId;

    @JsonProperty("done")
    private boolean done;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getVdrName() {
        return vdrName;
    }

    public void setVdrName(String vdrName) {
        this.vdrName = vdrName;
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

    public Integer getSearchtimerId() {
        return searchtimerId;
    }

    public void setSearchtimerId(Integer searchtimerId) {
        this.searchtimerId = searchtimerId;
    }

    public boolean isDone() {
        return done;
    }

    public void setDone(boolean done) {
        this.done = done;
    }
}
