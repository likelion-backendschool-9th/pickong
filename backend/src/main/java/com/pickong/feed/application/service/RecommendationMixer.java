package com.pickong.feed.application.service;

import java.util.ArrayList;
import java.util.List;

/**
 * 추천 탭의 취향 줄기와 탐색 줄기를 한 페이지로 섞음 (#602)
 * 한 페이지를 취향 : 탐색 = 3 : 2(취향 탐색 취향 탐색 취향 순서를 반복)로 채우고, 한쪽이 모자라면 다른 쪽으로 채움
 * 점수로 정렬하지 않고 줄기마다 최신순을 지켜서, 줄기별 cursor만으로 다음 페이지가 중복 · 누락 없이 이어짐
 * 한 줄기를 앞에서부터만 쓰므로 "몇 개 썼는지"가 곧 cursor가 넘어갈 위치임
 */
final class RecommendationMixer {

    /** 취향 줄기가 차지하는 칸: 5칸마다 0 · 2 · 4번째가 취향, 1 · 3번째가 탐색 (6 : 4) */
    private static final int PATTERN = 5;

    private RecommendationMixer() {
    }

    /**
     * @param taste   취향 줄기 후보 (최신순)
     * @param explore 탐색 줄기 후보 (최신순)
     * @param limit   한 페이지 크기
     * @return 섞은 게시물 id와 줄기별로 쓴 개수
     */
    static Mixed mix(List<Long> taste, List<Long> explore, int limit) {
        List<Long> ids = new ArrayList<>(limit);
        int t = 0;
        int e = 0;
        for (int slot = 0; slot < limit; slot++) {
            boolean wantTaste = slot % PATTERN % 2 == 0;
            boolean hasTaste = t < taste.size();
            boolean hasExplore = e < explore.size();
            if (!hasTaste && !hasExplore) {
                break;
            }
            if (hasTaste && (wantTaste || !hasExplore)) {
                ids.add(taste.get(t++));
            } else {
                ids.add(explore.get(e++));
            }
        }
        return new Mixed(ids, t, e, t < taste.size() || e < explore.size());
    }

    /**
     * @param ids          섞은 게시물 id (페이지 순서)
     * @param tasteUsed    취향 줄기에서 쓴 개수
     * @param exploreUsed  탐색 줄기에서 쓴 개수
     * @param hasNext      쓰지 않은 후보가 남았는지 (후보를 limit+1개씩 받았다면 다음 페이지가 있다는 뜻)
     */
    record Mixed(List<Long> ids, int tasteUsed, int exploreUsed, boolean hasNext) {
    }
}
