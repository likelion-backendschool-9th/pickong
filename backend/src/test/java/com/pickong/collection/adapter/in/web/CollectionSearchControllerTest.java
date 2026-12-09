package com.pickong.collection.adapter.in.web;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.collection.application.dto.CollectionSearchItem;
import com.pickong.collection.application.dto.CollectionStats;
import com.pickong.collection.application.dto.CollectionSummary;
import com.pickong.collection.application.port.in.CollectionSearchUseCase;
import com.pickong.collection.domain.vo.CollectionSaleStatus;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.GlobalExceptionHandler;
import com.pickong.common.security.LoginUser;
import com.pickong.common.web.CurrentUserArgumentResolver;
import com.pickong.user.application.dto.UserSummary;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class CollectionSearchControllerTest {

    private static final long VIEWER = 7L;
    private static final UUID MINE_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID PAID_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID OWNER_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Mock
    CollectionSearchUseCase collectionSearch;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new CollectionSearchController(collectionSearch))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new CurrentUserArgumentResolver())
                .setMessageConverters(new JacksonJsonHttpMessageConverter(JsonMapper.builder().build()))
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("type=collection이면 프로필 컬렉션 탭과 같은 CollectionDto 목록을 돌려주고, 소유자 · isMine · isLocked는 카드마다 다르다")
    void searchCollections() throws Exception {
        login();
        UserSummary me = new UserSummary(VIEWER, OWNER_ID, "me_kong", null, null);
        UserSummary other = new UserSummary(9L, UUID.randomUUID(), "other", "다른 사람", "https://img/o.png");
        given(collectionSearch.search(VIEWER, "성수")).willReturn(List.of(
                new CollectionSearchItem(card(MINE_ID, "성수 카페", 3000), me, true),
                new CollectionSearchItem(card(PAID_ID, "성수 맛집", 3000), other, false)));

        mockMvc.perform(get("/search").param("type", "collection").param("q", "성수"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("collection"))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(MINE_ID.toString()))
                .andExpect(jsonPath("$.items[0].title").value("성수 카페"))
                .andExpect(jsonPath("$.items[0].owner.id").value(OWNER_ID.toString()))
                .andExpect(jsonPath("$.items[0].owner.nickname").value("me_kong"))
                .andExpect(jsonPath("$.items[0].isMine").value(true))
                .andExpect(jsonPath("$.items[0].isLocked").value(false))
                .andExpect(jsonPath("$.items[1].owner.username").value("other"))
                .andExpect(jsonPath("$.items[1].owner.nickname").value("다른 사람"))
                .andExpect(jsonPath("$.items[1].isMine").value(false))
                .andExpect(jsonPath("$.items[1].isLocked").value(true));
    }

    @Test
    @DisplayName("q가 없으면 null로 넘기고 빈 목록을 돌려준다")
    void missingQuery() throws Exception {
        login();
        given(collectionSearch.search(VIEWER, null)).willReturn(List.of());

        mockMvc.perform(get("/search").param("type", "collection"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("collection"))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    @DisplayName("로그인하지 않았으면 401")
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/search").param("type", "collection").param("q", "성수"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(collectionSearch);
    }

    private static CollectionSummary card(UUID id, String title, Integer price) {
        return new CollectionSummary(id, title, null, null, Visibility.PUBLIC, "GREEN", 2, price, true, null,
                price == null ? CollectionSaleStatus.FREE : CollectionSaleStatus.PAUSED, CollectionStats.none());
    }

    private static void login() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new LoginUser(VIEWER), null, List.of()));
    }
}
