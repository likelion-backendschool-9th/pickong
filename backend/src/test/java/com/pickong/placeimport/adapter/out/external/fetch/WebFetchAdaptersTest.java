package com.pickong.placeimport.adapter.out.external.fetch;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.placeimport.application.dto.FetchedContent;
import com.pickong.placeimport.domain.vo.ImportSource;
import com.pickong.placeimport.domain.vo.NormalizedUrl;
import com.pickong.placeimport.domain.vo.SourcePlatform;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** HTML에서 본문 뽑기와 플랫폼 분기. 네트워크 대신 주소별 HTML을 돌려주는 클라이언트를 씁니다. */
class WebFetchAdaptersTest {

    private static final String NAVER_POST_VIEW = "https://blog.naver.com/PostView.naver?blogId=foodie_01&logNo=1234";

    private static final String NAVER_HTML = """
            <html><head><meta property="og:title" content="성수 카페 투어"></head><body>
              <div class="blog-menu">메뉴 프롤로그 블로그</div>
              <div class="se-main-container">
                <div class="se-module-text"><p>주말에 <b>카페 온유</b>에 다녀왔어요.</p><p>주소: 서울 성동구 연무장길 12</p></div>
                <div class="se-module-text"><p>근처 소품샵 모모도 좋아요.</p></div>
                <script>tracking()</script>
              </div>
            </body></html>
            """;

    private final FakeHttp http = new FakeHttp(Map.of(NAVER_POST_VIEW, NAVER_HTML));
    private final RoutingWebContentFetchAdapter adapter = new RoutingWebContentFetchAdapter(
            http, new GenericWebFetchAdapter(), new NaverBlogFetchAdapter(http));

    @Test
    @DisplayName("네이버 블로그: 본문 주소(PostView)를 읽어 에디터 영역의 글만 줄 단위로")
    void naverBlog() {
        FetchedContent content = adapter.fetch(ImportSource.url("https://m.blog.naver.com/foodie_01/1234",
                new NormalizedUrl("https://blog.naver.com/foodie_01/1234", SourcePlatform.NAVER_BLOG)));

        assertThat(http.requested).containsExactly(NAVER_POST_VIEW);
        assertThat(content.title()).isEqualTo("성수 카페 투어");
        assertThat(content.text())
                .contains("주말에 카페 온유에 다녀왔어요.\n주소: 서울 성동구 연무장길 12\n")
                .contains("근처 소품샵 모모도 좋아요.")
                .doesNotContain("메뉴 프롤로그", "tracking");
        assertThat(content.finalUrl()).isEqualTo("https://blog.naver.com/foodie_01/1234");
    }

    @Test
    @DisplayName("일반 웹페이지: 본문 영역(article)만, 머리말 · 메뉴 · 꼬리말은 빼고 title을 제목으로")
    void generic() {
        String body = "망원동 국수집 소개입니다. ".repeat(20);
        http.pages.put("https://example.com/post", """
                <html><head><title>망원 맛집</title></head><body>
                  <header>사이트 이름</header><nav>홈 | 글 목록</nav>
                  <article><h1>망원 맛집</h1><p>%s</p><ul><li>국수집 A</li><li>국수집 B</li></ul></article>
                  <footer>copyright</footer>
                </body></html>
                """.formatted(body));

        FetchedContent content = adapter.fetch(url("https://example.com/post"));

        assertThat(content.title()).isEqualTo("망원 맛집");
        assertThat(content.text()).contains("국수집 A\n국수집 B").doesNotContain("사이트 이름", "글 목록", "copyright");
    }

    @Test
    @DisplayName("일반 링크가 이동 끝에 네이버 블로그 글이면(naver.me 짧은 주소) 네이버 방식으로 다시 읽음")
    void shortLinkToNaverBlog() {
        http.redirects.put("https://naver.me/abc", "https://blog.naver.com/foodie_01/1234");
        http.pages.put("https://blog.naver.com/foodie_01/1234", "<html><body><iframe id=\"mainFrame\"></iframe></body></html>");

        FetchedContent content = adapter.fetch(url("https://naver.me/abc"));

        assertThat(http.requested).containsExactly("https://naver.me/abc", NAVER_POST_VIEW);
        assertThat(content.text()).contains("카페 온유");
    }

    private static ImportSource url(String url) {
        return ImportSource.url(url, new NormalizedUrl(url, SourcePlatform.WEB));
    }

    /** 주소별 HTML을 돌려주는 클라이언트. redirects에 있으면 이동한 주소의 페이지를 돌려줍니다. */
    private static final class FakeHttp extends SafeHttpClient {

        final Map<String, String> pages;
        final Map<String, String> redirects = new java.util.HashMap<>();
        final List<String> requested = new ArrayList<>();

        FakeHttp(Map<String, String> pages) {
            super(new WebFetchProperties(null, null, null, null, null, null), host -> new java.net.InetAddress[0]);
            this.pages = new java.util.HashMap<>(pages);
        }

        @Override
        public Response get(String url) {
            requested.add(url);
            String landed = redirects.getOrDefault(url, url);
            String html = pages.get(landed);
            if (html == null) {
                throw new AssertionError("예상하지 못한 요청: " + url);
            }
            return new Response(URI.create(landed), StandardCharsets.UTF_8, html.getBytes(StandardCharsets.UTF_8));
        }
    }
}
