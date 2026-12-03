package com.pickong.placeimport.adapter.out.external.fetch;

import com.pickong.placeimport.application.dto.FetchedContent;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

/**
 * 네이버 블로그 글. 글 주소(blog.naver.com/{아이디}/{글 번호})는 본문을 iframe으로 불러오는 겉 틀만 주므로,
 * 본문이 들어 있는 주소(PostView.naver)를 바로 읽습니다. 본문은 스마트에디터 ONE(se-main-container), 없으면 예전 에디터 영역입니다.
 */
@Component
class NaverBlogFetchAdapter {

    private static final Pattern POST_URL = Pattern.compile("^https://blog\\.naver\\.com/([A-Za-z0-9_-]+)/(\\d+)$");

    private static final List<String> BODY_SELECTORS =
            List.of(".se-main-container", "#postViewArea", ".se_component_wrap", ".post-view");

    private final SafeHttpClient http;

    NaverBlogFetchAdapter(SafeHttpClient http) {
        this.http = http;
    }

    /** @param postUrl 대표 주소 https://blog.naver.com/{아이디}/{글 번호} (UrlNormalizer) */
    FetchedContent fetch(String postUrl) {
        Matcher m = POST_URL.matcher(postUrl);
        if (!m.matches()) {
            throw new IllegalArgumentException("네이버 블로그 대표 주소가 아닙니다: " + postUrl);
        }
        SafeHttpClient.Response response =
                http.get("https://blog.naver.com/PostView.naver?blogId=" + m.group(1) + "&logNo=" + m.group(2));
        Document doc = HtmlText.parse(response);
        Element body = BODY_SELECTORS.stream()
                .map(doc::selectFirst)
                .filter(element -> element != null)
                .findFirst()
                .orElse(null);
        return new FetchedContent(title(doc), body == null ? "" : HtmlText.text(body), postUrl);
    }

    private static String title(Document doc) {
        String title = HtmlText.title(doc);
        if (title != null) {
            return title;
        }
        Element editorTitle = doc.selectFirst(".se-title-text");
        return editorTitle == null ? null : editorTitle.text();
    }
}
