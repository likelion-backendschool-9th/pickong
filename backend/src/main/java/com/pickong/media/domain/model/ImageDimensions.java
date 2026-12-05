package com.pickong.media.domain.model;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * 파일 앞부분만 보고 사진의 가로, 세로 픽셀 수를 읽습니다 (#182). 사진 전체를 디코딩하지 않습니다.
 * <p>
 * 파일 크기는 작은데 가로, 세로가 아주 큰 사진(픽셀 폭탄)은 보는 사람의 브라우저가 펼치다 멈출 수 있어서,
 * 게시물 사진 확인 때 이 값으로 한도를 넘는지 봅니다.
 * <ul>
 *   <li>PNG: IHDR 청크의 너비, 높이 (16~23바이트)</li>
 *   <li>WebP: VP8(손실), VP8L(무손실), VP8X(확장) 머리</li>
 *   <li>JPEG: 앞에서부터 마커를 따라가 SOF(프레임 시작)의 높이, 너비. 주어진 앞부분 안에 SOF가 없으면 읽지 못함</li>
 * </ul>
 */
public record ImageDimensions(int width, int height) {

    /** 게시물 사진 긴 변 한도(픽셀). 프론트는 긴 변을 1440px로 줄여 올리므로 정상 사진은 걸리지 않음 */
    public static final int MAX_EDGE = 4096;

    /** JPEG에서 SOF를 찾으려고 읽는 앞부분 크기. EXIF가 큰 사진도 보통 이 안에 SOF가 있음 */
    public static final int JPEG_HEAD_BYTES = 64 * 1024;

    /** 긴 변이 한도를 넘는지 */
    public boolean exceeds(int maxEdge) {
        return Math.max(width, height) > maxEdge;
    }

    /**
     * 파일 앞부분에서 가로, 세로를 읽습니다. 형식이 맞지 않거나, 앞부분 안에서 찾지 못하거나, 0 이하면 빈 값입니다.
     *
     * @param mime 확인된 파일 종류 (image/jpeg, image/png, image/webp)
     * @param head 파일 맨 앞부터 읽은 바이트
     */
    public static Optional<ImageDimensions> read(String mime, byte[] head) {
        if (mime == null || head == null) {
            return Optional.empty();
        }
        ImageDimensions found = switch (mime) {
            case "image/png" -> png(head);
            case "image/webp" -> webp(head);
            case "image/jpeg" -> jpeg(head);
            default -> null;
        };
        return found == null || found.width() < 1 || found.height() < 1 ? Optional.empty() : Optional.of(found);
    }

    private static ImageDimensions png(byte[] head) {
        if (head.length < 24 || !ascii(head, 12, "IHDR")) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(head);
        return new ImageDimensions(buffer.getInt(16), buffer.getInt(20));
    }

    private static ImageDimensions webp(byte[] head) {
        if (head.length < 30 || !ascii(head, 0, "RIFF") || !ascii(head, 8, "WEBP")) {
            return null;
        }
        String chunk = new String(head, 12, 4, StandardCharsets.US_ASCII);
        return switch (chunk) {
            // 손실: 프레임 태그 3바이트(20~22) → 시작 코드 9d 01 2a(23~25) → 너비, 높이 각 14비트(26~29, 리틀 엔디언)
            case "VP8 " -> (head[23] & 0xff) == 0x9d && (head[24] & 0xff) == 0x01 && (head[25] & 0xff) == 0x2a
                    ? new ImageDimensions(littleEndian16(head, 26) & 0x3fff, littleEndian16(head, 28) & 0x3fff)
                    : null;
            // 무손실: 서명 0x2f(20) → 너비-1 14비트, 높이-1 14비트 (21~24, 리틀 엔디언 비트 순서)
            case "VP8L" -> {
                if ((head[20] & 0xff) != 0x2f) {
                    yield null;
                }
                long bits = (head[21] & 0xffL) | (head[22] & 0xffL) << 8 | (head[23] & 0xffL) << 16 | (head[24] & 0xffL) << 24;
                yield new ImageDimensions((int) (bits & 0x3fff) + 1, (int) (bits >> 14 & 0x3fff) + 1);
            }
            // 확장: 캔버스 너비-1, 높이-1 각 24비트 (24~29, 리틀 엔디언)
            case "VP8X" -> new ImageDimensions(littleEndian24(head, 24) + 1, littleEndian24(head, 27) + 1);
            default -> null;
        };
    }

    /**
     * SOI(ff d8) 다음부터 마커 → 길이 → 내용 순서로 건너뛰며 SOF를 찾습니다.
     * SOF0~SOF15 중 DHT(c4), JPG(c8), DAC(cc)는 SOF가 아님. 이미지 데이터 시작(SOS, da)이나 끝(EOI, d9)을 만나면 멈춤
     */
    private static ImageDimensions jpeg(byte[] head) {
        if (head.length < 4 || (head[0] & 0xff) != 0xff || (head[1] & 0xff) != 0xd8) {
            return null;
        }
        int offset = 2;
        while (offset + 4 <= head.length) {
            if ((head[offset] & 0xff) != 0xff) {
                return null;
            }
            int marker = head[offset + 1] & 0xff;
            if (marker == 0xff) {
                // 채움 바이트: 다음 바이트부터 다시 마커로 읽음
                offset++;
                continue;
            }
            if (marker == 0x01 || (marker >= 0xd0 && marker <= 0xd7)) {
                // 길이가 없는 마커
                offset += 2;
                continue;
            }
            if (marker == 0xda || marker == 0xd9) {
                return null;
            }
            int length = bigEndian16(head, offset + 2);
            if (length < 2) {
                return null;
            }
            boolean sof = marker >= 0xc0 && marker <= 0xcf && marker != 0xc4 && marker != 0xc8 && marker != 0xcc;
            if (sof) {
                // 길이(2) → 정밀도(1) → 높이(2) → 너비(2)
                if (offset + 9 > head.length) {
                    return null;
                }
                return new ImageDimensions(bigEndian16(head, offset + 7), bigEndian16(head, offset + 5));
            }
            offset += 2 + length;
        }
        return null;
    }

    private static boolean ascii(byte[] bytes, int offset, String text) {
        return offset + text.length() <= bytes.length
                && text.equals(new String(bytes, offset, text.length(), StandardCharsets.US_ASCII));
    }

    private static int bigEndian16(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) << 8 | (bytes[offset + 1] & 0xff);
    }

    private static int littleEndian16(byte[] bytes, int offset) {
        return ByteBuffer.wrap(bytes, offset, 2).order(ByteOrder.LITTLE_ENDIAN).getShort() & 0xffff;
    }

    private static int littleEndian24(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) | (bytes[offset + 1] & 0xff) << 8 | (bytes[offset + 2] & 0xff) << 16;
    }
}
