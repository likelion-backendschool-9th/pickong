package com.pickong.media.domain.model;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/** Bounded container checks. Does not decode or validate the entire image. */
public final class ImageFileSignature {

    public static final int HEADER_BYTES = 32;
    public static final int TRAILER_BYTES = 12;
    private static final HexFormat HEX = HexFormat.of();

    private ImageFileSignature() {
    }

    public static boolean hasExpectedHeader(String mime, byte[] head, long size) {
        return switch (mime) {
            case "image/jpeg" -> size >= 8 && startsAt(head, 0, "ffd8ff")
                    && head.length >= 4 && head[3] != 0 && head[3] != (byte) 0xd9;
            case "image/png" -> size >= 57 && startsAt(head, 0, "89504e470d0a1a0a0000000d49484452")
                    && head.length >= 24 && ByteBuffer.wrap(head).getInt(16) > 0 && ByteBuffer.wrap(head).getInt(20) > 0;
            case "image/webp" -> webp(head, size);
            default -> false;
        };
    }

    public static boolean hasExpectedTrailer(String mime, byte[] tail) {
        return switch (mime) {
            case "image/jpeg" -> startsAt(tail, tail.length - 2, "ffd9");
            case "image/png" -> startsAt(tail, tail.length - TRAILER_BYTES, "0000000049454e44ae426082");
            default -> true;
        };
    }

    private static boolean webp(byte[] head, long size) {
        if (head.length < 20 || !asciiAt(head, 0, "RIFF") || !asciiAt(head, 8, "WEBP")
                || unsignedLittleEndian(head, 4) + 8 != size) {
            return false;
        }
        long chunk = unsignedLittleEndian(head, 16);
        if (20 + chunk + (chunk & 1) > size) {
            return false;
        }
        String type = new String(head, 12, 4, StandardCharsets.US_ASCII);
        return switch (type) {
            case "VP8 " -> chunk >= 10 && startsAt(head, 23, "9d012a");
            case "VP8L" -> chunk >= 5 && startsAt(head, 20, "2f");
            case "VP8X" -> chunk == 10 && size >= 38;
            default -> false;
        };
    }

    private static long unsignedLittleEndian(byte[] bytes, int offset) {
        return Integer.toUnsignedLong(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(offset));
    }

    private static boolean asciiAt(byte[] bytes, int offset, String text) {
        return text.equals(new String(bytes, offset, text.length(), StandardCharsets.US_ASCII));
    }

    private static boolean startsAt(byte[] bytes, int offset, String hex) {
        byte[] expected = HEX.parseHex(hex);
        return offset >= 0 && offset + expected.length <= bytes.length
                && java.util.Arrays.equals(bytes, offset, offset + expected.length, expected, 0, expected.length);
    }
}
