package extepg.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class VDR {
    @JsonProperty("id")
    private int id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("host")
    private String host;

    @JsonProperty("port")
    private String port;

    @JsonProperty("tz")
    private String tz;

    // Epoch-Sekunden; long wie die Spalte (bigint), int läuft 2038 über
    @JsonProperty("last_seen")
    private long last_seen;

    @JsonProperty("margin_start")
    private int margin_start;

    @JsonProperty("margin_stop")
    private int margin_stop;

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

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public String getPort() {
        return port;
    }

    public void setPort(String port) {
        this.port = port;
    }

    public String getTz() {
        return tz;
    }

    public void setTz(String tz) {
        this.tz = tz;
    }

    public long getLast_seen() {
        return last_seen;
    }

    public void setLast_seen(long last_seen) {
        this.last_seen = last_seen;
    }

    public int getMargin_start() {
        return margin_start;
    }

    public void setMargin_start(int margin_start) {
        this.margin_start = margin_start;
    }

    public int getMargin_stop() {
        return margin_stop;
    }

    public void setMargin_stop(int margin_stop) {
        this.margin_stop = margin_stop;
    }
}
