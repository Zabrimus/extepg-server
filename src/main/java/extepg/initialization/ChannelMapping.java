package extepg.initialization;

import extepg.json.ChannelMappingRecord;
import extepg.json.Mapper;
import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.sql.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ApplicationScoped
public class ChannelMapping {
    private static final Pattern pattern = Pattern.compile("^(.*?):(.*?):(\\d{1,9})\\s*=\\s*(.*?)\\s*$");

    @SuppressWarnings("CdiInjectionPointsInspection")
    @Inject
    AgroalDataSource dataSource;

    @SuppressWarnings("unused")
    public ChannelMapping() {
    }

    private static List<String> readLines(Path path) throws IOException {
        try {
            return Files.readAllLines(path, StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            Log.warn("channelmap.conf is not valid UTF-8, reading it as ISO-8859-1");
            return Files.readAllLines(path, StandardCharsets.ISO_8859_1);
        }
    }

    void startup(@Observes @Priority(2) StartupEvent event) {
        readLines();
    }

    void readLines() {
        List<ChannelMappingRecord> mappings = new java.util.ArrayList<>();

        long lastChannelMappingTime = 0;
        long lastFileEpoch = 0;

        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select key, value from status where key = 'last_channel_mapping'")) {

            ResultSet result = ps.executeQuery();
            if (result.next()) {
                lastChannelMappingTime = Long.parseLong(result.getString("value"));
            }
        } catch (Exception e) {
            Log.error("Error executing SQL statement", e);
        }

        Path path = Paths.get("/etc/extepg/channelmap.conf");
        try {
            FileTime lastModified = Files.getLastModifiedTime(path);
            lastFileEpoch = lastModified.toInstant().getEpochSecond();
        } catch (IOException e) {
            Log.error("Error getting last modified time for channelmap.conf", e);
            return;
        }

        if (lastFileEpoch <= lastChannelMappingTime) {
            Log.info("Channel mapping file has not been modified since last update");
            return;
        }

        List<String> lines;
        try {
            lines = readLines(path);
        } catch (IOException e) {
            Log.error("Error reading channel map file \"/etc/extepg/channelmap.conf\"", e);
            return;
        }

        lines.forEach(line -> {
            String filtered = line.replaceAll("//.*$", "").strip();
            if (filtered.isEmpty()) {
                return;
            }

            Matcher matcher = pattern.matcher(filtered);
            boolean matchFound = matcher.find();

            if (matchFound) {
                mappings.add(new ChannelMappingRecord(
                                matcher.group(2),
                                matcher.group(4),
                                matcher.group(1),
                                Integer.parseInt(matcher.group(3)),
                                null,
                                null,
                                0
                        )
                );
            } else {
                Log.errorf("Invalid line in channelmap.conf: %s", filtered);
            }
        });

        String mapperJson = Mapper.toJson(mappings);

        try (Connection con = dataSource.getConnection();
             CallableStatement cs = con.prepareCall("call insert_channel_map(?)");
             CallableStatement cs2 = con.prepareCall("call update_lastmodified_channelmap(?)")) {
            cs.setString(1, mapperJson);
            cs.execute();

            cs2.setLong(1, lastFileEpoch);
            cs2.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }
}
