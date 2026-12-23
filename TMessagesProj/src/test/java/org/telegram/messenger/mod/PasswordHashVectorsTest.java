package org.telegram.messenger.mod;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

/** Known-answer vectors (computed with Python hashlib) and edge cases for PasswordHash. */
public class PasswordHashVectorsTest {

    private static final byte[] SALT = PasswordHash.unhex("00112233445566778899AABBCCDDEEFF");

    @Test
    public void pbkdf2MatchesRfc7914ManyRounds() {
        // RFC 7914 section 11: PBKDF2-HMAC-SHA256("Password", "NaCl", 80000), first 32 bytes
        byte[] key = PasswordHash.pbkdf2("Password", "NaCl".getBytes(StandardCharsets.UTF_8), 80_000);
        assertEquals("4DDCD8F60B98BE21830CEE5EF22701F9641A4418D04C0414AEFF08876B34AB56", PasswordHash.hex(key));
    }

    @Test
    public void storedHashUsesSixtyThousandRoundsAndUtf8() {
        // hashlib.pbkdf2_hmac('sha256', 'пароль😀'.encode(), SALT, 60000, 32)
        String password = "пароль😀";
        assertEquals(60_000, PasswordHash.ITERATIONS);
        assertEquals("v2:E19C9BD81F4CB6BE06CDA4F7B003DACCB6DAC802A0013A087C082F66BAC309CD",
                PasswordHash.hash(password, SALT));
    }

    @Test
    public void legacyFormatIsSaltPasswordSaltSha256() {
        // hashlib.sha256(SALT + b'4321' + SALT)
        assertEquals("14C2B81731DCBEB523011AF57CFA0A96DE54D6FA37E1A482581A52B637A6D44A",
                PasswordHash.legacy("4321", SALT));
    }

    @Test
    public void nullAndEmptyNeverMatch() {
        String stored = PasswordHash.hash("1234", SALT);
        assertFalse(PasswordHash.matches(null, "1234", SALT));
        assertFalse(PasswordHash.matches(stored, null, SALT));
        assertFalse(PasswordHash.matches(stored, "", SALT));
        // a hash of the empty password must not open with the empty password either
        assertFalse(PasswordHash.matches(PasswordHash.legacy("", SALT), "", SALT));
    }

    @Test
    public void caseAndWhitespaceMatter() {
        String stored = PasswordHash.hash("Secret", SALT);
        assertTrue(PasswordHash.matches(stored, "Secret", SALT));
        assertFalse(PasswordHash.matches(stored, "secret", SALT));
        assertFalse(PasswordHash.matches(stored, "Secret ", SALT));
        assertFalse(PasswordHash.matches(stored, " Secret", SALT));
    }

    @Test
    public void legacyHashDoesNotPassAsCurrentWithV2Prefix() {
        // someone who prepends "v2:" to an old hash must not get a match on the old password
        String forged = "v2:" + PasswordHash.legacy("4321", SALT);
        assertTrue(PasswordHash.isCurrent(forged));
        assertFalse(PasswordHash.matches(forged, "4321", SALT));
    }

    @Test
    public void differentSaltsGiveDifferentHashes() {
        byte[] other = PasswordHash.unhex("FF112233445566778899AABBCCDDEEFF");
        assertNotEquals(PasswordHash.hash("1234", SALT), PasswordHash.hash("1234", other));
        assertNotEquals(PasswordHash.legacy("1234", SALT), PasswordHash.legacy("1234", other));
    }

    @Test
    public void hexRoundTrip() {
        byte[] all = new byte[256];
        for (int i = 0; i < all.length; i++) {
            all[i] = (byte) i;
        }
        String hex = PasswordHash.hex(all);
        assertEquals(512, hex.length());
        assertEquals(hex.toUpperCase(), hex);
        assertArrayEquals(all, PasswordHash.unhex(hex));
        assertArrayEquals(all, PasswordHash.unhex(hex.toLowerCase()));
    }
}
