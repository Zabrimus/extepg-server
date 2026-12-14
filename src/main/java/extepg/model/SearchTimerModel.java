package extepg.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.micrometer.common.util.StringUtils;

import java.time.LocalTime;
import java.util.List;

public class SearchTimerModel {
    @JsonProperty("id")
    private int id = -1;

    @JsonProperty("name")
    private String name;

    @JsonProperty("vdr_id")
    private int vdrId;

    @JsonProperty("vdr_name")
    private String vdrName;

    @JsonProperty("hits")
    private int hits;

    @JsonProperty("channel_id")
    private List<String> includedChannelIds;

    private List<String> includedChannelNames;

    @JsonProperty("channel_exclude")
    private List<String> excludedChannelIds;

    @JsonProperty("channel_group")
    private List<String> includedChannelGroups;

    @JsonProperty("channel_group_exclude")
    private List<String> excludedChannelGroups;

    @JsonProperty("search_category")
    private List<String> includedCategories;

    @JsonProperty("search_category_all")
    private boolean includedAllCategories;

    @JsonProperty("search_category_exclude")
    private List<String> excludedCategories;

    @JsonProperty("search_category_exclude_all")
    private boolean excludedAllCategories;

    private List<String> excludedChannelNames;

    @JsonProperty("title")
    private String title;

    @JsonProperty("title_type")
    private int titleType;

    @JsonProperty("title_case")
    private boolean titleCase;

    @JsonProperty("title_exclude")
    private String excludeTitle;

    @JsonProperty("title_exclude_type")
    private int excludeTitleType;

    @JsonProperty("title_exclude_case")
    private boolean excludeTitleCase;

    @JsonProperty("shorttext")
    private String shortText;

    @JsonProperty("shorttext_type")
    private int shortTextType;

    @JsonProperty("shorttext_case")
    private boolean shortTextCase;

    @JsonProperty("shorttext_exclude")
    private String excludeShortText;

    @JsonProperty("shorttext_exclude_type")
    private int excludeShortTextType;

    @JsonProperty("shorttext_exclude_case")
    private boolean excludeShortTextCase;

    @JsonProperty("description")
    private String description;

    @JsonProperty("description_type")
    private int descriptionType;

    @JsonProperty("description_case")
    private boolean descriptionCase;

    @JsonProperty("description_exclude")
    private String excludeDescription;

    @JsonProperty("description_exclude_type")
    private int excludeDescriptionType;

    @JsonProperty("description_exclude_case")
    private boolean excludeDescriptionCase;

    @JsonProperty("search_season")
    private String season;

    @JsonProperty("search_episode")
    private String episode;

    @JsonProperty("fsk")
    private Integer fsk;

    @JsonProperty("no_series")
    private boolean noSeries;

    @JsonProperty("search_days")
    private List<String> days;

    @JsonProperty("search_time_from_from")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm:ss")
    private LocalTime timeFromFrom;

    @JsonProperty("search_time_from_to")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm:ss")
    private LocalTime timeFromTo;

    @JsonProperty("search_time_to_from")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm:ss")
    private LocalTime timeToFrom;

    @JsonProperty("search_time_to_to")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm:ss")
    private LocalTime timeToTo;

    @JsonProperty("check_dups_title")
    private boolean checkDupsTitle;

    @JsonProperty("check_dups_short_text")
    private boolean checkDupsShortText;

    @JsonProperty("check_dups_season")
    private boolean checkDupsSeason;

    @JsonProperty("check_dups_episode")
    private boolean checkDupsEpisode;

    @JsonProperty("enabled")
    private boolean enabled = true;

    @JsonProperty("active")
    private boolean active;

    @JsonProperty("vps")
    private boolean vps;

    @JsonProperty("only_vdr")
    private boolean onlyVdr;

    @JsonProperty("priority")
    private int priority;

    @JsonProperty("lifetime")
    private int lifetime;

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getVdrId() {
        return vdrId;
    }

    public void setVdrId(int vdrId) {
        this.vdrId = vdrId;
    }

    public String getVdrName() {
        return vdrName;
    }

    public void setVdrName(String vdrName) {
        this.vdrName = vdrName;
    }

    public int getHits() {
        return hits;
    }

    public void setHits(int hits) {
        this.hits = hits;
    }

    public List<String> getIncludedChannelIds() {
        return includedChannelIds;
    }

    public void setIncludedChannelIds(List<String> includedChannelIds) {
        this.includedChannelIds = includedChannelIds;
    }

    public List<String> getIncludedChannelNames() {
        return includedChannelNames;
    }

    public void setIncludedChannelNames(List<String> includedChannelNames) {
        this.includedChannelNames = includedChannelNames;
    }

    public List<String> getExcludedChannelIds() {
        return excludedChannelIds;
    }

    public void setExcludedChannelIds(List<String> excludedChannelIds) {
        this.excludedChannelIds = excludedChannelIds;
    }

    public List<String> getExcludedChannelNames() {
        return excludedChannelNames;
    }

    public void setExcludedChannelNames(List<String> excludedChannelNames) {
        this.excludedChannelNames = excludedChannelNames;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        if (StringUtils.isEmpty(title)) {
            this.title = null;
        } else {
            this.title = title;
        }
    }

