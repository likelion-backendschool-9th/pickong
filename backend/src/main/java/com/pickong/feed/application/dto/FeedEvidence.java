package com.pickong.feed.application.dto;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 신고 접수 순간의 게시물 모습 (#362). 신고 스냅샷(글)과 사진 기록에 씁니다.
 * 신고 쪽이 feeds 테이블을 직접 읽지 않고 이걸 받아 가므로, 게시물 구조가 바뀌어도 피드만 고치면 됩니다.
 * 다른 모듈이 받아 가는 DTO라 feed 도메인 타입을 담지 않습니다 (blueprint 6.2).
 *
 * @param authorId 작성자 내부 id
 * @param content  게시물 본문. 본문 없이 한마디, 텍스트만 쓴 글(#308)이면 null
 * @param items    사진, 텍스트 항목 (게시물에 보이는 순서)
 */
public record FeedEvidence(long authorId, String content, List<Item> items) {

    /** 항목 종류 */
    public enum Kind {
        /** 사진 한 장 (+ 한마디) */
        PHOTO,
        /** 사진 자리에 보이는 글 */
        NOTE
    }

    /**
     * 항목 하나
     *
     * @param kind        사진 또는 텍스트
     * @param order       게시물 안에서 몇 번째 항목인지 (1부터)
     * @param text        사진이면 한마디(없으면 null), 텍스트면 내용
     * @param mediaFileId 사진 id. 텍스트면 null
     */
    public record Item(Kind kind, int order, String text, Long mediaFileId) {
    }

    public FeedEvidence {
        items = List.copyOf(items);
    }

    /** 사진 id만 항목 순서대로 (신고 쪽이 사진 기록에 저장) */
    public List<Long> mediaFileIds() {
        return items.stream().map(Item::mediaFileId).filter(Objects::nonNull).toList();
    }

    /**
     * 본문과 항목 글을 이어 붙인 전체 글 (신고 스냅샷 text용). 글이 하나도 없으면 빈 문자열
     * <pre>
     * 본문
     *
     * [사진 1] 한마디
     * [텍스트 2] 텍스트 내용
     * [사진 3]
     * </pre>
     * 한마디가 없는 사진도 줄을 남겨, 몇 번째 사진이 신고 대상이었는지 관리자가 사진 기록과 맞춰 볼 수 있게 합니다.
     */
    public String fullText() {
        List<String> lines = new ArrayList<>();
        for (Item item : items) {
            String label = item.kind() == Kind.PHOTO ? "[사진 " + item.order() + "]" : "[텍스트 " + item.order() + "]";
            lines.add(blank(item.text()) ? label : label + " " + item.text());
        }
        String itemText = String.join("\n", lines);
        if (blank(content)) {
            return itemText;
        }
        return itemText.isEmpty() ? content : content + "\n\n" + itemText;
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }
}
