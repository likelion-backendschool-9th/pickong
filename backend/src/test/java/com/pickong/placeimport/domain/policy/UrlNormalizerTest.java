package com.pickong.placeimport.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.placeimport.domain.vo.NormalizedUrl;
import com.pickong.placeimport.domain.vo.SourcePlatform;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UrlNormalizerTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "https://blog.naver.com/foodie_01/224500174059",
            "https://blog.naver.com/foodie_01/224500174059/",
            "https://m.blog.naver.com/foodie_01/224500174059?fromRss=true&trackingCode=rss",
            "https://blog.naver.com/PostView.naver?blogId=foodie_01&logNo=224500174059&redirect=Dlog",
            "http://m.blog.naver.com/PostView.nhn?logNo=224500174059&blogId=foodie_01#comment",
    })
    @DisplayName("네이버 블로그 글은 PC · 모바일 · PostView 주소 모두 같은 대표 주소")
    void naverBlog(String raw) {
        assertThat(UrlNormalizer.normalize(raw)).contains(
                new NormalizedUrl("https://blog.naver.com/foodie_01/224500174059", SourcePlatform.NAVER_BLOG));
    }

    @Test
    @DisplayName("네이버 블로그라도 글이 아니면(블로그 홈) 일반 웹페이지")
    void naverBlogHome() {
        assertThat(UrlNormalizer.normalize("https://blog.naver.com/foodie_01"))
                .contains(new NormalizedUrl("https://blog.naver.com/foodie_01", SourcePlatform.WEB));
    }

    @Test
    @DisplayName("일반 웹페이지: 호스트 소문자, 기본 포트 · # 뒤 · 추적 파라미터 제거, 나머지 파라미터는 순서대로 남김")
    void web() {
        assertThat(UrlNormalizer.normalize("  HTTPS://Example.COM:443/a/b?utm_source=x&id=3&fbclid=y&page=2#top "))
                .contains(new NormalizedUrl("https://example.com/a/b?id=3&page=2", SourcePlatform.WEB));
        assertThat(UrlNormalizer.normalize("http://example.com:8080"))
                .contains(new NormalizedUrl("http://example.com:8080/", SourcePlatform.WEB));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "example.com", "ftp://example.com/a", "javascript:alert(1)",
            "https://user:pw@example.com/", "https:///path", "https://exa mple.com/"})
    @DisplayName("http(s)가 아니거나 호스트가 없거나 계정 정보가 있으면 받지 않음")
    void invalid(String raw) {
        assertThat(UrlNormalizer.normalize(raw)).isEmpty();
    }

    @Test
    @DisplayName("너무 긴 주소는 받지 않음")
    void tooLong() {
        assertThat(UrlNormalizer.normalize("https://example.com/" + "a".repeat(UrlNormalizer.MAX_URL_LENGTH))).isEmpty();
        assertThat(UrlNormalizer.normalize(null)).isEmpty();
    }
}
