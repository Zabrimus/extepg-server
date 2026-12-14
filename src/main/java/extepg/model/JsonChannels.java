package extepg.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class JsonChannels {

    @JsonProperty("name")
    private String name;
    @JsonProperty("contentId")
    private String contentId;

    public JsonChannels() {
    }

    public JsonChannels(String name, String contentId) {
        this.name = name;
        this.contentId = contentId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getContentId() {
        return contentId;
    }

    public void setContentId(String contentId) {
        this.contentId = contentId;
    }
}
