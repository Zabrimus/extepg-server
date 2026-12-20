package extepg.jobs;

import extepg.common.ShutdownState;
import extepg.i18n.LocalizedException;
import io.agroal.api.AgroalDataSource;
import io.quarkus.logging.Log;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.vertx.core.eventbus.EventBus;
import io.vertx.core.eventbus.MessageConsumer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HexFormat;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Weckt VDRs per Wake-on-LAN, wenn für sie neue Timer angelegt wurden (in der GUI oder von einem Suchtimer).
 * <p>
 * Ein schlafender VDR holt neue Timer erst ab, wenn er läuft. Deshalb bekommt jeder VDR mit MAC-Adresse (vdrs.mac,
 * vom Plugin mit hello gemeldet) und noch nicht übertragenen Timern (status 'A') ein Magic Packet. Je VDR wird für
 * dieselben Timer nur einmal geweckt: erst ein neuer Timer (höhere timers.id als vdrs.wol_timer_id) löst das nächste
 * Paket aus. Einen laufenden VDR stört das Paket nicht. Jeder Versuch steht in vdrs.wol_attempt_at/wol_timers/wol_error.
 */
@ApplicationScoped
public class WakeOnLan {

    // nur VDRs, für die es einen neueren Timer gibt als beim letzten erfolgreichen Wecken
    private static final String PENDING_TIMERS = """
            select v.id, v.name, v.mac, max(t.id), count(*)
              from timers t
              join vdrs v on v.id = t.vdr_id
             where t.status = 'A'
               and v.mac is not null
             group by v.id
            having max(t.id) > coalesce(v.wol_timer_id, 0)
            """;
    private static final String SAVE_SUCCESS = """
            update vdrs set wol_attempt_at = ?, wol_timers = ?, wol_error = null, wol_timer_id = ? where id = ?
            """;
    // manuell aus der GUI: wol_timers = NULL kennzeichnet den Versuch, wol_timer_id bleibt unverändert
    private static final String SAVE_MANUAL = """
            update vdrs set wol_attempt_at = ?, wol_timers = null, wol_error = ? where id = ?
            """;
    private static final String SAVE_FAILURE = """
            update vdrs set wol_attempt_at = ?, wol_timers = ?, wol_error = ? where id = ?
            """;

    @Inject
    AgroalDataSource dataSource;

    @Inject
    EventBus bus;

    @ConfigProperty(name = "wol.enabled", defaultValue = "false")
    boolean enabled;

    @ConfigProperty(name = "wol.broadcast", defaultValue = "255.255.255.255")
    String broadcast;

    @ConfigProperty(name = "wol.port", defaultValue = "9")
    int port;

    private final ReentrantLock lock = new ReentrantLock();
    private MessageConsumer<String> consumer;

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Magic Packet: 6 x 0xFF, dann 16 x die MAC-Adresse
     *
     * @param mac aa:bb:cc:dd:ee:ff, wie in vdrs.mac gespeichert
     */
    static byte[] magicPacket(String mac) {
        byte[] address = HexFormat.ofDelimiter(":").parseHex(mac);
        if (address.length != 6) {
            throw new IllegalArgumentException("invalid MAC address " + mac);
        }
        byte[] packet = new byte[6 + 16 * 6];
        for (int i = 0; i < 6; i++) {
            packet[i] = (byte) 0xff;
        }
        for (int i = 0; i < 16; i++) {
            System.arraycopy(address, 0, packet, 6 + i * 6, 6);
        }
        return packet;
    }

    void startup(@Observes StartupEvent event) {
        if (!enabled) {
            Log.debug("Wake-on-LAN disabled (wol.enabled)");
            return;
        }
        Log.infof("Wake-on-LAN enabled, magic packets go to %s:%s", broadcast, port);
        // nur Änderungen aus GUI ("Edit") und Suchtimer ("SearchTimer"); "VDR" kommt vom VDR selbst, der läuft also
        consumer = bus.consumer("TimerUpdate", message -> {
            if (!"VDR".equals(message.body())) {
                Thread.ofVirtual().name("wol").start(this::wakeVdrsWithNewTimers);
            }
        });
    }

