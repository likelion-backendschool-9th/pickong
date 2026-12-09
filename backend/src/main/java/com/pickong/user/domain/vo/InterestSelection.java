package com.pickong.user.domain.vo;

import com.pickong.common.error.BusinessException;
import com.pickong.user.domain.UserErrorCode;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 회원이 고른 관심사 묶음 전체(#595). 만들 때 규칙을 모두 확인해서, 이 값이 있으면 저장해도 되는 상태임
 * 1. 모르는 코드 · null → 400 INVALID_INTEREST
 * 2. 같은 코드 중복 → 400 INVALID_INTEREST (조용히 합치지 않음, 화면 버그를 숨기지 않으려고)
 * 3. 묶음별 개수가 min~max 밖 → 400 INTEREST_COUNT_OUT_OF_RANGE (PLACE가 0개인 경우 포함)
 */
public record InterestSelection(Set<Interest> interests) {

    public InterestSelection {
        interests = Set.copyOf(interests);
    }

    /** 요청 코드 목록을 검증해서 만듦. 목록이 null이면 빈 목록으로 봐서 PLACE 최소 개수에서 걸림 */
    public static InterestSelection of(Collection<String> codes) {
        Set<Interest> selected = EnumSet.noneOf(Interest.class);
        if (codes != null) {
            for (String code : codes) {
                Interest interest = Interest.fromCode(code)
                        .orElseThrow(() -> new BusinessException(UserErrorCode.INVALID_INTEREST));
                if (!selected.add(interest)) {
                    throw new BusinessException(UserErrorCode.INVALID_INTEREST);
                }
            }
        }

        // 묶음별 개수 세기 → 고르지 않은 묶음도 0개로 min 확인해야 됨
        Map<InterestGroup, Integer> counts = new EnumMap<>(InterestGroup.class);
        selected.forEach(interest -> counts.merge(interest.group(), 1, Integer::sum));
        for (InterestGroup group : InterestGroup.values()) {
            int count = counts.getOrDefault(group, 0);
            if (count < group.min() || count > group.max()) {
                throw new BusinessException(UserErrorCode.INTEREST_COUNT_OUT_OF_RANGE);
            }
        }
        return new InterestSelection(selected);
    }
}
