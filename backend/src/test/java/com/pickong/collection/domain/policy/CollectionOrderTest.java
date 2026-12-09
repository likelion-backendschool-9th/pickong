package com.pickong.collection.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.collection.domain.policy.CollectionOrder.Entry;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 내 컬렉션 순서 일괄 변경 (#584): 보낸 컬렉션은 앞에, 나머지는 기존 순서로 뒤에 */
class CollectionOrderTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();
    private final List<Entry> current = List.of(new Entry(1, a), new Entry(2, b), new Entry(3, c), new Entry(4, d));

    @Test
    @DisplayName("모든 컬렉션을 보내면 보낸 순서 그대로")
    void fullOrder() {
        assertThat(CollectionOrder.reorder(current, List.of(d, c, b, a))).containsExactly(4L, 3L, 2L, 1L);
    }

    @Test
    @DisplayName("보내지 않은 컬렉션(목록에 안 보이는 숨김 컬렉션 등)은 기존 순서대로 뒤에 붙음")
    void missingGoLastInCurrentOrder() {
        assertThat(CollectionOrder.reorder(current, List.of(c, a))).containsExactly(3L, 1L, 2L, 4L);
    }

    @Test
    @DisplayName("내 것이 아닌 컬렉션과 중복은 건너뜀")
    void skipsUnknownAndDuplicates() {
        assertThat(CollectionOrder.reorder(current, List.of(UUID.randomUUID(), b, b, a))).containsExactly(2L, 1L, 3L, 4L);
    }

    @Test
    @DisplayName("지금 순서와 같으면 ids와 같은 목록 (저장하지 않음)")
    void unchanged() {
        assertThat(CollectionOrder.reorder(current, List.of(a, b))).isEqualTo(CollectionOrder.ids(current));
    }
}
