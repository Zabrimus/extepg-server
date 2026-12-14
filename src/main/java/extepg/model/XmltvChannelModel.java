package extepg.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Objects;

public class XmltvChannelModel {
    @JsonProperty("ext_id")
    private String extId;

    @JsonProperty("source")
    private String source;

    @JsonProperty("display_name")
    private String displayName;

    @JsonProperty("icon")
    private String icon;

    @JsonProperty("merge")
    private int merge;

    public XmltvChannelModel() {
    }

    public String getExtId() {
        return extId;
    }

    public void setExtId(String extId) {
        this.extId = extId;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public int getMerge() {
        return merge;
    }

    public void setMerge(int merge) {
        this.merge = merge;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        XmltvChannelModel that = (XmltvChannelModel) o;
        return Objects.equals(extId, that.extId) && Objects.equals(source, that.source);
    }

    @Override
    public int hashCode() {
        return Objects.hash(extId, source);
    }
}
