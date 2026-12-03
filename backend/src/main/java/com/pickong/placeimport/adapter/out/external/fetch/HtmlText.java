package com.pickong.placeimport.adapter.out.external.fetch;

import com.pickong.placeimport.application.port.out.ImportStepException;
import com.pickong.placeimport.domain.vo.ImportFailure;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Set;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;

/** HTML에서 읽을 글자만 뽑습니다. 문단 · 줄바꿈은 줄로 남기고, 스크립트 · 메뉴 · 머리말 · 꼬리말은 뺍니다. */
final class HtmlText {

    private static final String NOT_CONTENT =
            "script, style, noscript, template, svg, iframe, form, nav, header, footer, aside, button, select";

    private static final Set<String> BLOCKS = Set.of(
            "p", "div", "br", "li", "ul", "ol", "h1", "h2", "h3", "h4", "h5", "h6", "tr", "table", "section",
            "article", "blockquote", "pre", "dd", "dt", "figcaption", "address");

    private HtmlText() {
    }

    static Document parse(SafeHttpClient.Response response) {
        try {
            return Jsoup.parse(new ByteArrayInputStream(response.body()),
                    response.charset() == null ? null : response.charset().name(), response.uri().toString());
        } catch (IOException e) {
            throw new ImportStepException(ImportFailure.SOURCE_NOT_SUPPORTED, "HTML을 읽지 못함", e);
        }
    }

    /** og:title, 없으면 title 태그. 둘 다 없으면 null */
    static String title(Document doc) {
        Element og = doc.selectFirst("meta[property=og:title]");
        String title = og != null ? og.attr("content") : doc.title();
        return title == null || title.isBlank() ? null : title.strip();
    }

    static String text(Element root) {
        Element copy = root.clone();
        copy.select(NOT_CONTENT).remove();
        StringBuilder text = new StringBuilder();
        NodeTraversor.traverse(new NodeVisitor() {
            @Override
            public void head(Node node, int depth) {
                if (node instanceof TextNode textNode) {
                    text.append(textNode.text());
                } else if (isBlock(node)) {
                    newLine(text);
                }
            }

            @Override
            public void tail(Node node, int depth) {
                if (isBlock(node)) {
                    newLine(text);
                }
            }
        }, copy);
        return text.toString();
    }

    private static boolean isBlock(Node node) {
        return node instanceof Element element && BLOCKS.contains(element.normalName());
    }

    private static void newLine(StringBuilder text) {
        if (!text.isEmpty() && text.charAt(text.length() - 1) != '\n') {
            text.append('\n');
        }
    }
}
