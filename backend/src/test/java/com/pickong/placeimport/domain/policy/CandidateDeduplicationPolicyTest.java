package com.pickong.placeimport.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.placeimport.domain.policy.CandidateDeduplicationPolicy.Item;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CandidateDeduplicationPolicyTest {

    @Test
    @DisplayName("같은 장소로 확인된 후보 · 확인 안 된 같은 이름 후보는 처음 나온 후보의 중복")
    void duplicates() {
        List<String> result = CandidateDeduplicationPolicy.duplicateOf(List.of(
                new Item("c1", "onyu", "카페 온유"),
                new Item("c2", null, "노을 전망대"),
                new Item("c3", "onyu", "온유"),
                new Item("c4", null, "노을전망대"),
                new Item("c5", "momo", "모모"),
                new Item("c6", null, "카페 온유")));

        assertThat(result).containsExactly(null, null, "c1", "c2", null, null);
    }
}