    public int getTitleType() {
        return titleType;
    }

    public void setTitleType(int titleType) {
        this.titleType = titleType;
    }

    public boolean isTitleCase() {
        return titleCase;
    }

    public void setTitleCase(boolean titleCase) {
        this.titleCase = titleCase;
    }

    public String getExcludeTitle() {
        return excludeTitle;
    }

    public void setExcludeTitle(String excludeTitle) {
        if (StringUtils.isEmpty(excludeTitle)) {
            this.excludeTitle = null;
        } else {
            this.excludeTitle = excludeTitle;
        }
    }

    public int getExcludeTitleType() {
        return excludeTitleType;
    }

    public void setExcludeTitleType(int excludeTitleType) {
        this.excludeTitleType = excludeTitleType;
    }

    public boolean isExcludeTitleCase() {
        return excludeTitleCase;
    }

    public void setExcludeTitleCase(boolean excludeTitleCase) {
        this.excludeTitleCase = excludeTitleCase;
    }

    public String getShortText() {
        return shortText;
    }

    public void setShortText(String shortText) {
        if (StringUtils.isEmpty(shortText)) {
            this.shortText = null;
        } else {
            this.shortText = shortText;
        }
    }

    public int getShortTextType() {
        return shortTextType;
    }

    public void setShortTextType(int shortTextType) {
        this.shortTextType = shortTextType;
    }

    public boolean isShortTextCase() {
        return shortTextCase;
    }

    public void setShortTextCase(boolean shortTextCase) {
        this.shortTextCase = shortTextCase;
    }

    public String getExcludeShortText() {
        return excludeShortText;
    }

    public void setExcludeShortText(String excludeShortText) {
        if (StringUtils.isEmpty(excludeShortText)) {
            this.excludeShortText = null;
        } else {
            this.excludeShortText = excludeShortText;
        }
    }

    public int getExcludeShortTextType() {
        return excludeShortTextType;
    }

    public void setExcludeShortTextType(int excludeShortTextType) {
        this.excludeShortTextType = excludeShortTextType;
    }

    public boolean isExcludeShortTextCase() {
        return excludeShortTextCase;
    }

    public void setExcludeShortTextCase(boolean excludeShortTextCase) {
        this.excludeShortTextCase = excludeShortTextCase;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        if (StringUtils.isEmpty(description)) {
            this.description = null;
        } else {
            this.description = description;
        }
    }

    public int getDescriptionType() {
        return descriptionType;
    }

    public void setDescriptionType(int descriptionType) {
        this.descriptionType = descriptionType;
    }

    public boolean isDescriptionCase() {
        return descriptionCase;
    }

    public void setDescriptionCase(boolean descriptionCase) {
        this.descriptionCase = descriptionCase;
    }

    public String getExcludeDescription() {
        return excludeDescription;
    }

    public void setExcludeDescription(String excludeDescription) {
        if (StringUtils.isEmpty(excludeDescription)) {
            this.excludeDescription = null;
        } else {
            this.excludeDescription = excludeDescription;
        }
    }

    public int getExcludeDescriptionType() {
        return excludeDescriptionType;
    }

    public void setExcludeDescriptionType(int excludeDescriptionType) {
        this.excludeDescriptionType = excludeDescriptionType;
    }

    public boolean isExcludeDescriptionCase() {
        return excludeDescriptionCase;
    }

    public void setExcludeDescriptionCase(boolean excludeDescriptionCase) {
        this.excludeDescriptionCase = excludeDescriptionCase;
    }

    public String getSeason() {
        return season;
    }

    public void setSeason(String season) {
        if (StringUtils.isEmpty(season)) {
            this.season = null;
        } else {
            this.season = season;
        }
    }

    public String getEpisode() {
        return episode;
    }

    public void setEpisode(String episode) {
        if (StringUtils.isEmpty(episode)) {
            this.episode = null;
        } else {
            this.episode = episode;
        }
    }

    public Integer getFsk() {
        return fsk;
    }

    public void setFsk(Integer fsk) {
        this.fsk = fsk;
    }

    public boolean isNoSeries() {
        return noSeries;
    }

    public void setNoSeries(boolean noSeries) {
        this.noSeries = noSeries;
    }

    public List<String> getDays() {
        return days;
    }

    public void setDays(List<String> days) {
        this.days = days;
    }

    public LocalTime getTimeFromFrom() {
        return timeFromFrom;
    }

    public void setTimeFromFrom(LocalTime timeFromFrom) {
        this.timeFromFrom = timeFromFrom;
    }

    public LocalTime getTimeFromTo() {
        return timeFromTo;
    }

    public void setTimeFromTo(LocalTime timeFromTo) {
        this.timeFromTo = timeFromTo;
    }

    public LocalTime getTimeToFrom() {
        return timeToFrom;
    }

    public void setTimeToFrom(LocalTime timeToFrom) {
        this.timeToFrom = timeToFrom;
    }

    public LocalTime getTimeToTo() {
        return timeToTo;
    }

