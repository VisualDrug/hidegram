package org.telegram.messenger.mod;

import androidx.exifinterface.media.ExifInterface;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;

import java.io.File;
import java.util.Locale;

/**
 * Removes location, device and time metadata from images and videos sent as files (tgmod).
 * Compressed photos are re-encoded by Telegram and carry no EXIF already.
 */
public final class ExifStripper {

    private static final String[] TAGS = {
            ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_PROCESSING_METHOD, ExifInterface.TAG_GPS_AREA_INFORMATION,
            ExifInterface.TAG_GPS_SPEED, ExifInterface.TAG_GPS_SPEED_REF,
            ExifInterface.TAG_GPS_IMG_DIRECTION, ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
            ExifInterface.TAG_GPS_DEST_BEARING, ExifInterface.TAG_GPS_DEST_BEARING_REF,
            ExifInterface.TAG_GPS_TRACK, ExifInterface.TAG_GPS_TRACK_REF,
            ExifInterface.TAG_GPS_SATELLITES, ExifInterface.TAG_GPS_MAP_DATUM,
            ExifInterface.TAG_GPS_DOP, ExifInterface.TAG_GPS_STATUS, ExifInterface.TAG_GPS_MEASURE_MODE,
            ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_SOFTWARE,
            ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT, ExifInterface.TAG_USER_COMMENT,
            ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_IMAGE_UNIQUE_ID,
            ExifInterface.TAG_CAMERA_OWNER_NAME, ExifInterface.TAG_BODY_SERIAL_NUMBER,
            ExifInterface.TAG_LENS_MAKE, ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_LENS_SERIAL_NUMBER,
            ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
            ExifInterface.TAG_MAKER_NOTE, ExifInterface.TAG_XMP,
    };

    private ExifStripper() {
    }

    private static final long KEEP_COPIES_MS = 24 * 60 * 60 * 1000L;

    /**
     * Returns a cleaned copy of an image, the same path for a file that is not an image,
     * or null when an image could not be cleaned: the caller must not send it then (fail closed).
     * JPEG/PNG/WebP keep their pixels, rotation and animation and lose the tags; other images
     * (HEIC, AVIF, DNG...) are re-encoded to JPEG, which carries no metadata at all.
     * Videos go through {@link #stripVideo}.
     */
    public static String strip(String path) {
        if (path == null || !ModConfig.get(ModConfig.STRIP_EXIF)) {
            return path;
        }
        File src = new File(path);
        if (!src.exists()) {
            return path;
        }
        android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(path, bounds);
        String mime = bounds.outMimeType != null ? bounds.outMimeType.toLowerCase(Locale.ROOT) : null;
        if (mime == null) {
            // not something Android can read as an image: judge by name, an unreadable photo is not sent as is
            String lower = path.toLowerCase(Locale.ROOT);
            if (lower.matches(VIDEO_NAME) || !lower.matches(AUDIO_NAME) && startsLikeVideo(src)) {
                return stripVideo(path);
            }
            boolean looksLikeImage = lower.matches(".*\\.(jpe?g|png|webp|heic|heif|avif|dng|tiff?)$");
            return looksLikeImage ? null : path;
        }
        if (!mime.startsWith("image/") || mime.equals("image/gif")) {
            return path; // GIF has no EXIF
        }
        try {
            File dir = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), "tgmod_clean");
            deleteOldCopies(dir);
            File out = new File(dir, String.valueOf(System.nanoTime()));
            if (!out.mkdirs()) {
                return null;
            }
            if (mime.equals("image/jpeg")) {
                // ExifInterface keeps a separate XMP segment as it is (GPS can live there): drop XMP
                // segments and anything after the image end first, then clear the EXIF tags
                File copy = new File(out, src.getName());
                try (java.io.InputStream in = new java.io.FileInputStream(src);
                     java.io.OutputStream os = new java.io.BufferedOutputStream(new java.io.FileOutputStream(copy))) {
                    copyJpegWithoutXmp(in, os);
                }
                ExifInterface exif = new ExifInterface(copy.getAbsolutePath());
                for (String tag : TAGS) {
                    exif.setAttribute(tag, null);
                }
                exif.saveAttributes();
                return copy.getAbsolutePath();
            }
            boolean lossless = mime.equals("image/png") || mime.equals("image/webp");
            if (lossless) {
                File copy = new File(out, src.getName());
                try (java.io.InputStream in = new java.io.FileInputStream(src);
                     java.io.OutputStream os = new java.io.BufferedOutputStream(new java.io.FileOutputStream(copy))) {
                    if (mime.equals("image/png")) {
                        copyCleanPng(in, os);
                    } else {
                        copyCleanWebp(in, os);
                    }
                    return copy.getAbsolutePath();
                } catch (java.io.IOException e) {
                    FileLog.e(e); // damaged file that still decodes: re-encode it below
                    copy.delete();
                }
            }
            // Re-encoded files carry no metadata. PNG is lossless and keeps transparency.
            android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(path);
            if (bitmap == null) {
                return null;
            }
            String name = src.getName();
            int dot = name.lastIndexOf('.');
            File copy = new File(out, (dot > 0 ? name.substring(0, dot) : name) + (lossless ? ".png" : ".jpg"));
            try (java.io.FileOutputStream stream = new java.io.FileOutputStream(copy)) {
                if (!bitmap.compress(lossless ? android.graphics.Bitmap.CompressFormat.PNG : android.graphics.Bitmap.CompressFormat.JPEG, 95, stream)) {
                    return null;
                }
            } finally {
                bitmap.recycle();
            }
            return copy.getAbsolutePath();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static final String VIDEO_NAME = ".*\\.(mp4|m4v|mov|qt|3gp|3g2|f4v|webm|mkv|avi|wmv|asf|flv|mpe?g|mts|m2ts|vob|ogv)$";
    private static final String AUDIO_NAME = ".*\\.(m4a|m4b|m4r|aac|mka|weba)$";

