package extepg.jobs;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WakeOnLanTest {

    @Test
    void magicPacketHasSyncStreamAndSixteenRepetitions() {
        byte[] packet = WakeOnLan.magicPacket("00:1a:2b:3c:4d:5e");
        assertEquals(102, packet.length);
        for (int i = 0; i < 6; i++) {
            assertEquals((byte) 0xff, packet[i]);
        }
        byte[] mac = {0x00, 0x1a, 0x2b, 0x3c, 0x4d, 0x5e};
        for (int r = 0; r < 16; r++) {
            for (int i = 0; i < 6; i++) {
                assertEquals(mac[i], packet[6 + r * 6 + i]);
            }
        }
    }

    @Test
    void magicPacketRejectsInvalidMac() {
        assertThrows(IllegalArgumentException.class, () -> WakeOnLan.magicPacket("00:1a:2b:3c:4d"));
        assertThrows(IllegalArgumentException.class, () -> WakeOnLan.magicPacket("zz:1a:2b:3c:4d:5e"));
    }
}
