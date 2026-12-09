package com.pickong.user.application.dto;

import java.util.List;

/**
 * 관심사 목록의 묶음 하나(#595). 화면은 이 순서와 개수 규칙대로 그림
 *
 * @param group 묶음 코드 (PLACE · MOOD · COMPANION · COURSE_STYLE)
 * @param min   최소 개수
 * @param max   최대 개수
 * @param items 묶음에 속한 태그 (enum 선언 순서)
 */
public record InterestCatalogGroup(String group, int min, int max, List<Item> items) {

    /**
     * @param code     저장 · 요청에 쓰는 코드
     * @param label    화면 이름
     * @param category 짝이 되는 장소 카테고리 (PLACE 묶음만, 나머지는 null)
     */
    public record Item(String code, String label, String category) {
    }
}
