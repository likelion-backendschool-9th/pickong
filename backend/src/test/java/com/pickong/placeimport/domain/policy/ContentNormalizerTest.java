package com.pickong.placeimport.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ContentNormalizerTest {

    @Test
    @DisplayName("보이지 않는 문자 · 겹친 공백을 줄이고 빈 줄은 하나만 남김, 제목을 앞에 붙임")
    void cleans() {
        String body = "  성수동​  카페 온유 다녀왔어요 \r\n\r\n\r\n\t근처 소품샵 모모  \n";
        assertThat(ContentNormalizer.normalize("성수 나들이", body, 1000))
                .isEqualTo("성수 나들이\n\n성수동 카페 온유 다녀왔어요\n\n근처 소품샵 모모");
    }

    @Test
    @DisplayName("본문이 제목으로 시작하면 제목을 다시 붙이지 않음")
    void titleAlreadyInBody() {
        assertThat(ContentNormalizer.normalize("성수 나들이", "성수 나들이\n본문", 1000)).isEqualTo("성수 나들이\n본문");
        assertThat(ContentNormalizer.normalize(null, "본문", 1000)).isEqualTo("본문");
    }

    @Test
    @DisplayName("길이 상한까지만 남기고, 두 칸짜리 문자를 반으로 자르지 않음")
    void cuts() {
        assertThat(ContentNormalizer.normalize(null, "가나다라마바사", 3)).isEqualTo("가나다");
        assertThat(ContentNormalizer.normalize(null, "가😀나", 2)).isEqualTo("가");
    }

    @Test
    @DisplayName("공백 · 부호를 빼고 10자보다 짧으면 본문이 없는 것으로 봄")
    void meaningful() {
        assertThat(ContentNormalizer.isMeaningful("로그인 해 주세요!")).isFalse();
        assertThat(ContentNormalizer.isMeaningful("성수동 카페 온유에 다녀왔어요")).isTrue();
        assertThat(ContentNormalizer.isMeaningful(null)).isFalse();
    }
}
