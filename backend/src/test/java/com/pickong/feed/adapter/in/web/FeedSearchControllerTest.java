package com.pickong.feed.adapter.in.web;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.common.domain.Visibility;
import com.pickong.common.error.GlobalExceptionHandler;
import com.pickong.common.security.LoginUser;
import com.pickong.common.web.CurrentUserArgumentResolver;
import com.pickong.feed.application.dto.FeedAuthor;
import com.pickong.feed.application.dto.FeedView;
import com.pickong.feed.application.dto.FeedViewPhoto;
import com.pickong.feed.application.port.in.FeedSearchUseCase;
import com.pickong.feed.application.port.in.FeedViewUseCase;
import com.pickong.feed.domain.model.Feed;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class FeedSearchControllerTest {

    private static final long VIEWER = 7L;
    private static final UUID NEWER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OLDER = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Mock
    FeedSearchUseCase feedSearch;

    /** 받은 viewerId를 작성자 아이디에 넣어, 컨트롤러가 보는 회원을 넘겼는지 응답으로 확인합니다 */
    private final FeedViewUseCase feedView = (feeds, viewerId) -> feeds.stream()
            .map(feed -> new FeedView(feed, new FeedAuthor("author-id", "viewer" + viewerId, null, null, "서울"),
                    List.of(new FeedViewPhoto("https://cdn.example/a.jpg", null)), List.of(), 0L, false, false))
            .toList();

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new FeedSearchController(feedSearch, feedView))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new CurrentUserArgumentResolver())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("type=post면 찾은 순서대로 피드 목록과 같은 PostDto를 돌려준다")
    void searchPosts() throws Exception {
        login();
        given(feedSearch.search(VIEWER, "성수")).willReturn(List.of(feed(1L, NEWER, "성수 카페"), feed(2L, OLDER, "성수 맛집")));

        mockMvc.perform(get("/search").param("type", "post").param("q", "성수"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("post"))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(NEWER.toString()))
                .andExpect(jsonPath("$.items[0].content").value("성수 카페"))
                .andExpect(jsonPath("$.items[0].author.username").value("viewer" + VIEWER))
                .andExpect(jsonPath("$.items[1].id").value(OLDER.toString()));
    }

    @Test
    @DisplayName("q가 없으면 null로 넘기고 빈 목록을 돌려준다")
    void missingQuery() throws Exception {
        login();
        given(feedSearch.search(VIEWER, null)).willReturn(List.of());

        mockMvc.perform(get("/search").param("type", "post"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("post"))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    @DisplayName("로그인하지 않았으면 401")
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/search").param("type", "post").param("q", "성수"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(feedSearch);
    }

    private static Feed feed(long id, UUID publicId, String content) {
        return Feed.builder().id(id).publicId(publicId).userId(9L).content(content).visibility(Visibility.PUBLIC).build();
    }

    private static void login() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new LoginUser(VIEWER), null, List.of()));
    }
}
