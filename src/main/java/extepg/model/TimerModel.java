package extepg.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.apache.commons.lang3.StringUtils;

public class TimerModel {
    private int id;
    private String vdr;
    private int timerId;
    private int flags;
    private String channelId;
    private String channelName;
    private long day;
    private long firstDay;
    private int weekdays;
    private int eventId;
    private int start;
    private int stop;
    private long startTime = -1;
    private long stopTime = -1;
    private int priority;
    private int lifetime;
    private String fileName;
    private String pattern;
    private String aux;
    private String rawData;
    private String status;
    private String title;
    private String short_text;
    private String description;
    private int season;
    private int episode;
    private int searchtimerId;
    private String searchtimerName;
    private String duplicateSearchtimer;
    private String duplicateChannelName;
    private long duplicateStartTime;
    // "partial", "title" oder beides mit Komma; null = Timer und Sendung passen zusammen (get_timer)
    private String epgWarning;

    // gui helper get methods
    public String getGuiTitle() {
        String result;

        if (StringUtils.isNotEmpty(title)) {
            result = title;

            if (StringUtils.isNotEmpty(short_text)) {
                result = result + " - " + short_text;
            }
        } else {
            result = fileName;
        }

        return result;
    }

    // usual getter and setter
    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getVdr() {
        return vdr;
    }

    public void setVdr(String vdr) {
        this.vdr = vdr;
    }

    @JsonProperty("timer_id")
    public int getTimerId() {
        return timerId;
    }

    @JsonProperty("timer_id")
    public void setTimerId(int timerId) {
        this.timerId = timerId;
    }

    @JsonProperty("searchtimer_id")
    public int getSearchTimerId() {
        return searchtimerId;
    }

    @JsonProperty("searchtimer_id")
    public void setSearchTimerId(int searchtimerId) {
        this.searchtimerId = searchtimerId;
    }

    @JsonProperty("searchtimer_name")
    public String getSearchtimerName() {
        return searchtimerName;
    }

    @JsonProperty("searchtimer_name")
    public void setSearchtimerName(String searchtimerName) {
        this.searchtimerName = searchtimerName;
    }

    // Hinweis auf eine überzählige Dublette (siehe get_timer), sonst null
    @JsonProperty("duplicate_searchtimer")
    public String getDuplicateSearchtimer() {
        return duplicateSearchtimer;
    }

    @JsonProperty("duplicate_searchtimer")
    public void setDuplicateSearchtimer(String duplicateSearchtimer) {
        this.duplicateSearchtimer = duplicateSearchtimer;
    }

    @JsonProperty("duplicate_channel_name")
    public String getDuplicateChannelName() {
        return duplicateChannelName;
    }

    @JsonProperty("duplicate_channel_name")
    public void setDuplicateChannelName(String duplicateChannelName) {
        this.duplicateChannelName = duplicateChannelName;
    }

    @JsonProperty("epg_warning")
    public String getEpgWarning() {
        return epgWarning;
    }

    @JsonProperty("epg_warning")
    public void setEpgWarning(String epgWarning) {
        this.epgWarning = epgWarning;
    }

    @JsonProperty("duplicate_start_time")
    public long getDuplicateStartTime() {
        return duplicateStartTime;
    }

    @JsonProperty("duplicate_start_time")
    public void setDuplicateStartTime(long duplicateStartTime) {
        this.duplicateStartTime = duplicateStartTime;
    }

    public int getFlags() {
        return flags;
    }

    public void setFlags(int flags) {
        this.flags = flags;
    }

    @JsonProperty("channel_id")
    public String getChannelId() {
        return channelId;
    }

    @JsonProperty("channel_id")
    public void setChannelId(String channelId) {
        this.channelId = channelId;
    }

    @JsonProperty("channel_name")
    public String getChannelName() {
        return channelName;
    }

    @JsonProperty("channel_name")
    public void setChannelName(String channelName) {
        this.channelName = channelName;
    }

    public long getDay() {
        return day;
    }

    public void setDay(long day) {
        this.day = day;
    }

    @JsonProperty("first_day")
    public long getFirstDay() {
        return firstDay;
    }

    @JsonProperty("first_day")
    public void setFirstDay(long firstDay) {
        this.firstDay = firstDay;
    }

    public String getWeekdaysAsString() {
        String result = "";
        if ((weekdays & 1) > 0) {
            result += "M";
        } else {
            result += "-";
        }

        if ((weekdays & 2) > 0) {
            result += "D";
        } else {
            result += "-";
        }

        if ((weekdays & 4) > 0) {
            result += "M";
        } else {
            result += "-";
        }

        if ((weekdays & 8) > 0) {
            result += "D";
        } else {
            result += "-";
        }

        if ((weekdays & 16) > 0) {
            result += "F";
        } else {
            result += "-";
        }

        if ((weekdays & 32) > 0) {
            result += "S";
        } else {
            result += "-";
        }

        if ((weekdays & 64) > 0) {
            result += "S";
        } else {
            result += "-";
        }

        return result;
    }

    public int getWeekdays() {
        return weekdays;
    }

    public void setWeekdays(int weekdays) {
        this.weekdays = weekdays;
    }

    @JsonProperty("event_id")
    public int getEventId() {
        return eventId;
    }

    @JsonProperty("event_id")
    public void setEventId(int eventId) {
        this.eventId = eventId;
    }

    public int getStart() {
        return start;
    }

    public void setStart(int start) {
        this.start = start;
    }

    public int getStop() {
        return stop;
    }

    public void setStop(int stop) {
        this.stop = stop;
    }

    @JsonProperty("start_time")
    public long getStartTime() {
        return startTime;
    }

    @JsonProperty("start_time")
    public void setStartTime(long startTime) {
        this.startTime = startTime;
    }

    @JsonProperty("stop_time")
    public long getStopTime() {
        return stopTime;
    }

    @JsonProperty("stop_time")
    public void setStopTime(long stopTime) {
        this.stopTime = stopTime;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    public int getLifetime() {
        return lifetime;
    }

    public void setLifetime(int lifetime) {
        this.lifetime = lifetime;
    }

    @JsonProperty("filename")
    public String getFileName() {
        return fileName;
    }

    @JsonProperty("filename")
    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getAux() {
        return aux;
    }

    public void setAux(String aux) {
        this.aux = aux;
    }

    @JsonProperty("raw_data")
    public String getRawData() {
        return rawData;
    }

    @JsonProperty("raw_data")
    public void setRawData(String rawData) {
        this.rawData = rawData;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getPattern() {
        return pattern;
    }

    public void setPattern(String pattern) {
        this.pattern = pattern;
    }

    public String getTitle() {
        if (title == null || title.isEmpty()) {
            return "";
        }

        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getShortText() {
        return short_text;
    }

    @JsonProperty("short_text")
    public void setShortText(String short_text) {
        this.short_text = short_text;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public int getSeason() {
        return season;
    }

    public void setSeason(int season) {
        this.season = season;
    }

    public int getEpisode() {
        return episode;
    }

    public void setEpisode(int episode) {
        this.episode = episode;
    }
}
