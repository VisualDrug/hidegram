package org.telegram.messenger.mod;

import static org.junit.Assert.assertArrayEquals;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Edge cases for ExifStripper.copyJpegWithoutXmp (pure stream code, no Android needed). */
public class JpegXmpStripTest {

    private static final byte[] XMP = ascii("http://ns.adobe.com/xap/1.0/\0<x:xmpmeta GPS=\"1\"/>");

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    /** Small JPEG builder. */
    private static final class Jpeg {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();

        Jpeg soi() {
            return raw(0xFF, 0xD8);
        }

        Jpeg eoi() {
            return raw(0xFF, 0xD9);
        }

        Jpeg seg(int marker, byte[] body) {
            raw(0xFF, marker, (body.length + 2) >> 8, (body.length + 2) & 0xFF);
            out.write(body, 0, body.length);
            return this;
        }

        Jpeg raw(int... bytes) {
            for (int b : bytes) {
                out.write(b);
            }
            return this;
        }

        byte[] bytes() {
            return out.toByteArray();
        }
    }

    private static byte[] strip(byte[] input) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ExifStripper.copyJpegWithoutXmp(new ByteArrayInputStream(input), out);
        return out.toByteArray();
    }

    @Test
    public void cleanJpegIsCopiedByteForByte() throws Exception {
        byte[] jpeg = new Jpeg().soi().seg(0xE0, ascii("JFIF\0")).seg(0xDB, new byte[65])
                .seg(0xC0, new byte[15]).seg(0xC4, new byte[20]).seg(0xDA, new byte[10])
                .raw(0x01, 0x02, 0xFF, 0x00, 0x03).eoi().bytes();
        assertArrayEquals(jpeg, strip(jpeg));
    }

    @Test
    public void keepsRestartMarkersAndStuffedBytesInScan() throws Exception {
        byte[] jpeg = new Jpeg().soi().seg(0xDA, new byte[]{1})
                .raw(0x10, 0xFF, 0xD0, 0x20, 0xFF, 0x00, 0x30, 0xFF, 0xD7, 0x40).eoi().bytes();
        assertArrayEquals(jpeg, strip(jpeg));
    }

    @Test
    public void progressiveJpegWithSeveralScansAndXmpBetween() throws Exception {
        byte[] expected = new Jpeg().soi().seg(0xDA, new byte[]{1}).raw(0x11, 0x22)
                .seg(0xC4, new byte[]{9, 9}).seg(0xDA, new byte[]{2}).raw(0x33).eoi().bytes();
        byte[] input = new Jpeg().soi().seg(0xDA, new byte[]{1}).raw(0x11, 0x22)
                .seg(0xE1, XMP).seg(0xC4, new byte[]{9, 9}).seg(0xDA, new byte[]{2}).raw(0x33).eoi().bytes();
        assertArrayEquals(expected, strip(input));
    }

    @Test
    public void fillBytesBeforeMarkerAreCollapsed() throws Exception {
        byte[] input = new Jpeg().soi().raw(0xFF, 0xFF, 0xFF).raw(0xE0, 0x00, 0x04, 0x41, 0x42).eoi().bytes();
        byte[] expected = new Jpeg().soi().seg(0xE0, ascii("AB")).eoi().bytes();
        assertArrayEquals(expected, strip(input));
    }

    @Test
    public void onlyExactXmpIdentifiersAreDropped() throws Exception {
        // same text without the NUL terminator, or in APP2, is not an XMP packet: keep it
        byte[] jpeg = new Jpeg().soi()
                .seg(0xE1, ascii("http://ns.adobe.com/xap/1.0/x"))
                .seg(0xE2, XMP)
                .seg(0xE1, ascii("http://ns"))
                .eoi().bytes();
        assertArrayEquals(jpeg, strip(jpeg));
    }

    @Test
    public void dropsXmpBeforeFirstScanAndTrailerAfterEoi() throws Exception {
        byte[] expected = new Jpeg().soi().seg(0xE1, ascii("Exif\0\0x")).eoi().bytes();
        byte[] input = new Jpeg().soi().seg(0xE1, XMP).seg(0xE1, ascii("Exif\0\0x")).eoi()
                .raw(0xFF, 0xD8, 0xFF, 0xE1, 0x00, 0x04, 0x47, 0x50).bytes(); // embedded second JPEG
        assertArrayEquals(expected, strip(input));
    }

    @Test(expected = IOException.class)
    public void missingEoiFails() throws Exception {
        strip(new Jpeg().soi().seg(0xDA, new byte[]{1}).raw(0x11, 0x22).bytes());
    }

    @Test(expected = IOException.class)
    public void truncatedSegmentFails() throws Exception {
        strip(new Jpeg().soi().raw(0xFF, 0xE1, 0x01, 0x00, 0x41).bytes());
    }

    @Test(expected = IOException.class)
    public void segmentLengthBelowTwoFails() throws Exception {
        strip(new Jpeg().soi().raw(0xFF, 0xE0, 0x00, 0x01).eoi().bytes());
    }

    @Test(expected = IOException.class)
    public void garbageBetweenHeaderSegmentsFails() throws Exception {
        strip(new Jpeg().soi().raw(0x42).eoi().bytes());
    }

    @Test(expected = IOException.class)
    public void emptyInputFails() throws Exception {
        strip(new byte[0]);
    }
}