    /** An MP4 or WebM/Matroska file under some other name. */
    private static boolean startsLikeVideo(File file) {
        try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(file))) {
            int first = in.readInt();
            return first == EBML || in.readInt() == 0x66747970; // "ftyp"
        } catch (java.io.IOException e) {
            return false;
        }
    }

    /**
     * Returns a copy of a video without its metadata: location, device, title, tags ("udta" and "meta" boxes of
     * MP4/MOV, tags, title and date of WebM/MKV). The same path when it has none, or null when the video could not
     * be cleaned or is of another type (AVI, WMV...): the caller must not send it then (fail closed).
     * The data is zeroed and marked as free space, which players skip, so nothing is re-encoded.
     */
    public static String stripVideo(String path) {
        if (path == null || !ModConfig.get(ModConfig.STRIP_EXIF)) {
            return path;
        }
        try {
            File src = new File(path);
            java.util.ArrayList<Long> boxes = new java.util.ArrayList<>();
            java.util.ArrayList<long[]> elements = new java.util.ArrayList<>();
            try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(src, "r")) {
                if (raf.readInt() == EBML) {
                    findWebmMetadata(raf, elements);
                } else {
                    findMetadataBoxes(raf, 0, raf.length(), 0, boxes);
                }
            }
            if (boxes.isEmpty() && elements.isEmpty()) {
                return path;
            }
            File dir = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), "tgmod_clean");
            deleteOldCopies(dir);
            File out = new File(dir, String.valueOf(System.nanoTime()));
            if (!out.mkdirs()) {
                return null;
            }
            File copy = new File(out, src.getName());
            if (!AndroidUtilities.copyFile(src, copy)) {
                return null;
            }
            try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(copy, "rw")) {
                for (long offset : boxes) {
                    blankBox(raf, offset);
                }
                for (long[] element : elements) {
                    blankWebmElement(raf, element);
                }
            }
            return copy.getAbsolutePath();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static void writeZeros(java.io.RandomAccessFile raf, long count) throws java.io.IOException {
        byte[] zeros = new byte[(int) Math.min(count, 64 * 1024)];
        while (count > 0) {
            int part = (int) Math.min(count, zeros.length);
            raf.write(zeros, 0, part);
            count -= part;
        }
    }

    /** Turns the MP4 box whose type field is at typeOffset into an empty "free" box of the same size. */
    static void blankBox(java.io.RandomAccessFile raf, long typeOffset) throws java.io.IOException {
        raf.seek(typeOffset - 4);
        long size = raf.readInt() & 0xFFFFFFFFL;
        raf.write(new byte[]{'f', 'r', 'e', 'e'});
        long header = 8;
        if (size == 1) {
            size = raf.readLong();
            header = 16;
        } else if (size == 0) {
            size = raf.length() - (typeOffset - 4);
        }
        writeZeros(raf, size - header);
    }

    private static final int EBML = 0x1A45DFA3;
    private static final long WEBM_SEGMENT = 0x18538067L;
    private static final long WEBM_CLUSTER = 0x1F43B675L;
    private static final long WEBM_INFO = 0x1549A966L;
    private static final long WEBM_TAGS = 0x1254C367L;
    private static final long WEBM_TITLE = 0x7BA9L;
    private static final long WEBM_DATE = 0x4461L;
    private static final long WEBM_CRC = 0xBFL; // of the parent element, wrong once a child is blanked
    private static final int WEBM_VOID = 0xEC;

    /** Collects {offset, id length, size length, data size} of the metadata elements of a WebM/Matroska file. */
    static void findWebmMetadata(java.io.RandomAccessFile raf, java.util.List<long[]> found) throws java.io.IOException {
        long end = raf.length();
        long pos = 0;
        boolean segment = false;
        while (pos < end) {
            raf.seek(pos);
            int first = raf.readUnsignedByte();
            int idLength = Integer.numberOfLeadingZeros(first) - 23;
            if (idLength > 4) {
                throw new java.io.IOException("bad WebM element id");
            }
            long id = first;
            for (int i = 1; i < idLength; i++) {
                id = id << 8 | raf.readUnsignedByte();
            }
            first = raf.readUnsignedByte();
            int sizeLength = Integer.numberOfLeadingZeros(first) - 23;
            if (sizeLength > 8) {
                throw new java.io.IOException("bad WebM element size");
            }
            long size = first & (0xFF >> sizeLength);
            for (int i = 1; i < sizeLength; i++) {
                size = size << 8 | raf.readUnsignedByte();
            }
            boolean unknownSize = size == (1L << 7 * sizeLength) - 1;
            long data = pos + idLength + sizeLength;
            if (id == WEBM_SEGMENT || id == WEBM_INFO || id == WEBM_CLUSTER && unknownSize) {
                segment |= id == WEBM_SEGMENT;
                pos = data; // look at the children
                continue;
            }
            boolean metadata = id == WEBM_TAGS || id == WEBM_TITLE || id == WEBM_DATE || id == WEBM_CRC;
            if (unknownSize || size > end - data) {
                if (metadata || unknownSize || !segment) {
                    throw new java.io.IOException("bad WebM structure");
                }
                break; // cut off in the middle of the media data
            }
            if (metadata) {
                found.add(new long[]{pos, idLength, sizeLength, size});
            }
            pos = data + size;
        }
        if (!segment) {
            throw new java.io.IOException("no WebM segment");
        }
    }

    /** Turns a WebM element into an empty Void element that takes the same space. */
    static void blankWebmElement(java.io.RandomAccessFile raf, long[] element) throws java.io.IOException {
        long total = element[1] + element[2] + element[3];
        int sizeLength = (int) Math.min(8, element[1] - 1 + element[2]);
        long size = total - 1 - sizeLength;
        raf.seek(element[0]);
        raf.write(WEBM_VOID);
        for (int i = sizeLength - 1; i >= 0; i--) {
            int b = (int) (size >> 8 * i) & 0xFF;
            raf.write(i == sizeLength - 1 ? b | 0x80 >> i : b);
        }
        writeZeros(raf, size);
    }

    private static final java.util.Set<String> PNG_CHUNKS = new java.util.HashSet<>(java.util.Arrays.asList(
            "IHDR", "PLTE", "IDAT", "IEND", "tRNS", "gAMA", "cHRM", "sRGB", "iCCP", "cICP", "mDCV", "cLLI", "sBIT",
            "bKGD", "hIST", "pHYs", "sPLT", "acTL", "fcTL", "fdAT"));
    private static final long PNG_SIGNATURE = 0x89504E470D0A1A0AL;
    private static final int MAX_EXIF = 1024 * 1024;

    /** Copies a PNG with only the chunks that draw it (animation too); of the EXIF only the rotation is left. */
    static void copyCleanPng(java.io.InputStream input, java.io.OutputStream output) throws java.io.IOException {
        java.io.DataInputStream in = new java.io.DataInputStream(new java.io.BufferedInputStream(input));
        java.io.DataOutputStream out = new java.io.DataOutputStream(output);
        if (in.readLong() != PNG_SIGNATURE) {
            throw new java.io.IOException("not a PNG");
        }
        out.writeLong(PNG_SIGNATURE);
        while (true) {
            int length = in.readInt();
            byte[] type = new byte[4];
            in.readFully(type);
            if (length < 0) {
                throw new java.io.IOException("bad PNG chunk length");
            }
            String name = new String(type, java.nio.charset.StandardCharsets.ISO_8859_1);
            if (PNG_CHUNKS.contains(name)) {
                out.writeInt(length);
                out.write(type);
                copyBytes(in, out, length + 4L); // data and CRC
                if (name.equals("IEND")) {
                    out.flush();
                    return; // anything after the end is dropped
                }
            } else if (name.equals("eXIf") && length <= MAX_EXIF) {
                byte[] exif = new byte[length];
                in.readFully(exif);
                in.readInt();
                int orientation = readOrientation(exif);
                if (orientation > 1) {
                    byte[] clean = orientationExif(orientation);
                    java.util.zip.CRC32 crc = new java.util.zip.CRC32();
                    crc.update(type);
                    crc.update(clean);
                    out.writeInt(clean.length);
                    out.write(type);
                    out.write(clean);
                    out.writeInt((int) crc.getValue());
                }
            } else {
                copyBytes(in, null, length + 4L);
            }
        }
    }

    private static final java.util.Set<String> WEBP_CHUNKS = new java.util.HashSet<>(java.util.Arrays.asList(
            "VP8 ", "VP8L", "VP8X", "ALPH", "ANIM", "ANMF", "ICCP"));

    /** Copies a WebP with only the chunks that draw it (animation too); of the EXIF only the rotation is left. */
    static void copyCleanWebp(java.io.InputStream input, java.io.OutputStream output) throws java.io.IOException {
        java.io.DataInputStream in = new java.io.DataInputStream(new java.io.BufferedInputStream(input));
        if (in.readInt() != 0x52494646) { // "RIFF"
            throw new java.io.IOException("not a WebP");
        }
        long left = (Integer.reverseBytes(in.readInt()) & 0xFFFFFFFFL) - 4;
        if (in.readInt() != 0x57454250) { // "WEBP"
            throw new java.io.IOException("not a WebP");
        }
        // the header needs the final size and flags, so the body is built first; an image file fits in memory
        java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
        java.io.DataOutputStream out = new java.io.DataOutputStream(body);
        int flags = -1; // position of the VP8X flags
        int orientation = 0;
        while (left >= 8) {
            byte[] type = new byte[4];
            in.readFully(type);
            int size = in.readInt();
            long length = Integer.reverseBytes(size) & 0xFFFFFFFFL;
            long padded = length + (length & 1);
            left -= 8 + padded;
            if (left < -1) { // some writers leave out the last padding byte
                throw new java.io.IOException("bad WebP chunk length");
            }
            String name = new String(type, java.nio.charset.StandardCharsets.ISO_8859_1);
            if (WEBP_CHUNKS.contains(name)) {
                out.write(type);
                out.writeInt(size);
                if (name.equals("VP8X")) {
                    flags = body.size();
                }
                copyBytes(in, out, length);
                if (padded != length) {
                    in.read();
                    out.write(0);
                }
            } else if (name.equals("EXIF") && length <= MAX_EXIF) {
                byte[] exif = new byte[(int) length];
                in.readFully(exif);
                if (padded != length) {
                    in.read();
                }
                orientation = readOrientation(exif);
            } else {
                copyBytes(in, null, left < 0 ? length : padded);
            }
        }
        boolean rotated = orientation > 1 && flags >= 0;
        if (rotated) {
            byte[] clean = orientationExif(orientation);
            out.write(new byte[]{'E', 'X', 'I', 'F'});
            out.writeInt(Integer.reverseBytes(clean.length));
            out.write(clean);
        }
        byte[] result = body.toByteArray();
        if (flags >= 0) {
            if (flags >= result.length) {
                throw new java.io.IOException("bad WebP header");
            }
            result[flags] &= ~(0x04 | 0x08); // XMP, EXIF
            if (rotated) {
                result[flags] |= 0x08;
            }
        }
        java.io.DataOutputStream file = new java.io.DataOutputStream(output);
        file.writeInt(0x52494646);
        file.writeInt(Integer.reverseBytes(result.length + 4));
        file.writeInt(0x57454250);
        file.write(result);
        file.flush();
    }

    /** Copies exactly count bytes, or skips them when out is null. */
    private static void copyBytes(java.io.DataInputStream in, java.io.OutputStream out, long count) throws java.io.IOException {
        byte[] buffer = new byte[(int) Math.min(count, 16 * 1024)];
        while (count > 0) {
            int part = (int) Math.min(count, buffer.length);
            in.readFully(buffer, 0, part);
            if (out != null) {
                out.write(buffer, 0, part);
            }
            count -= part;
        }
    }

    /** Orientation (1..8) from EXIF data, with or without the "Exif\0\0" prefix; 0 when there is none. */
    static int readOrientation(byte[] exif) {
        int base = exif.length > 6 && exif[0] == 'E' && exif[1] == 'x' ? 6 : 0;
        if (exif.length < base + 8) {
            return 0;
        }
        java.nio.ByteBuffer tiff = java.nio.ByteBuffer.wrap(exif, base, exif.length - base).slice();
        tiff.order(tiff.get(0) == 'I' ? java.nio.ByteOrder.LITTLE_ENDIAN : java.nio.ByteOrder.BIG_ENDIAN);
        long ifd = tiff.getInt(4) & 0xFFFFFFFFL;
        if (ifd + 2 > tiff.capacity()) {
            return 0;
        }
        int count = tiff.getShort((int) ifd) & 0xFFFF;
        for (int i = 0; i < count; i++) {
            long entry = ifd + 2 + 12L * i;
            if (entry + 12 > tiff.capacity()) {
                return 0;
            }
            if (tiff.getShort((int) entry) == 0x0112) {
                int value = tiff.getShort((int) entry + 8);
                return value >= 1 && value <= 8 ? value : 0;
            }
        }
        return 0;
    }

    /** EXIF data with the orientation tag and nothing else. */
    static byte[] orientationExif(int orientation) {
        return new byte[]{'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, 0, 0, 0, 0};
    }

    /** Walks MP4 boxes in [start, end) and collects the file offsets of the type field of udta/meta boxes. */
    static void findMetadataBoxes(java.io.RandomAccessFile raf, long start, long end, int depth, java.util.List<Long> typeOffsets) throws java.io.IOException {
        long pos = start;
        boolean moov = depth > 0;
        while (pos + 8 <= end) {
            raf.seek(pos);
            long size = raf.readInt() & 0xFFFFFFFFL;
            byte[] type = new byte[4];
            raf.readFully(type);
            long header = 8;
            if (size == 1) {
                size = raf.readLong();
                header = 16;
            } else if (size == 0) {
                size = end - pos;
            }
            if (size < header || pos + size > end) {
                break; // a vendor trailer or a cut off file
            }
            String t = new String(type, java.nio.charset.StandardCharsets.ISO_8859_1);
            if (t.equals("udta") || t.equals("meta")) {
                typeOffsets.add(pos + 4);
            } else if (depth < 2 && (t.equals("moov") || t.equals("trak"))) {
                findMetadataBoxes(raf, pos + header, pos + size, depth + 1, typeOffsets);
            }
            moov |= t.equals("moov");
            pos += size;
        }
        if (!moov) {
            throw new java.io.IOException("not an MP4 box structure");
        }
    }

    private static final byte[] XMP_ID = "http://ns.adobe.com/xap/1.0/\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final byte[] XMP_EXT_ID = "http://ns.adobe.com/xmp/extension/\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    /**
     * Copies a JPEG without its XMP segments (APP1 "http://ns.adobe.com/xap/1.0/" and extended XMP),
     * APP13 (Photoshop/IPTC: place, author, date) and comments, and without anything after the end-of-image marker (vendor trailers such as motion photos).
     */
    static void copyJpegWithoutXmp(java.io.InputStream input, java.io.OutputStream out) throws java.io.IOException {
        java.io.DataInputStream in = new java.io.DataInputStream(new java.io.BufferedInputStream(input));
        if (in.readUnsignedShort() != 0xFFD8) {
            throw new java.io.IOException("not a JPEG");
        }
        out.write(0xFF);
        out.write(0xD8);
        boolean inScan = false;
        while (true) {
            int b = in.read();
            if (b == -1) {
                throw new java.io.IOException("JPEG ends without EOI");
            }
            if (b != 0xFF) {
                if (!inScan) {
                    throw new java.io.IOException("bad JPEG marker");
                }
                out.write(b); // entropy-coded image data
                continue;
            }
            int marker = in.readUnsignedByte();
            while (marker == 0xFF) {
                marker = in.readUnsignedByte(); // fill bytes
            }
            if (inScan && (marker == 0x00 || marker >= 0xD0 && marker <= 0xD7)) {
                out.write(0xFF); // stuffed 0xFF or restart marker inside image data
                out.write(marker);
                continue;
            }
            if (marker == 0xD9) {
                out.write(0xFF);
                out.write(0xD9);
                return;
            }
            if (marker == 0x01 || marker >= 0xD0 && marker <= 0xD7) {
                out.write(0xFF);
                out.write(marker);
                continue;
            }
            int length = in.readUnsignedShort();
            if (length < 2) {
                throw new java.io.IOException("bad JPEG segment length");
            }
            byte[] segment = new byte[length - 2];
            in.readFully(segment);
            inScan = marker == 0xDA;
            if (marker == 0xED || marker == 0xFE) { // APP13, COM
                continue;
            }
            if (marker == 0xE1 && (startsWith(segment, XMP_ID) || startsWith(segment, XMP_EXT_ID))) {
                continue;
            }
            out.write(0xFF);
            out.write(marker);
            out.write(length >> 8);
            out.write(length & 0xFF);
            out.write(segment);
        }
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /** Copies only need to live until their upload is done: drop the ones older than a day. */
    private static void deleteOldCopies(File dir) {
        File[] old = dir.listFiles();
        if (old == null) {
            return;
        }
        long now = System.currentTimeMillis();
        for (File f : old) {
            if (now - f.lastModified() > KEEP_COPIES_MS) {
                CacheWiper.deleteRecursively(f);
            }
        }
    }
}
