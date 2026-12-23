package org.telegram.messenger.mod;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

public class PasswordHashTest {

    private static final byte[] SALT = PasswordHash.unhex("00112233445566778899AABBCCDDEEFF");

    @Test
    public void pbkdf2MatchesRfcVector() {
        // RFC 7914 section 11: PBKDF2-HMAC-SHA256("passwd", "salt", 1), first 32 bytes
        byte[] key = PasswordHash.pbkdf2("passwd", "salt".getBytes(StandardCharsets.UTF_8), 1);
        assertEquals("55AC046E56E3089FEC1691C22544B605F94185216DDE0465E68B9D57C20DACBC", PasswordHash.hex(key));
    }

    @Test
    public void newHashAcceptsOnlyItsPassword() {
        String stored = PasswordHash.hash("1234", SALT);
        assertTrue(PasswordHash.isCurrent(stored));
        assertTrue(PasswordHash.matches(stored, "1234", SALT));
        assertFalse(PasswordHash.matches(stored, "1235", SALT));
        assertFalse(PasswordHash.matches(stored, "", SALT));
        assertFalse(PasswordHash.matches(stored, "1234", PasswordHash.unhex("FF112233445566778899AABBCCDDEEFF")));
    }

    @Test
    public void oldHashStillOpensAndIsMarkedForUpgrade() {
        String old = PasswordHash.legacy("4321", SALT);
        assertFalse(PasswordHash.isCurrent(old));
        assertTrue(PasswordHash.matches(old, "4321", SALT));
        assertFalse(PasswordHash.matches(old, "4322", SALT));
    }
}
