package com.pickong.user.domain.vo;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 관심사 태그 목록(#595). 목록은 서버가 정하고 DB에는 회원이 고른 코드(name())만 남김
 * category는 장소 카테고리와의 짝이라 PLACE 묶음만 값이 있음. 추천이 게시물 장소 카테고리와 비교할 때 씀
 * 코드는 DB에 저장되므로 이름을 바꾸면 안 됨. 화면 이름(label)은 바꿔도 됨
 */
public enum Interest {

    // 장소 취향 (PLACE)
    CAFE_TOUR(InterestGroup.PLACE, "카페 투어", "CAFE"),
    DESSERT_BAKERY(InterestGroup.PLACE, "디저트 · 베이커리", "CAFE"),
    RESTAURANT_TOUR(InterestGroup.PLACE, "맛집 탐방", "RESTAURANT"),
    DRINKS(InterestGroup.PLACE, "술 한잔", "RESTAURANT"),
    PHOTO_SPOT(InterestGroup.PLACE, "인생샷 명소", "PHOTO_SPOT"),
    SHOP(InterestGroup.PLACE, "소품샵 · 편집숍", "SHOP"),
    EXHIBITION_POPUP(InterestGroup.PLACE, "전시 · 팝업", "EXHIBITION"),
    STREET_WALK(InterestGroup.PLACE, "골목 산책", "STREET"),
    PARK_NATURE(InterestGroup.PLACE, "공원 · 자연", "PARK"),
    ATTRACTION(InterestGroup.PLACE, "여행 명소", "ATTRACTION"),

    // 분위기 (MOOD)
    QUIET_COZY(InterestGroup.MOOD, "조용하고 아늑한", null),
    EMOTIONAL(InterestGroup.MOOD, "감성 가득한", null),
    TRENDY(InterestGroup.MOOD, "힙하고 트렌디한", null),
    OLD_SCHOOL(InterestGroup.MOOD, "오래된 노포", null),
    HIDDEN_LOCAL(InterestGroup.MOOD, "숨은 로컬 명소", null),
    SCENIC_VIEW(InterestGroup.MOOD, "뷰 맛집", null),
    NIGHT_VIEW(InterestGroup.MOOD, "야경 명소", null),
    RETRO(InterestGroup.MOOD, "레트로", null),

    // 누구와 (COMPANION)
    SOLO(InterestGroup.COMPANION, "혼자서", null),
    WITH_FRIENDS(InterestGroup.COMPANION, "친구와", null),
    WITH_PARTNER(InterestGroup.COMPANION, "연인과", null),
    WITH_FAMILY(InterestGroup.COMPANION, "가족과", null),
    WITH_PET(InterestGroup.COMPANION, "반려동물과", null),

    // 코스 스타일 (COURSE_STYLE)
    WALKING_COURSE(InterestGroup.COURSE_STYLE, "걸어서 도는 동네 코스", null),
    HALF_DAY(InterestGroup.COURSE_STYLE, "여유로운 반나절", null),
    FULL_DAY(InterestGroup.COURSE_STYLE, "하루 꽉 찬 여행", null),
    RAINY_DAY_INDOOR(InterestGroup.COURSE_STYLE, "비 오는 날 실내 코스", null);

    private static final Map<String, Interest> BY_CODE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(Interest::name, Function.identity()));

    private final InterestGroup group;
    private final String label;
    private final String category;

    Interest(InterestGroup group, String label, String category) {
        this.group = group;
        this.label = label;
        this.category = category;
    }

    /** 코드로 찾음. 대소문자까지 정확히 같아야 하고, 없으면 빈 값 */
    public static Optional<Interest> fromCode(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(BY_CODE.get(code));
    }

    public InterestGroup group() {
        return group;
    }

    public String label() {
        return label;
    }

    /** 짝이 되는 장소 카테고리. PLACE 묶음이 아니면 null */
    public String category() {
        return category;
    }
}
