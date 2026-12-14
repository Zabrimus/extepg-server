package extepg.grabber.epg;

import extepg.common.ShutdownState;
import extepg.json.Mapper;
import extepg.model.JsonChannels;
import io.quarkus.logging.Log;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

public class Sample1 {
    private static final double OLE_UNIX_EPOCH_DAYS = 25569.0;
    private static final double SECONDS_PER_DAY = 86400.0;
    private static final ZoneId SOURCE_ZONE = ZoneId.of("Europe/Berlin");
    private static final Charset SOURCE_CHARSET = Charset.forName("windows-1252");
    private static final long UNZIP_TIMEOUT_SECONDS = 120;
    private static final long MAX_ROWS = 1_000_000;
    private static final long MAX_COLUMNS = 1_000;

    private final HttpClient client;

    public Sample1(HttpClient client) {
        this.client = client;
    }

    public static String num2Str(long num) {
        return Long.toString(num);
    }

    public static String processContent(String path, String epgId) {
        Map<Integer, Map<String, String>> table = new TreeMap<>();

        for (int num = 0; num < 2; num++) {
            String filename = path + "/" + epgId + ".tv" + (num + 1);
            File file = new File(filename);

            if (!file.exists() || !file.canRead()) {
                Log.errorf("Opening '%s' failed", filename);
                return null;
            }

            byte[] data;
            try {
                data = Files.readAllBytes(file.toPath());
            } catch (IOException e) {
                Log.errorf("Reading '%s' failed: %s", filename, e.getMessage());
                return null;
            }

            FieldReader reader = new FieldReader(data, 0);

            long row = 0;
            for (int i = 0; i < 10; i++) {
                if (reader.getOffset() >= data.length) break;

                int b = data[reader.getOffset()] & 0xFF;
                reader.setOffset(reader.getOffset() + 1);
                if (b == ' ') {
                    continue;
                }
                if (b < '0' || b > '9') {
                    Log.errorf("Invalid header in '%s': row count is not numeric", filename);
                    return null;
                }
                row = row * 10 + (b - '0');
            }

            long col = 0;
            while (reader.getOffset() < data.length) {
                int ch = data[reader.getOffset()] & 0xFF;
                reader.setOffset(reader.getOffset() + 1);

                if (ch == '\f') {
                    break;
                }

                if (ch == ' ') {
                    continue;
                }

                if (ch < '0' || ch > '9' || col > MAX_COLUMNS) {
                    Log.errorf("Invalid header in '%s': column count is not numeric or too large", filename);
                    return null;
                }

                col = col * 10 + (ch - '0');
            }

            if (row > MAX_ROWS || col > MAX_COLUMNS) {
                Log.errorf("Invalid header in '%s': %s rows, %s columns", filename, row, col);
                return null;
            }

            reader.setOffset(40); // seek to data section

            for (int c = 0; c < col && reader.getOffset() < data.length; c++) {
                Field header = new Field(reader);
                if (!header.isKnown()) {
                    Log.errorf("Invalid data in '%s': unknown field type in column header %s", filename, c);
                    return null;
                }

                String name = header.getString();

                for (int r = 0; r < row && reader.getOffset() < data.length; r++) {
                    Field field = new Field(reader);
                    if (!field.isKnown()) {
                        Log.errorf("Invalid data in '%s': unknown field type in column %s, row %s", filename, name, r);
                        return null;
                    }

                    if (field.isNumeric()) {
                        table.computeIfAbsent(r, k -> new TreeMap<>()).put(name, num2Str(field.getNumeric()));
                    } else if (field.isString()) {
                        table.computeIfAbsent(r, k -> new TreeMap<>()).put(name, field.getText());
                    }
                }
            }
        }

        return Mapper.toJson(Map.of("all", new ArrayList<>(table.values())));
    }