    void shutdown(@Observes ShutdownEvent event) {
        if (consumer != null) {
            consumer.unregister();
        }
    }

    void wakeVdrsWithNewTimers() {
        if (ShutdownState.isStopping()) {
            return;
        }
        // nacheinander: zwei schnelle Ereignisse sollen denselben VDR nicht zweimal wecken
        lock.lock();
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement(PENDING_TIMERS);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                int vdrId = rs.getInt(1);
                String name = rs.getString(2);
                String mac = rs.getString(3);
                int maxTimerId = rs.getInt(4);
                int count = rs.getInt(5);

                String error = send(mac);
                if (error == null) {
                    Log.infof("Wake-on-LAN: woke VDR %s (%s), %s new timer(s) pending", name, mac, count);
                } else {
                    // wol_timer_id bleibt: beim nächsten Timer-Ereignis wird es erneut versucht
                    Log.warnf("Wake-on-LAN for VDR %s (%s) failed: %s", name, mac, error);
                }
                saveAttempt(con, vdrId, count, maxTimerId, error);
            }
        } catch (SQLException e) {
            ShutdownState.logError("Wake-on-LAN: error reading pending timers", e);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Weckt den VDR sofort, unabhängig von neuen Timern und auch wenn das automatische Wecken (wol) ausgeschaltet ist.
     *
     * @return null wenn das Paket gesendet wurde, sonst die Fehlermeldung
     * @throws IllegalStateException wenn der VDR keine MAC-Adresse hat oder die DB nicht erreichbar ist
     */
    public String wakeNow(String vdrName) {
        lock.lock();
        try (Connection con = dataSource.getConnection();
             PreparedStatement ps = con.prepareStatement("select id, mac from vdrs where name = ?")) {

            ps.setString(1, vdrName);
            int vdrId;
            String mac;
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getString(2) == null) {
                    throw new IllegalStateException("VDR " + vdrName + " has no MAC address");
                }
                vdrId = rs.getInt(1);
                mac = rs.getString(2);
            }

            String error = send(mac);
            if (error == null) {
                Log.infof("Wake-on-LAN: woke VDR %s (%s) manually", vdrName, mac);
            } else {
                Log.warnf("Wake-on-LAN for VDR %s (%s) failed: %s", vdrName, mac, error);
            }
            try (PreparedStatement save = con.prepareStatement(SAVE_MANUAL)) {
                save.setLong(1, System.currentTimeMillis() / 1000L);
                save.setString(2, error);
                save.setInt(3, vdrId);
                save.executeUpdate();
            }
            return error;
        } catch (SQLException e) {
            throw new LocalizedException("error.data.read", e, e.getMessage());
        } finally {
            lock.unlock();
        }
    }

    private void saveAttempt(Connection con, int vdrId, int timers, int maxTimerId, String error) {
        try (PreparedStatement ps = con.prepareStatement(error == null ? SAVE_SUCCESS : SAVE_FAILURE)) {
            ps.setLong(1, System.currentTimeMillis() / 1000L);
            ps.setInt(2, timers);
            if (error == null) {
                ps.setInt(3, maxTimerId);
            } else {
                ps.setString(3, error);
            }
            ps.setInt(4, vdrId);
            ps.executeUpdate();
        } catch (SQLException e) {
            ShutdownState.logError("Wake-on-LAN: error saving the wake attempt", e);
        }
    }

    /** @return null wenn gesendet, sonst die Fehlermeldung */
    private String send(String mac) {
        try (DatagramSocket socket = new DatagramSocket()) {
            byte[] packet = magicPacket(mac);
            socket.setBroadcast(true);
            socket.send(new DatagramPacket(packet, packet.length, InetAddress.getByName(broadcast), port));
            return null;
        } catch (IOException | IllegalArgumentException e) {
            return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        }
    }
}
