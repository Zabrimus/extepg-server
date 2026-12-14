package extepg.svdrp;

import io.quarkus.logging.Log;
import jakarta.enterprise.context.Dependent;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SVDRP-Client für eine Verbindung. Nicht thread-safe: jede Bean-Injection bekommt eine eigene Instanz (@Dependent).
 * Mit try-with-resources verwenden, damit der Socket in jedem Fall geschlossen wird.
 */
@Dependent
public class SvdrpClient implements AutoCloseable {

    static final Pattern greetingPattern = Pattern.compile(".*?(\\d+\\.\\d+\\.\\d+);.*?;(.*?)$");

    private Socket socket;
    private String version;

    private int readTimeout = 10_000;
    private int connectTimeout = 2_000;

    private BufferedWriter output;
    private BufferedReader input;

    public SvdrpClient() {
    }

    public String getVersion() {
        return version;
    }

    public void setTimeout(int readTimeout, int connectTimeout) {
        this.readTimeout = readTimeout;
        this.connectTimeout = connectTimeout;
    }

    public String connect(String host, int port) {
        Log.debugf("connect to %s:%s", host, port);

        try {
            // connect to VDR
            socket = new Socket();
            InetSocketAddress sa = new InetSocketAddress(host, port);

            socket.connect(sa, connectTimeout);
            socket.setSoTimeout(readTimeout);

            output = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), 8192);
            input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8), 8192);

            // read greeting
            SvdrpResponse response = readResponse();

            if (response.code() != 220) {
                throw new RuntimeException("Code != 220");
            }

            String greet = response.data().getFirst();
            Matcher matcher = greetingPattern.matcher(greet);
            if (!matcher.matches()) {
                throw new RuntimeException("Greeting error? " + greet);
            }

            // check encoding
            String encoding = matcher.group(2).trim();
            if (!"UTF-8".equalsIgnoreCase(encoding)) {
                // re-init input/output
                output = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), encoding), 8192);
                input = new BufferedReader(new InputStreamReader(socket.getInputStream(), encoding), 8192);
            }

            version = matcher.group(1);

            return matcher.group(1);
        } catch (Exception e) {
            // Socket bei fehlgeschlagener Begrüßung nicht offen lassen
            closeQuietly();
            throw new RuntimeException("connection failed: " + host + ":" + port, e);
        }
    }

    public SvdrpResponse disconnect() {
        if (socket == null) {
            throw new RuntimeException("Not connected");
        }

        try {
            return send("QUIT");
        } finally {
            closeQuietly();
        }
    }

    @Override
    public void close() {
        if (socket != null && !socket.isClosed()) {
            try {
                disconnect();
            } catch (RuntimeException e) {
                // Verbindung ist bereits geschlossen
            }
        }
    }

    private void closeQuietly() {
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException exc) {
            // ignore
        } finally {
            socket = null;
            input = null;
            output = null;
        }
    }

    public SvdrpResponse send(String command) {
        if (output == null) {
            throw new IllegalStateException("Not connected");
        }

        try {
            output.write(command.replace("\n", "|"));
            output.write("\n");
            output.flush();

            return readResponse();
        } catch (IOException e) {
            closeQuietly();
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    private SvdrpResponse readResponse() throws IOException {
        boolean reading = true;
        int code = 0;
        String line;
        List<String> response = new ArrayList<>();

        while (reading && (line = input.readLine()) != null) {
            if (line.length() < 3 || !line.substring(0, 3).chars().allMatch(Character::isDigit)) {
                throw new IOException("Invalid SVDRP response line: " + line);
            }

            reading = line.length() > 3 && line.charAt(3) == '-';

            if (code == 0) {
                code = Integer.parseInt(line.substring(0, 3));
            }

            // extract data
            response.add(line.length() > 4 ? line.substring(4) : "");
        }

        if (reading) {
            throw new EOFException("SVDRP connection closed before the response was complete");
        }

        return new SvdrpResponse(code, response);
    }

}