    private static void deleteRecursively(Path dir) {
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    Log.warnf("Error deleting %s: %s", p, e.getMessage());
                }
            });
        } catch (IOException e) {
            Log.warnf("Error deleting %s: %s", dir, e.getMessage());
        }
    }

    public String getChannels() {
        List<JsonChannels> channels = new ArrayList<>();

        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(
                    new String(Base64.getDecoder().decode("aHR0cDovL3d3dy5jbGlja2ZpbmRlci5kZS9kYXRlbi9vbmxpbmVkYXRhL2NmdHY1MjAvZGF0YWluZm8udHh0")))).build();

            HttpResponse<byte[]> response = HttpClients.sendBytes(client, request);
            if (!HttpClients.isSuccessful(response)) {
                Log.errorf("Unable to get channels: HTTP %s", response.statusCode());
                return null;
            }

            byte[] data = response.body();

            String bodyCp1252 = new String(data, SOURCE_CHARSET);
            String[] lines = bodyCp1252.lines().toArray(String[]::new);

            for (int i = 3; i + 1 < lines.length; i += 2) {
                channels.add(new JsonChannels(lines[i], lines[i + 1]));
            }

            return Mapper.toJson(channels);
        } catch (IOException e) {
            ShutdownState.logError("Unable to get channels: " + e.getMessage());
        }

        return null;
    }

    public String getEpg(String siteId) {
        String result = null;
        Path workDir = null;
        Process process = null;

        if (siteId == null || !siteId.matches("[A-Za-z0-9_-]+")) {
            Log.errorf("Invalid siteId: %s", siteId);
            return null;
        }

        try {
            String url = String.format(
                    new String(Base64.getDecoder().decode("aHR0cDovL3d3dy5jbGlja2ZpbmRlci5kZS9kYXRlbi9vbmxpbmVkYXRhL2NmdHY1MjAvdHZkYXRlbi1wcmVtaXVtLSVzLmNmdHY="), StandardCharsets.UTF_8),
                    siteId
            );

            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).build();

            HttpResponse<byte[]> response = HttpClients.sendBytes(client, request);
            if (response.statusCode() != 200) {
                Log.errorf("Unable to get epg for siteId %s: %s", siteId, response.statusCode());
                return null;
            }

            byte[] data = response.body();

            workDir = Files.createTempDirectory("sample1-");
            Path zipPath = workDir.resolve("epg.zip");
            Path unzippedDir = workDir.resolve("unzipped");
            Files.write(zipPath, data);

            String unzipCmd = "exec unzip -o -qq -P $(printf '\\267\\267\\267\\267\\267\\267\\267') -d \"$1\" \"$2\"";
            ProcessBuilder pb = new ProcessBuilder("/bin/sh", "-c", unzipCmd, "unzip", unzippedDir.toString(), zipPath.toString())
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD);

            process = pb.start();
            if (!process.waitFor(UNZIP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IOException("Unzip did not finish within " + UNZIP_TIMEOUT_SECONDS + " seconds");
            }
            int exitCode = process.exitValue();
            if (exitCode != 0 && exitCode != 1) { // 1 is warning
                throw new IOException("Unzip failed with code: " + exitCode);
            }

            result = processContent(unzippedDir.toString(), siteId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            ShutdownState.logError("Processing EPG data for siteId " + siteId + " interrupted");
        } catch (Exception e) {
            ShutdownState.logError("Error processing EPG data for siteId " + siteId, e);
        } finally {
            if (process != null && process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();

                boolean interrupted = Thread.interrupted();
                try {
                    process.waitFor(5, TimeUnit.SECONDS);
                } catch (InterruptedException ie) {
                    interrupted = true;
                }

                if (interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
            if (workDir != null) {
                deleteRecursively(workDir);
            }
        }

        return result;
    }

    public enum ContentType {
        CT_INT(3),
        CT_DATE_TIME(7),
        CT_STRING(8),
        CT_TWO_BYTE(11);

        private final int value;

        ContentType(int value) {
            this.value = value;
        }

        public static ContentType fromValue(int val) {
            for (ContentType ct : values()) {
                if (ct.value == val) {
                    return ct;
                }
            }

            return null;
        }

        public int getValue() {
            return value;
        }
    }

    public static class FieldReader {
        private final byte[] data;
        private int offset;

        public FieldReader(byte[] data, int offset) {
            this.data = data;
            this.offset = offset;
        }

        public int getOffset() {
            return offset;
        }

        public void setOffset(int offset) {
            this.offset = offset;
        }

        public long readInt(int bytes) {
            long lNumeric = 0;
            for (int i = 0; i < bytes; i++) {
                if (offset >= data.length) {
                    break;
                }

                int b = data[offset++] & 0xFF;
                lNumeric |= ((long) b) << (8 * i);
            }

            return lNumeric;
        }

        public String readString() {
            int length = (int) readInt(2);
            int end = Math.min(offset + length, data.length);
            String value = new String(data, offset, end - offset, SOURCE_CHARSET);
            offset = end;

            return value;
        }
    }

    public static class Field {
        private ContentType type;
        private String stringContent = "";
        private long numeric;
        private long unixTime;

        public Field(FieldReader reader) {
            read(reader);
        }

        public String getString() {
            return stringContent;
        }

        public boolean isKnown() {
            return type != null;
        }

        public long getNumeric() {
            return numeric;
        }

        public boolean isNumeric() {
            return type == ContentType.CT_INT || type == ContentType.CT_TWO_BYTE || type == ContentType.CT_DATE_TIME;
        }

        public boolean isString() {
            return type == ContentType.CT_STRING;
        }

        public String getText() {
            if (stringContent == null) {
                return "";
            }

            return stringContent.replace("<br>", "\n\n");
        }

        private void read(FieldReader reader) {
            int rawType = (int) reader.readInt(2);
            type = ContentType.fromValue(rawType);

            if (type == null) {
                return;
            }

            switch (type) {
                case CT_STRING -> stringContent = reader.readString();
                case CT_INT -> numeric = (int) reader.readInt(4);
                case CT_DATE_TIME -> {
                    double oleDate = Double.longBitsToDouble(reader.readInt(8));
                    unixTime = Math.round((oleDate - OLE_UNIX_EPOCH_DAYS) * SECONDS_PER_DAY);

                    LocalDateTime ldt = LocalDateTime.ofEpochSecond(unixTime, 0, ZoneOffset.UTC);
                    numeric = ldt.atZone(SOURCE_ZONE).toEpochSecond();
                }
                case CT_TWO_BYTE -> {
                    numeric = reader.readInt(2);
                    if (numeric == 0xFFFFL) {
                        numeric = 1;
                    }
                }
            }
        }
    }
}
