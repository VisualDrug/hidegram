package org.telegram.messenger.mod;

import static org.junit.Assert.assertArrayEquals;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

public class ExifStripperTest {

    private static void segment(ByteArrayOutputStream out, int marker, byte[] body) {
        out.write(0xFF);
        out.write(marker);
        out.write((body.length + 2) >> 8);
        out.write((body.length + 2) & 0xFF);
        out.write(body, 0, body.length);
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    @Test
    public void dropsXmpAndTrailerKeepsImage() throws Exception {
        byte[] scan = {0x11, (byte) 0xFF, 0x00, 0x22, (byte) 0xFF, (byte) 0xD3, 0x33};

        ByteArrayOutputStream expected = new ByteArrayOutputStream();
        expected.write(0xFF);
        expected.write(0xD8);
        segment(expected, 0xE0, ascii("JFIF\0"));
        segment(expected, 0xE1, ascii("Exif\0\0data"));
        segment(expected, 0xDA, new byte[]{1, 2, 3});
        expected.write(scan, 0, scan.length);
        expected.write(0xFF);
        expected.write(0xD9);

        ByteArrayOutputStream input = new ByteArrayOutputStream();
        input.write(0xFF);
        input.write(0xD8);
        segment(input, 0xE0, ascii("JFIF\0"));
        segment(input, 0xE1, ascii("http://ns.adobe.com/xap/1.0/\0<x:xmpmeta GPSLatitude=\"52\"/>"));
        segment(input, 0xE1, ascii("Exif\0\0data"));
        segment(input, 0xE1, ascii("http://ns.adobe.com/xmp/extension/\0more"));
        segment(input, 0xDA, new byte[]{1, 2, 3});
        input.write(scan, 0, scan.length);
        input.write(0xFF);
        input.write(0xD9);
        byte[] trailer = ascii("MotionPhoto_Data GPS");
        input.write(trailer, 0, trailer.length);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ExifStripper.copyJpegWithoutXmp(new ByteArrayInputStream(input.toByteArray()), out);
        assertArrayEquals(expected.toByteArray(), out.toByteArray());
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsNonJpeg() throws Exception {
        ExifStripper.copyJpegWithoutXmp(new ByteArrayInputStream(ascii("PNG....")), new ByteArrayOutputStream());
    }

    private static byte[] box(String type, byte[]... children) throws java.io.IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (byte[] c : children) {
            body.write(c);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int size = body.size() + 8;
        out.write(new byte[]{(byte) (size >> 24), (byte) (size >> 16), (byte) (size >> 8), (byte) size});
        out.write(ascii(type));
        out.write(body.toByteArray());
        return out.toByteArray();
    }

    @Test
    public void findsVideoMetadataInMoovAndTracks() throws Exception {
        byte[] ftyp = box("ftyp", ascii("isom"));
        byte[] udta = box("udta", box("\u00a9xyz", ascii("+48.85+002.35/")));
        byte[] trakMeta = box("meta", ascii("x"));
        byte[] moov = box("moov", box("mvhd", ascii("m")), udta, box("trak", box("tkhd", ascii("t")), trakMeta));
        byte[] mdat = box("mdat", ascii("data"));
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        file.write(ftyp);
        file.write(moov);
        file.write(mdat);
        java.io.File f = java.io.File.createTempFile("video", ".mp4");
        f.deleteOnExit();
        java.nio.file.Files.write(f.toPath(), file.toByteArray());

        java.util.ArrayList<Long> offsets = new java.util.ArrayList<>();
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "r")) {
            ExifStripper.findMetadataBoxes(raf, 0, raf.length(), 0, offsets);
        }
        long moovStart = ftyp.length;
        long udtaType = moovStart + 8 + 8 + 1 + 4; // moov header, mvhd box (9 bytes), then udta size field
        long trakStart = moovStart + 8 + 9 + udta.length;
        long metaType = trakStart + 8 + 9 + 4;
        org.junit.Assert.assertEquals(java.util.Arrays.asList(udtaType, metaType), offsets);
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsNonMp4Video() throws Exception {
        java.io.File f = java.io.File.createTempFile("video", ".webm");
        f.deleteOnExit();
        java.nio.file.Files.write(f.toPath(), new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0, 0, 0, 0, 0, 0, 0, 0});
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "r")) {
            ExifStripper.findMetadataBoxes(raf, 0, raf.length(), 0, new java.util.ArrayList<>());
        }
    }

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            out.write(p, 0, p.length);
        }
        return out.toByteArray();
    }

    private static byte[] seg(int marker, byte[] body) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        segment(out, marker, body);
        return out.toByteArray();
    }

    @Test
    public void dropsPhotoshopSegmentAndComments() throws Exception {
        byte[] start = {(byte) 0xFF, (byte) 0xD8};
        byte[] jfif = seg(0xE0, ascii("JFIF\0"));
        byte[] scan1 = join(seg(0xDA, new byte[]{1, 2, 3}), new byte[]{0x11});
        byte[] scan2 = join(seg(0xDA, new byte[]{4}), new byte[]{0x22, (byte) 0xFF, (byte) 0xD9});
        byte[] input = join(start, jfif, seg(0xED, ascii("Photoshop 3.0\0" + "8BIM City: Paris")), seg(0xFE, ascii("shot at 48.85,2.35")),
                scan1, seg(0xFE, ascii("between scans")), scan2);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ExifStripper.copyJpegWithoutXmp(new ByteArrayInputStream(input), out);
        assertArrayEquals(join(start, jfif, scan1, scan2), out.toByteArray());
    }

    private static byte[] int32(int v) {
        return new byte[]{(byte) (v >> 24), (byte) (v >> 16), (byte) (v >> 8), (byte) v};
    }

    /** Little-endian EXIF: camera model and the orientation. */
    private static byte[] exif(int orientation) {
        return join(ascii("II"), new byte[]{42, 0, 8, 0, 0, 0, 2, 0,
                0x10, 0x01, 2, 0, 4, 0, 0, 0, 'C', 'A', 'M', 0,
                0x12, 0x01, 3, 0, 1, 0, 0, 0, (byte) orientation, 0, 0, 0,
                0, 0, 0, 0});
    }

    private static byte[] png(String type, byte[] data) {
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(ascii(type));
        crc.update(data);
        return join(int32(data.length), ascii(type), data, int32((int) crc.getValue()));
    }

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    @Test
    public void pngKeepsAnimationAndRotationOnly() throws Exception {
        byte[] header = join(PNG_SIGNATURE, png("IHDR", new byte[13]), png("acTL", new byte[8]));
        byte[] frames = join(png("fcTL", new byte[26]), png("IDAT", new byte[40000]), png("fcTL", new byte[26]), png("fdAT", new byte[20]));
        byte[] end = png("IEND", new byte[0]);
        byte[] input = join(header, png("eXIf", exif(6)), png("tEXt", ascii("Comment\0Paris")), png("iTXt", ascii("XML:com.adobe.xmp\0GPS")),
                png("zTXt", new byte[5]), png("tIME", new byte[7]), png("prVt", ascii("GPS")), frames, end, ascii("trailer GPS"));
        byte[] expected = join(header, png("eXIf", ExifStripper.orientationExif(6)), frames, end);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ExifStripper.copyCleanPng(new ByteArrayInputStream(input), out);
        assertArrayEquals(expected, out.toByteArray());
        org.junit.Assert.assertEquals(6, ExifStripper.readOrientation(ExifStripper.orientationExif(6)));
    }

    @Test(expected = java.io.IOException.class)
    public void cutOffPngFails() throws Exception {
        ExifStripper.copyCleanPng(new ByteArrayInputStream(join(PNG_SIGNATURE, png("IHDR", new byte[13]))), new ByteArrayOutputStream());
    }

    private static byte[] riff(String type, byte[] data) {
        return join(ascii(type), int32(Integer.reverseBytes(data.length)), data, new byte[data.length & 1]);
    }

    private static byte[] webp(byte[]... chunks) {
        byte[] body = join(chunks);
        return join(ascii("RIFF"), int32(Integer.reverseBytes(body.length + 4)), ascii("WEBP"), body);
    }

    private static byte[] vp8x(int flags) {
        return riff("VP8X", new byte[]{(byte) flags, 0, 0, 0, 1, 0, 0, 1, 0, 0});
    }

    private static byte[] cleanWebp(byte[] input) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ExifStripper.copyCleanWebp(new ByteArrayInputStream(input), out);
        return out.toByteArray();
    }

    @Test
    public void webpKeepsAnimationAndRotationOnly() throws Exception {
        byte[] drawing = join(riff("ANIM", new byte[6]), riff("ANMF", new byte[31]), riff("ANMF", new byte[30]));
        byte[] xmp = riff("XMP ", ascii("<x:xmpmeta GPS/>"));
        byte[] input = join(webp(vp8x(0x02 | 0x04 | 0x08 | 0x10), drawing, riff("EXIF", join(ascii("Exif\0\0"), exif(8))), xmp, riff("priv", ascii("GPS"))), ascii("trailer"));
        assertArrayEquals(webp(vp8x(0x02 | 0x08 | 0x10), drawing, riff("EXIF", ExifStripper.orientationExif(8))), cleanWebp(input));

        assertArrayEquals(webp(vp8x(0x02), drawing), cleanWebp(webp(vp8x(0x02 | 0x04 | 0x08), drawing, riff("EXIF", exif(1)), xmp)));
        byte[] simple = webp(riff("VP8 ", new byte[]{1, 2, 3}));
        assertArrayEquals(simple, cleanWebp(simple));
    }

    @Test(expected = java.io.IOException.class)
    public void cutOffWebpFails() throws Exception {
        cleanWebp(java.util.Arrays.copyOf(webp(vp8x(0), riff("VP8 ", new byte[50])), 60));
    }

    private static java.io.File file(byte[] data) throws Exception {
        java.io.File f = java.io.File.createTempFile("video", ".bin");
        f.deleteOnExit();
        java.nio.file.Files.write(f.toPath(), data);
        return f;
    }

    @Test
    public void blankedMp4BoxLeavesNoData() throws Exception {
        byte[] before = box("ftyp", ascii("isom"));
        byte[] udta = box("udta", ascii("+48.85+002.35/"));
        byte[] after = box("mdat", ascii("data"));
        java.io.File f = file(join(before, udta, after));
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "rw")) {
            ExifStripper.blankBox(raf, before.length + 4);
        }
        assertArrayEquals(join(before, box("free", new byte[14]), after), java.nio.file.Files.readAllBytes(f.toPath()));
    }

    @Test
    public void mp4WithTrailerIsStillReadable() throws Exception {
        java.util.ArrayList<Long> offsets = new java.util.ArrayList<>();
        java.io.File f = file(join(box("ftyp", ascii("isom")), box("moov", box("mvhd", ascii("m"))), ascii("vendor trailer")));
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "r")) {
            ExifStripper.findMetadataBoxes(raf, 0, raf.length(), 0, offsets);
        }
        org.junit.Assert.assertTrue(offsets.isEmpty());
    }

    private static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        }
        return out;
    }

    /** A WebM element with a two-byte size field. */
    private static byte[] ebml(String id, byte[]... children) {
        byte[] data = join(children);
        return join(hex(id), new byte[]{(byte) (0x40 | data.length >> 8), (byte) data.length}, data);
    }

    /** A Void element of this total length whose size field takes sizeLength bytes. */
    private static byte[] voided(int total, int sizeLength) {
        byte[] out = new byte[total];
        out[0] = (byte) 0xEC;
        out[1] = (byte) (0x80 >> sizeLength - 1);
        out[sizeLength] = (byte) (total - 1 - sizeLength);
        return out;
    }

    private static byte[] cleanWebm(byte[] input) throws Exception {
        java.io.File f = file(input);
        java.util.ArrayList<long[]> found = new java.util.ArrayList<>();
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "rw")) {
            ExifStripper.findWebmMetadata(raf, found);
            for (long[] e : found) {
                ExifStripper.blankWebmElement(raf, e);
            }
        }
        return java.nio.file.Files.readAllBytes(f.toPath());
    }

    @Test
    public void webmLosesTagsTitleAndDate() throws Exception {
        byte[] head = ebml("1A45DFA3", ebml("4282", ascii("webm")));
        byte[] scale = ebml("2AD7B1", new byte[]{1});
        byte[] tracks = ebml("1654AE6B", new byte[]{1, 2, 3});
        byte[] cluster = ebml("1F43B675", ebml("A3", new byte[200]));
        byte[] info = ebml("1549A966", scale, ebml("7BA9", ascii("Home")), ebml("4461", new byte[8]));
        byte[] tags = ebml("1254C367", ascii("LOCATION +48.85+002.35/"));
        assertArrayEquals(
                join(head, ebml("18538067", ebml("1549A966", scale, voided(8, 3), voided(12, 3)), tracks, cluster, voided(tags.length, 5))),
                cleanWebm(join(head, ebml("18538067", info, tracks, cluster, tags))));

        // a live recording: segment and clusters of unknown size, tags after them
        byte[] live = join(hex("1F43B67501FFFFFFFFFFFFFF"), ebml("E7", new byte[]{0}), ebml("A3", new byte[20]));
        byte[] start = join(head, hex("1853806701FFFFFFFFFFFFFF"), tracks, live, live);
        assertArrayEquals(join(start, voided(tags.length, 5)), cleanWebm(join(start, tags)));
        assertArrayEquals(start, cleanWebm(start));
    }

    @Test(expected = java.io.IOException.class)
    public void otherVideoTypesAreNotWebm() throws Exception {
        cleanWebm(join(ascii("RIFF"), new byte[4], ascii("AVI LIST"), new byte[40]));
    }
}
