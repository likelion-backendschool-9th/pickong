package com.pickong.collection.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.collection.application.dto.CollectionSearchItem;
import com.pickong.collection.application.port.in.CollectionSearchUseCase;
import com.pickong.collection.application.port.out.CollectionSearchPort;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CollectionSearchServiceTest {

    private static final long VIEWER = 1L;

    @Mock
    CollectionSearchPort collections;

    @InjectMocks
    CollectionSearchService service;

    @Test
    @DisplayName("앞뒤 공백을 뺀 검색어로 최대 50개를 찾는다")
    void stripsAndLimits() {
        List<CollectionSearchItem> found = List.of();
        given(collections.search(VIEWER, "성수 카페", CollectionSearchUseCase.MAX_RESULTS)).willReturn(found);

        assertThat(service.search(VIEWER, "  성수 카페 ")).isSameAs(found);
        assertThat(CollectionSearchUseCase.MAX_RESULTS).isEqualTo(50);
    }

    @Test
    @DisplayName("검색어가 없거나 공백뿐이면 찾지 않고 빈 목록")
    void emptyQuery() {
        for (String query : new String[] {null, "", "   "}) {
            assertThat(service.search(VIEWER, query)).isEmpty();
        }
        verifyNoInteractions(collections);
    }
}
