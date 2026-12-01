package com.pickong.feed.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.domain.FeedErrorCode;
import com.pickong.feed.domain.model.Feed;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import com.pickong.user.domain.UserErrorCode;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// 다른 모듈용 열람 확인: 상세 조회와 같은 판단을 예외 대신 true, false로 돌려주는지
@ExtendWith(MockitoExtension.class)
class FeedAccessQueryServiceTest {

    @Mock
    private FeedRepository feedRepository;

    @Mock
    private RelationQueryUseCase relationQueryUseCase;

    @InjectMocks
    private FeedAccessQueryService service;

    @Test
    void 팔로워는_FOLLOWERS_게시물을_볼_수_있음() {
        given(feedRepository.findById(1L)).willReturn(feed(Visibility.FOLLOWERS));
        given(relationQueryUseCase.relationOf(7L, 3L)).willReturn(ViewerRelation.FOLLOWER);

        assertThat(service.isReadableBy(1L, 7L)).isTrue();
    }

    @Test
    void 팔로워가_아니면_FOLLOWERS_게시물은_false() {
        given(feedRepository.findById(1L)).willReturn(feed(Visibility.FOLLOWERS));
        given(relationQueryUseCase.relationOf(7L, 3L)).willReturn(ViewerRelation.OTHER);

        assertThat(service.isReadableBy(1L, 7L)).isFalse();
    }

    @Test
    void 없는_게시물은_예외_대신_false() {
        given(feedRepository.findById(999L)).willThrow(new BusinessException(FeedErrorCode.FEED_NOT_FOUND));

        assertThat(service.isReadableBy(999L, 7L)).isFalse();
    }

    @Test
    void FEED_NOT_FOUND가_아닌_업무_오류는_false로_가리지_않고_그대로_던짐() {
        // 예: 관계 조회에서 다른 업무 오류가 나면 "볼 수 없음"이 아니라 그 오류가 그대로 보여야 원인을 찾을 수 있음
        given(feedRepository.findById(1L)).willReturn(feed(Visibility.FOLLOWERS));
        given(relationQueryUseCase.relationOf(7L, 3L)).willThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND));

        assertThatThrownBy(() -> service.isReadableBy(1L, 7L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(UserErrorCode.USER_NOT_FOUND);
    }

    @Test
    void 삭제된_게시물은_작성자도_false() {
        given(feedRepository.findById(1L)).willReturn(
                Feed.builder().id(1L).userId(3L).visibility(Visibility.PUBLIC).deletedAt(OffsetDateTime.now()).build());
        given(relationQueryUseCase.relationOf(3L, 3L)).willReturn(ViewerRelation.OWNER);

        assertThat(service.isReadableBy(1L, 3L)).isFalse();
    }

    // 공개 id → 내부 id (#200, #302 리뷰)
    private static final String PUBLIC_ID = "970e98b3-05c6-4058-91ce-382599a5bd09";

    @Test
    void 공개_id로_내부_id를_찾음() {
        given(feedRepository.findIdByPublicId(java.util.UUID.fromString(PUBLIC_ID))).willReturn(java.util.Optional.of(42L));

        assertThat(service.findIdOf(PUBLIC_ID)).contains(42L);
        assertThat(service.idOf(PUBLIC_ID)).isEqualTo(42L);
    }

    @Test
    void 없는_게시물이면_findIdOf는_빈_값_idOf는_404() {
        given(feedRepository.findIdByPublicId(java.util.UUID.fromString(PUBLIC_ID))).willReturn(java.util.Optional.empty());

        assertThat(service.findIdOf(PUBLIC_ID)).isEmpty();
        assertThatThrownBy(() -> service.idOf(PUBLIC_ID))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(FeedErrorCode.FEED_NOT_FOUND);
    }

    @Test
    void UUID_형식이_아니면_저장소를_부르지_않고_빈_값() {
        assertThat(service.findIdOf("1480")).isEmpty();
        assertThat(service.findIdOf("not-a-uuid")).isEmpty();
        assertThat(service.findIdOf(null)).isEmpty();
        org.mockito.Mockito.verifyNoInteractions(feedRepository);
    }

    @Test
    void 저장소_오류는_빈_값으로_가리지_않고_그대로_던짐() {
        given(feedRepository.findIdByPublicId(java.util.UUID.fromString(PUBLIC_ID)))
                .willThrow(new org.springframework.dao.DataAccessResourceFailureException("DB 연결 끊김"));

        assertThatThrownBy(() -> service.findIdOf(PUBLIC_ID))
                .isInstanceOf(org.springframework.dao.DataAccessResourceFailureException.class);
    }

    private static Feed feed(Visibility visibility) {
        return Feed.builder().id(1L).userId(3L).visibility(visibility).build();
    }
}
