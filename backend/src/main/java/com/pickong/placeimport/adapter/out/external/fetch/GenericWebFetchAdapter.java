package com.pickong.placeimport.adapter.out.external.fetch;

import com.pickong.placeimport.application.dto.FetchedContent;
import java.util.List;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

/** 일반 웹페이지: 본문 영역(article · main)이 있으면 그 안만, 없으면 body 전체를 읽습니다. */
@Component
class GenericWebFetchAdapter {

    /** 본문 영역 후보가 이보다 짧으면 잘못 고른 것으로 보고 body 전체를 읽습니다. */
    private static final int MIN_MAIN_LENGTH = 200;

    private static final List<String> MAIN_SELECTORS = List.of("article", "main", "[role=main]");

    FetchedContent read(SafeHttpClient.Response response) {
        Document doc = HtmlText.parse(response);
        return new FetchedContent(HtmlText.title(doc), HtmlText.text(mainContent(doc)), response.uri().toString());
    }

    private static Element mainContent(Document doc) {
        for (String selector : MAIN_SELECTORS) {
            Element candidate = doc.selectFirst(selector);
            if (candidate != null && candidate.text().length() >= MIN_MAIN_LENGTH) {
                return candidate;
            }
        }
        return doc.body() != null ? doc.body() : doc;
    }
}
