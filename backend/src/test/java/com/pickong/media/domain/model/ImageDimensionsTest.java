package com.pickong.media.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.media.TestImages;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 파일 앞부분에서 가로, 세로 읽기 (#182) */
class ImageDimensionsTest {

    private static final HexFormat HEX = HexFormat.of();

    @Test
    @DisplayName("PNG: IHDR의 너비, 높이")
    void png() {
        assertThat(ImageDimensions.read("image/png", TestImages.png(128, 1440, 1080)))
                .contains(new ImageDimensions(1440, 1080));
    }

    @Test
    @DisplayName("JPEG: APP0 같은 앞 마커를 건너뛰고 SOF0의 높이, 너비")
    void jpegBaseline() {
        assertThat(ImageDimensions.read("image/jpeg", TestImages.jpeg(256, 1080, 1440)))
                .contains(new ImageDimensions(1080, 1440));
    }

    @Test
    @DisplayName("JPEG: 점진적(SOF2)도 읽고, DHT(c4)는 SOF로 보지 않음, 채움 바이트(ff ff)는 건너뜀")
    void jpegProgressiveAfterDhtAndFill() {
        byte[] bytes = HEX.parseHex("ffd8" + "ffc4000400ff" + "ffff" + "ffc2001108" + "02d00500" + "03012200021101031101" + "ffd9");

        assertThat(ImageDimensions.read("image/jpeg", bytes)).contains(new ImageDimensions(1280, 720));
    }

    @Test
    @DisplayName("JPEG: 읽은 앞부분 안에 SOF가 없거나, 이미지 데이터(SOS)가 먼저 나오면 빈 값")
    void jpegWithoutSof() {
        byte[] late = TestImages.jpegWithLateSof(800, 600);
        byte[] head = Arrays.copyOf(late, ImageDimensions.JPEG_HEAD_BYTES);
        byte[] sosFirst = HEX.parseHex("ffd8ffda000c0000000000000000000000ffd9");

        assertThat(ImageDimensions.read("image/jpeg", head)).isEmpty();
        assertThat(ImageDimensions.read("image/jpeg", late)).contains(new ImageDimensions(800, 600));
        assertThat(ImageDimensions.read("image/jpeg", sosFirst)).isEmpty();
    }

    @Test
    @DisplayName("WebP: 손실(VP8)은 14비트 너비, 높이")
    void webpLossy() {
        assertThat(ImageDimensions.read("image/webp", TestImages.webp(128, 1440, 960)))
                .contains(new ImageDimensions(1440, 960));
    }

    @Test
    @DisplayName("WebP: 무손실(VP8L)은 너비-1, 높이-1 각 14비트")
    void webpLossless() {
        byte[] bytes = riff("VP8L");
        bytes[20] = 0x2f;
        long bits = (1440 - 1) | (long) (960 - 1) << 14;
        ByteBuffer.wrap(bytes, 21, 4).order(ByteOrder.LITTLE_ENDIAN).putInt((int) bits);

        assertThat(ImageDimensions.read("image/webp", bytes)).contains(new ImageDimensions(1440, 960));
    }

    @Test
    @DisplayName("WebP: 확장(VP8X)은 캔버스 너비-1, 높이-1 각 24비트. 14비트를 넘는 큰 값도 읽음")
    void webpExtended() {
        byte[] bytes = riff("VP8X");
        put24(bytes, 24, 20000 - 1);
        put24(bytes, 27, 300 - 1);

        assertThat(ImageDimensions.read("image/webp", bytes)).contains(new ImageDimensions(20000, 300));
    }

    @Test
    @DisplayName("형식이 맞지 않거나, 너무 짧거나, 0이면 빈 값")
    void invalid() {
        assertThat(ImageDimensions.read("image/png", "<html></html>".getBytes(StandardCharsets.US_ASCII))).isEmpty();
        assertThat(ImageDimensions.read("image/webp", new byte[10])).isEmpty();
        assertThat(ImageDimensions.read("image/jpeg", new byte[] {(byte) 0xff})).isEmpty();
        assertThat(ImageDimensions.read("image/png", TestImages.png(128, 0, 100))).isEmpty();
        assertThat(ImageDimensions.read("image/gif", TestImages.png(128, 10, 10))).isEmpty();
        assertThat(ImageDimensions.read(null, new byte[64])).isEmpty();
    }

    @Test
    @DisplayName("긴 변이 한도를 넘는지: 4096은 통과, 4097은 넘음 (가로 · 세로 어느 쪽이든)")
    void exceeds() {
        assertThat(new ImageDimensions(4096, 4096).exceeds(ImageDimensions.MAX_EDGE)).isFalse();
        assertThat(new ImageDimensions(4097, 10).exceeds(ImageDimensions.MAX_EDGE)).isTrue();
        assertThat(new ImageDimensions(10, 4097).exceeds(ImageDimensions.MAX_EDGE)).isTrue();
    }

    private static byte[] riff(String chunk) {
        byte[] bytes = new byte[64];
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(bytes.length - 8)
                .put("WEBP".getBytes(StandardCharsets.US_ASCII)).put(chunk.getBytes(StandardCharsets.US_ASCII)).putInt(10);
        return bytes;
    }

    private static void put24(byte[] bytes, int offset, int value) {
        bytes[offset] = (byte) value;
        bytes[offset + 1] = (byte) (value >> 8);
        bytes[offset + 2] = (byte) (value >> 16);
    }
}
