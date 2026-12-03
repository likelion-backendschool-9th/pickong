package com.pickong.media;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/**
 * 테스트용 사진 바이트 (#182). 디코딩되는 진짜 사진은 아니고, 게시물 사진 확인이 읽는 머리(형식, 가로, 세로)와
 * 꼬리(끝 표시)만 맞춘 지정 크기의 바이트입니다. 크기가 너무 작아 머리 · 꼬리가 들어가지 않으면 0으로 채운 바이트입니다.
 */
public final class TestImages {

    private static final HexFormat HEX = HexFormat.of();

    private TestImages() {
    }

    /** 종류에 맞는 사진 바이트 (가로 800, 세로 600) */
    public static byte[] of(String mime, int size) {
        return of(mime, size, 800, 600);
    }

    public static byte[] of(String mime, int size, int width, int height) {
        return switch (mime) {
            case "image/jpeg" -> jpeg(size, width, height);
            case "image/png" -> png(size, width, height);
            case "image/webp" -> webp(size, width, height);
            default -> new byte[Math.max(size, 0)];
        };
    }

    /** SOI → APP0(JFIF) → SOF0(높이, 너비) → 0 채움 → EOI. 우리 프론트가 만든 JPEG처럼 SOF가 앞쪽에 있음 */
    public static byte[] jpeg(int size, int width, int height) {
        byte[] bytes = new byte[size];
        byte[] head = HEX.parseHex("ffd8ffe000104a46494600010100000100010000" + "ffc0001108"
                + String.format("%04x%04x", height, width) + "03012200021101031101");
        if (size < head.length + 2) {
            return bytes;
        }
        System.arraycopy(head, 0, bytes, 0, head.length);
        bytes[size - 2] = (byte) 0xff;
        bytes[size - 1] = (byte) 0xd9;
        return bytes;
    }

    /**
     * SOF가 앞 64KB 밖에 있는 JPEG. SOI 뒤에 최대 길이(65535)의 APP1(EXIF 자리)이 있어 SOF는 65539바이트부터 시작함.
     * 앞 64KB만 읽으면 가로, 세로를 찾지 못하는 경우
     */
    public static byte[] jpegWithLateSof(int width, int height) {
        byte[] sof = HEX.parseHex("ffc0001108" + String.format("%04x%04x", height, width) + "03012200021101031101");
        int sofAt = 2 + 2 + 0xffff;
        byte[] bytes = new byte[sofAt + sof.length + 2];
        System.arraycopy(HEX.parseHex("ffd8ffe1ffff"), 0, bytes, 0, 6);
        System.arraycopy(sof, 0, bytes, sofAt, sof.length);
        bytes[bytes.length - 2] = (byte) 0xff;
        bytes[bytes.length - 1] = (byte) 0xd9;
        return bytes;
    }

    /** PNG 서명 → IHDR(너비, 높이) → 0 채움 → IEND */
    public static byte[] png(int size, int width, int height) {
        byte[] bytes = new byte[size];
        if (size < 57) {
            return bytes;
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        buffer.put(HEX.parseHex("89504e470d0a1a0a0000000d49484452")).putInt(width).putInt(height);
        System.arraycopy(HEX.parseHex("0000000049454e44ae426082"), 0, bytes, size - 12, 12);
        return bytes;
    }

    /** RIFF 머리 → WEBP → VP8 청크(시작 코드, 14비트 너비, 높이). 크기는 짝수여야 RIFF 길이가 맞음 */
    public static byte[] webp(int size, int width, int height) {
        byte[] bytes = new byte[size];
        if (size < 30) {
            return bytes;
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(size - 8)
                .put("WEBP".getBytes(StandardCharsets.US_ASCII)).put("VP8 ".getBytes(StandardCharsets.US_ASCII))
                .putInt(size - 20 - (size - 20) % 2)
                .put(new byte[] {0, 0, 0}).put(HEX.parseHex("9d012a"))
                .putShort((short) width).putShort((short) height);
        return bytes;
    }
}
