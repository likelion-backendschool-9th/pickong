package com.pickong.common.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 지도 화면 범위 (#300, place · feed 공용) */
class BoundingBoxTest {

    @Test
    @DisplayName("\"서,남,동,북\"을 읽고 앞뒤 공백은 무시")
    void parse() {
        assertThat(BoundingBox.parse(" 127.0, 37.5 ,127.1,37.6")).isEqualTo(new BoundingBox(127.0, 37.5, 127.1, 37.6));
    }

    @Test
    @DisplayName("값이 넷이 아니거나 · 숫자가 아니거나 · NaN · 서 > 동 · 남 > 북 · 좌표 범위 밖이면 IllegalArgumentException")
    void invalid() {
        for (String bad : new String[] {"127.0,37.5,127.1", "a,b,c,d", "NaN,37.5,127.1,37.6", "127.1,37.5,127.0,37.6",
                "127.0,37.6,127.1,37.5", "127.0,-91,127.1,37.6", "-181,37.5,127.1,37.6"}) {
            assertThatThrownBy(() -> BoundingBox.parse(bad)).as(bad).isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> BoundingBox.parse(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("한 변이 16km를 넘으면 너무 큼 (place의 MapBoundsPolicy와 같은 기준)")
    void tooLarge() {
        assertThat(new BoundingBox(127.02, 37.49, 127.04, 37.51).isTooLarge()).isFalse();
        assertThat(new BoundingBox(127.0, 37.4, 127.05, 37.55).isTooLarge()).isTrue();
        assertThat(new BoundingBox(126.8, 37.5, 127.0, 37.51).isTooLarge()).isTrue();
    }
}
