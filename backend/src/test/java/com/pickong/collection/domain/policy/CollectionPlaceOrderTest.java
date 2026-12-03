package com.pickong.collection.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.collection.domain.policy.CollectionPlaceOrder.Entry;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 장소 순서 일괄 변경: 보낸 장소는 앞에, 나머지는 기존 순서로 뒤에 */
class CollectionPlaceOrderTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();
    private final List<Entry> current = List.of(new Entry(1, a), new Entry(2, b), new Entry(3, c), new Entry(4, d));

    @Test
    @DisplayName("모든 장소를 보내면 보낸 순서 그대로")
    void fullOrder() {
        assertThat(CollectionPlaceOrder.reorder(current, List.of(d, c, b, a))).containsExactly(4L, 3L, 2L, 1L);
    }

    @Test
    @DisplayName("보내지 않은 장소(화면에 안 보이는 장소)는 기존 순서대로 뒤에 붙음")
    void missingGoLastInCurrentOrder() {
        assertThat(CollectionPlaceOrder.reorder(current, List.of(c, a))).containsExactly(3L, 1L, 2L, 4L);
    }

    @Test
    @DisplayName("컬렉션에 없는 장소 · 중복은 건너뜀, 결과 개수는 지금과 같음")
    void skipsUnknownAndDuplicates() {
        assertThat(CollectionPlaceOrder.reorder(current, List.of(b, UUID.randomUUID(), b, d)))
                .containsExactly(2L, 4L, 1L, 3L);
    }

    @Test
    @DisplayName("요청이 지금 순서와 같거나 아는 장소가 없으면 지금 순서 그대로")
    void unchanged() {
        List<Long> now = CollectionPlaceOrder.itemIds(current);
        assertThat(CollectionPlaceOrder.reorder(current, List.of(a, b))).isEqualTo(now);
        assertThat(CollectionPlaceOrder.reorder(current, List.of(UUID.randomUUID()))).isEqualTo(now);
        assertThat(CollectionPlaceOrder.reorder(List.of(), List.of(a))).isEmpty();
    }
}
