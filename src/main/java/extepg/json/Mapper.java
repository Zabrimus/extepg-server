package extepg.json;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule;
import extepg.model.*;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

public class Mapper {
    private static final ObjectMapper jsonMapper = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .addModule(new Jdk8Module())
            .addModule(new ParameterNamesModule())
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    public static String toJson(Object value) {
        try {
            return jsonMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }

    public static boolean hasNonEmptyArray(String json, String field) {
        if (json == null || json.isBlank()) {
            return false;
        }

        try (JsonParser parser = jsonMapper.createParser(json)) {
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                return false;
            }
            while (parser.nextToken() == JsonToken.FIELD_NAME) {
                String name = parser.currentName();
                JsonToken value = parser.nextToken();
                if (field.equals(name)) {
                    return value == JsonToken.START_ARRAY && parser.nextToken() != JsonToken.END_ARRAY;
                }
                parser.skipChildren();
            }
            return false;
        } catch (IOException e) {
            return false;
        }
    }

    public static boolean isJsonObject(String json) {
        if (json == null || json.isBlank()) {
            return false;
        }

        try {
            return jsonMapper.readTree(json).isObject();
        } catch (JsonProcessingException e) {
            return false;
        }
    }

    public static Integer[] toIntegerArray(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }

        try {
            JsonNode node = jsonMapper.readTree(json);
            if (node == null || !node.isArray()) {
                return null;
            }

            Integer[] result = new Integer[node.size()];
            for (int i = 0; i < node.size(); i++) {
                JsonNode element = node.get(i);
                if (!element.isInt()) {
                    return null;
                }
                result[i] = element.intValue();
            }
            return result;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    public static String readText(String json, String field) {
        if (json == null) {
            return null;
        }

        try {
            JsonNode node = jsonMapper.readTree(json).get(field);
            return node == null || node.isNull() ? null : node.asText();
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    public static <T> T copy(T value, Class<T> type) {
        // nicht convertValue(): das liefert bei gleichem Typ dasselbe Objekt zurück
        try {
            return jsonMapper.readValue(jsonMapper.writeValueAsBytes(value), type);
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static List<TimerModel> toTimerModelList(String timerString) {
        return fromJsonList(timerString, TimerModel.class);
    }

    public static List<SearchTimerModel> toSearchTimerModelList(String timerString) {
        return fromJsonList(timerString, SearchTimerModel.class);
    }

    public static List<TimerDuplicateDoneModel> toTimerDuplicateDoneModelList(String entries) {
        return fromJsonList(entries, TimerDuplicateDoneModel.class);
    }

    public static TimerModel toTimerModel(String timerJson) {
        return fromJson(timerJson, TimerModel.class);
    }

    public static List<EpgActionVdr> toEpgActionVdrList(String vdrs) {
        return fromJsonList(vdrs, EpgActionVdr.class);
    }

    public static List<SwitchTimerModel> toSwitchTimerModelList(String switchTimers) {
        return fromJsonList(switchTimers, SwitchTimerModel.class);
    }

    public static EpgModel toEpgModel(String epgJson) {
        return fromJson(epgJson, EpgModel.class);
    }

    public static List<EpgGridModel.Channel> toEpgGridChannelList(String channels) {
        return fromJsonList(channels, EpgGridModel.Channel.class);
    }

    public static EpgGridModel.HitResult toEpgGridHitResult(String hits) {
        return fromJson(hits, EpgGridModel.HitResult.class);
    }

    public static List<VdrChannelWithMappingsModel> toVdrChannelWithMappingsModel(String channels) {
        return fromJsonList(channels, VdrChannelWithMappingsModel.class);
    }

    public static List<XmltvChannelModel> toXmltvChannelModel(String channels) {
        return fromJsonList(channels, XmltvChannelModel.class);
    }

    public static List<VDR> toVDRList(String vdrs) {
        return fromJsonList(vdrs, VDR.class);
    }

    public static List<DryRunSearchTimerModel> toDryRunSearchTimerModelList(String rows) {
        return fromJsonList(rows, DryRunSearchTimerModel.class);
    }

    private static <T> T fromJson(String json, Class<T> type) {
        if (json == null) {
            return null;
        }

        try {
            return jsonMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }

    private static <T> List<T> fromJsonList(String json, Class<T> elementType) {
        if (json == null || json.isEmpty()) {
            return Collections.emptyList();
        }

        try {
            JavaType list = jsonMapper.getTypeFactory().constructCollectionType(List.class, elementType);
            return jsonMapper.readValue(json, list);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }
}