    public void setTimeToTo(LocalTime timeToTo) {
        this.timeToTo = timeToTo;
    }

    public boolean isCheckDupsTitle() {
        return checkDupsTitle;
    }

    public void setCheckDupsTitle(boolean checkDupsTitle) {
        this.checkDupsTitle = checkDupsTitle;
    }

    public boolean isCheckDupsShortText() {
        return checkDupsShortText;
    }

    public void setCheckDupsShortText(boolean checkDupsShortText) {
        this.checkDupsShortText = checkDupsShortText;
    }

    public boolean isCheckDupsSeason() {
        return checkDupsSeason;
    }

    public void setCheckDupsSeason(boolean checkDupsSeason) {
        this.checkDupsSeason = checkDupsSeason;
    }

    public boolean isCheckDupsEpisode() {
        return checkDupsEpisode;
    }

    public void setCheckDupsEpisode(boolean checkDupsEpisode) {
        this.checkDupsEpisode = checkDupsEpisode;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public boolean isVps() {
        return vps;
    }

    public void setVps(boolean vps) {
        this.vps = vps;
    }

    public boolean isOnlyVdr() {
        return onlyVdr;
    }

    public void setOnlyVdr(boolean ovdr) {
        this.onlyVdr = ovdr;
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

    public List<String> getIncludedChannelGroups() {
        return includedChannelGroups;
    }

    public void setIncludedChannelGroups(List<String> includedChannelGroups) {
        this.includedChannelGroups = includedChannelGroups;
    }

    public List<String> getExcludedChannelGroups() {
        return excludedChannelGroups;
    }

    public void setExcludedChannelGroups(List<String> excludedChannelGroups) {
        this.excludedChannelGroups = excludedChannelGroups;
    }

    public List<String> getIncludedCategories() {
        return includedCategories;
    }

    public void setIncludedCategories(List<String> includedCategories) {
        this.includedCategories = includedCategories;
    }

    public boolean getIncludedAllCategories() {
        return includedAllCategories;
    }

    public void setIncludedAllCategories(boolean includedAllCategories) {
        this.includedAllCategories = includedAllCategories;
    }

    public List<String> getExcludedCategories() {
        return excludedCategories;
    }

    public void setExcludedCategories(List<String> excludedCategories) {
        this.excludedCategories = excludedCategories;
    }

    public boolean getExcludedAllCategories() {
        return excludedAllCategories;
    }

    public void setExcludedAllCategories(boolean excludedAllCategories) {
        this.excludedAllCategories = excludedAllCategories;
    }

    @Override
    public String toString() {
        return "SearchTimerModel{" +
                "id=" + id +
                ", name='" + name + '\'' +
                ", vdrId=" + vdrId +
                ", vdrName='" + vdrName + '\'' +
                ", includedChannelIds=" + includedChannelIds +
                ", includedChannelNames=" + includedChannelNames +
                ", excludedChannelIds=" + excludedChannelIds +
                ", includedChannelGroups=" + includedChannelGroups +
                ", excludedChannelGroups=" + excludedChannelGroups +
                ", includedCategories=" + includedCategories +
                ", includedAllCategories=" + includedAllCategories +
                ", excludedCategories=" + excludedCategories +
                ", excludedAllCategories=" + excludedAllCategories +
                ", excludedChannelNames=" + excludedChannelNames +
                ", title='" + title + '\'' +
                ", titleType=" + titleType +
                ", titleCase=" + titleCase +
                ", excludeTitle='" + excludeTitle + '\'' +
                ", excludeTitleType=" + excludeTitleType +
                ", excludeTitleCase=" + excludeTitleCase +
                ", shortText='" + shortText + '\'' +
                ", shortTextType=" + shortTextType +
                ", shortTextCase=" + shortTextCase +
                ", excludeShortText='" + excludeShortText + '\'' +
                ", excludeShortTextType=" + excludeShortTextType +
                ", excludeShortTextCase=" + excludeShortTextCase +
                ", description='" + description + '\'' +
                ", descriptionType=" + descriptionType +
                ", descriptionCase=" + descriptionCase +
                ", excludeDescription='" + excludeDescription + '\'' +
                ", excludeDescriptionType=" + excludeDescriptionType +
                ", excludeDescriptionCase=" + excludeDescriptionCase +
                ", season='" + season + '\'' +
                ", episode='" + episode + '\'' +
                ", fsk=" + fsk +
                ", noSeries=" + noSeries +
                ", days=" + days +
                ", timeFromFrom=" + timeFromFrom +
                ", timeFromTo=" + timeFromTo +
                ", timeToFrom=" + timeToFrom +
                ", timeToTo=" + timeToTo +
                ", checkDupsTitle=" + checkDupsTitle +
                ", checkDupsShortText=" + checkDupsShortText +
                ", checkDupsSeason=" + checkDupsSeason +
                ", checkDupsEpisode=" + checkDupsEpisode +
                ", enabled=" + enabled +
                ", active=" + active +
                ", vps=" + vps +
                ", onlyVdr=" + onlyVdr +
                ", priority=" + priority +
                ", lifetime=" + lifetime +
                '}';
    }
}
