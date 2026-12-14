package extepg.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public class VdrChannelWithMappingsModel {
    @JsonProperty("channel_name")
    private String channelName;

    @JsonProperty("channel_id")
    private String channelId;

    @JsonProperty("channel_group")
    private String channelGroup;

    @JsonProperty("channel_number")
    private Integer channelNumber;

    @JsonProperty("xmltv")
    private List<XmltvMapping> xmltv;

    public VdrChannelWithMappingsModel() {
    }

    public String getChannelName() {
        return channelName;
    }

    public void setChannelName(String channelName) {
        this.channelName = channelName;
    }

    public String getChannelId() {
        return channelId;
    }

    public void setChannelId(String channelId) {
        this.channelId = channelId;
    }

    public String getChannelGroup() {
        return channelGroup;
    }

    public void setChannelGroup(String channelGroup) {
        this.channelGroup = channelGroup;
    }

    public Integer getChannelNumber() {
        return channelNumber;
    }

    public void setChannelNumber(Integer channelNumber) {
        this.channelNumber = channelNumber;
    }

    public List<XmltvMapping> getXmltv() {
        return xmltv;
    }

    public void setXmltv(List<XmltvMapping> xmltv) {
        this.xmltv = xmltv;
    }

    @Override
    public String toString() {
        return "VdrChannelWithMappingsModel{" +
                "channelName='" + channelName + '\'' +
                ", channelId='" + channelId + '\'' +
                ", channelGroup='" + channelGroup + '\'' +
                ", channelNumber=" + channelNumber +
                ", xmltv=" + xmltv +
                '}';
    }

    public static class XmltvMapping {
        @JsonProperty("display_name")
        private String displayName;

        @JsonProperty("ext_id")
        private String extId;

        @JsonProperty("source")
        private String source;

        @JsonProperty("merge")
        private Integer merge;

        public XmltvMapping() {
        }

        public String getDisplayName() {
            return displayName;
        }

        public void setDisplayName(String name) {
            this.displayName = name;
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

        public Integer getMerge() {
            return merge;
        }

        public void setMerge(Integer merge) {
            this.merge = merge;
        }

        @Override
        public String toString() {
            return "XmltvMapping{" +
                    "displayName='" + displayName + '\'' +
                    ", extId='" + extId + '\'' +
                    ", source='" + source + '\'' +
                    ", merge=" + merge +
                    '}';
        }
    }
}