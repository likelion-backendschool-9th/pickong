package com.pickong.feed.application.service;

import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.media.application.port.in.MediaAttachmentUseCase;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.feed.domain.FeedErrorCode;
import com.pickong.feed.application.dto.CreateFeedCommand;
import com.pickong.feed.application.dto.FeedPage;
import com.pickong.feed.application.dto.FeedPlaceGroup;
import com.pickong.feed.application.dto.FeedPlaceSummary;
import com.pickong.feed.application.dto.UpdateFeedCommand;
import com.pickong.feed.application.port.out.FeedAuthorStatusQueryPort;
import com.pickong.feed.application.port.out.FeedPlaceQueryPort;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.domain.model.Feed;
import com.pickong.user.application.port.in.UserCounterUseCase;
import com.pickong.user.application.port.in.UserQueryUseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.time.OffsetDateTime;
import com.pickong.feed.domain.model.FeedPhoto;
import com.pickong.feed.domain.model.FeedPlace;
import com.pickong.place.application.port.in.PlaceLinkUseCase;
import com.pickong.place.domain.PlaceErrorCode;
import java.util.Map;
import java.util.UUID;
import java.util.Set;

import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class FeedServiceTest {

    private static final UUID PLACE = UUID.fromString("11111111-2222-3333-4444-555555555555");

    @Mock
    private FeedRepository feedRepository;

    @Mock
    private FeedPlaceQueryPort feedPlaceQueryPort;

    @Mock
    private UserQueryUseCase userQueryUseCase;

    // 관계를 정해 주지 않으면 null → 도메인이 ANONYMOUS로 판정 (PUBLIC 게시물만 통과)
    @Mock
    private RelationQueryUseCase relationQueryUseCase;

    // 사진 확인(본인 · 업로드 확인 완료)은 media 모듈 몫이라 목으로 둠. 실제 확인은 FeedPhotoAttachIntegrationTest
    @Mock
    private MediaAttachmentUseCase mediaAttachmentUseCase;

    // 프로필 게시물 수는 user 모듈 숫자라 작성 · 삭제 때 +1 · -1을 요청하는지만 봄
    @Mock
    private UserCounterUseCase userCounterUseCase;

    // 사진별 장소 확인 (#214)
    @Mock
    private PlaceLinkUseCase placeLinkUseCase;

    // 활동 중이 아닌 작성자 (#103). 정해 주지 않으면 빈 집합 → 모두 활동 중
    @Mock
    private FeedAuthorStatusQueryPort authorStatus;

    @InjectMocks
    private FeedService feedService;

    // 샘플 Feed 객체 생성 헬퍼
    private Feed sampleFeed() {
        return Feed.builder()
                .id(1L)
                .userId(1L)
                .content("테스트 게시물")
                .visibility(Visibility.PUBLIC)
                .build();
    }

    @Test
    void createFeed_성공() {
        // given
        CreateFeedCommand command = new CreateFeedCommand(1L, "테스트 게시물", Visibility.PUBLIC, List.of(1L), List.of(PLACE));
        given(placeLinkUseCase.resolveLinkable(1L, List.of(PLACE))).willReturn(Map.of(PLACE, 10L));
        given(feedRepository.save(any(Feed.class))).willReturn(sampleFeed());

        // when
        Feed result = feedService.createFeed(command);

        // then: 반환된 피드 id·내용 확인
        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getContent()).isEqualTo("테스트 게시물");
    }

    @Test
    void createFeed_저장되는_피드_내용이_커맨드와_일치() {
        // given
        CreateFeedCommand command = new CreateFeedCommand(1L, "테스트 게시물", Visibility.PUBLIC, List.of(1L), List.of(PLACE));
        given(placeLinkUseCase.resolveLinkable(1L, List.of(PLACE))).willReturn(Map.of(PLACE, 10L));
        ArgumentCaptor<Feed> captor = ArgumentCaptor.forClass(Feed.class);
        given(feedRepository.save(captor.capture())).willReturn(sampleFeed());

        // when
        feedService.createFeed(command);

        // then: save()에 전달된 Feed의 필드가 command 값과 일치하는지 검증
        Feed saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(1L);
        assertThat(saved.getContent()).isEqualTo("테스트 게시물");
        assertThat(saved.getVisibility()).isEqualTo(Visibility.PUBLIC);
        // 사진에 붙인 장소가 내부 id로 바뀌어 사진과 게시물 장소에 들어감 (#214)
        assertThat(saved.getPhotos()).extracting(FeedPhoto::getPlaceId).containsExactly(10L);
        assertThat(saved.getPlaces()).extracting(FeedPlace::getPlaceId).containsExactly(10L);
    }

    @Test
    void createFeed_연결할_수_없는_장소면_저장하지_않음() {
        CreateFeedCommand command = new CreateFeedCommand(1L, "남의 비공개 장소", Visibility.PUBLIC, List.of(1L), List.of(PLACE));
        given(placeLinkUseCase.resolveLinkable(1L, List.of(PLACE)))
                .willThrow(new BusinessException(PlaceErrorCode.PLACE_NOT_FOUND));

        assertThatThrownBy(() -> feedService.createFeed(command))
                .extracting("errorCode").isEqualTo(PlaceErrorCode.PLACE_NOT_FOUND);
        verify(feedRepository, never()).save(any());
        verify(userCounterUseCase, never()).incrementFeedCount(anyLong());
    }

    @Test
    void createFeed_성공하면_작성자_게시물_수를_올림() {
        given(feedRepository.save(any(Feed.class))).willReturn(sampleFeed());

        feedService.createFeed(new CreateFeedCommand(7L, "글", Visibility.PRIVATE, List.of(), List.of()));

        // 공개 범위와 상관없이 셈
        verify(userCounterUseCase).incrementFeedCount(7L);
    }

    @Test
    void createFeed_사진_확인에서_막히면_게시물_수를_올리지_않음() {
        CreateFeedCommand command = new CreateFeedCommand(1L, "중복", Visibility.PUBLIC, List.of(5L, 5L), List.of());

        assertThatThrownBy(() -> feedService.createFeed(command)).isInstanceOf(BusinessException.class);
        verify(userCounterUseCase, never()).incrementFeedCount(anyLong());
    }

    @Test
    void deleteFeed_본인_삭제면_게시물_수를_내림_남의_글이면_그대로() {
        given(feedRepository.findByIdForUpdate(1L)).willReturn(sampleFeed());

        feedService.deleteFeed(1L, 1L);
        verify(userCounterUseCase).decrementFeedCount(1L);

        assertThatThrownBy(() -> feedService.deleteFeed(1L, 99L)).isInstanceOf(BusinessException.class);
        verify(userCounterUseCase, never()).decrementFeedCount(99L);
    }

    @Test
    void createFeed_사진은_media_확인과_다른게시물_사용확인을_거침() {
        CreateFeedCommand command = new CreateFeedCommand(1L, "사진 게시물", Visibility.PUBLIC, List.of(5L, 6L), List.of());
        given(feedRepository.save(any(Feed.class))).willReturn(sampleFeed());

        feedService.createFeed(command);

        verify(mediaAttachmentUseCase).ensureAttachable(1L, List.of(5L, 6L));
        // 새 게시물이라 제외할 게시물 없이(null) 모든 게시물에서 사용 여부를 봄
        verify(feedRepository).existsPhotoInOtherFeed(List.of(5L, 6L), null);
    }

    @Test
    void createFeed_사진이_없으면_사진_확인을_하지_않음() {
        given(feedRepository.save(any(Feed.class))).willReturn(sampleFeed());

        feedService.createFeed(new CreateFeedCommand(1L, "글만", Visibility.PUBLIC, null, List.of()));
        feedService.createFeed(new CreateFeedCommand(1L, "글만", Visibility.PUBLIC, List.of(), List.of()));

        verify(mediaAttachmentUseCase, never()).ensureAttachable(anyLong(), any());
    }

    @Test
    void createFeed_같은사진_중복이면_400이고_저장하지_않음() {
        CreateFeedCommand command = new CreateFeedCommand(1L, "중복", Visibility.PUBLIC, List.of(5L, 5L), List.of());

        assertThatThrownBy(() -> feedService.createFeed(command))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(FeedErrorCode.FEED_PHOTO_DUPLICATED);
        verify(mediaAttachmentUseCase, never()).ensureAttachable(anyLong(), any());
        verify(feedRepository, never()).save(any());
    }

    @Test
    void createFeed_media_확인이_실패하면_그_오류를_그대로_내고_저장하지_않음() {
        CreateFeedCommand command = new CreateFeedCommand(1L, "남의 사진", Visibility.PUBLIC, List.of(7L), List.of());
        willThrow(new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND))
                .given(mediaAttachmentUseCase).ensureAttachable(1L, List.of(7L));

        assertThatThrownBy(() -> feedService.createFeed(command))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
        verify(feedRepository, never()).save(any());
    }

    @Test
    void createFeed_다른게시물에서_쓰는_사진이면_409이고_저장하지_않음() {
        CreateFeedCommand command = new CreateFeedCommand(1L, "재사용", Visibility.PUBLIC, List.of(5L), List.of());
        given(feedRepository.existsPhotoInOtherFeed(List.of(5L), null)).willReturn(true);

        assertThatThrownBy(() -> feedService.createFeed(command))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(FeedErrorCode.FEED_PHOTO_IN_USE);
        verify(feedRepository, never()).save(any());
    }

    @Test
    void updateFeed_사진_사용확인은_수정중인_게시물을_빼고_봄() {
        given(feedRepository.findByIdForUpdate(1L)).willReturn(sampleFeed());
        given(feedRepository.save(any(Feed.class))).willReturn(sampleFeed());

        feedService.updateFeed(1L, 1L, new UpdateFeedCommand("수정", Visibility.PUBLIC, List.of(5L), List.of()));

        verify(feedRepository).existsPhotoInOtherFeed(List.of(5L), 1L);
    }

    @Test
    void updateFeed_남의_게시물이면_사진_확인보다_403이_먼저() {
        given(feedRepository.findByIdForUpdate(1L)).willReturn(sampleFeed());

        assertThatThrownBy(() -> feedService.updateFeed(1L, 99L,
                new UpdateFeedCommand("수정", Visibility.PUBLIC, List.of(5L), List.of())))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(FeedErrorCode.FEED_NOT_OWNER);
        verify(mediaAttachmentUseCase, never()).ensureAttachable(anyLong(), any());
    }

    @Test
    void updateFeed_성공() {
        // given
        UpdateFeedCommand command = new UpdateFeedCommand("수정된 내용", Visibility.PRIVATE, List.of(), List.of());
        given(feedRepository.findByIdForUpdate(1L)).willReturn(sampleFeed());
        given(feedRepository.save(any(Feed.class))).willReturn(
                Feed.builder().id(1L).userId(1L).content("수정된 내용").visibility(Visibility.PRIVATE).build());

        // when
        Feed result = feedService.updateFeed(1L, 1L, command);

        // then
        assertThat(result.getContent()).isEqualTo("수정된 내용");
        assertThat(result.getVisibility()).isEqualTo(Visibility.PRIVATE);
    }

    @Test
    void updateFeed_타인피드_수정시_예외발생() {
        // given: 피드 작성자는 userId=1, 요청자는 userId=99
        given(feedRepository.findByIdForUpdate(1L)).willReturn(sampleFeed());

        // when & then
        assertThatThrownBy(() -> feedService.updateFeed(1L, 99L,
                new UpdateFeedCommand("수정 내용", Visibility.PUBLIC, List.of(), List.of())))
                .isInstanceOf(BusinessException.class)
                .hasMessage("피드 작성자만 수정·삭제할 수 있습니다");
    }

    @Test
    void deleteFeed_성공_하드삭제() {
        // given: 피드가 존재하고 본인 피드
        given(feedRepository.findByIdForUpdate(1L)).willReturn(sampleFeed());

        // when
        feedService.deleteFeed(1L, 1L);

        // then: 본인이 지우는 게시물은 행을 실제로 삭제함
        verify(feedRepository).deleteById(1L);
    }

    // deleted_at은 탈퇴 회원 게시물을 소프트 삭제할 때 채워짐 (#103). 그런 게시물은 다시 지울 수 없음
    @Test
    void deleteFeed_소프트삭제된피드_404_삭제안함() {
        given(feedRepository.findByIdForUpdate(1L)).willReturn(
                Feed.builder().id(1L).userId(1L).deletedAt(OffsetDateTime.now()).build());

        assertThatThrownBy(() -> feedService.deleteFeed(1L, 1L))
                .extracting("errorCode").isEqualTo(FeedErrorCode.FEED_NOT_FOUND);
        verify(feedRepository, never()).deleteById(1L);
    }

    @Test
    void deleteFeed_타인의소프트삭제된피드_403이아니라404() {
        // 삭제된 글이면 작성자가 아니어도 FEED_NOT_OWNER 대신 없는 글과 같은 404
        given(feedRepository.findByIdForUpdate(1L)).willReturn(
                Feed.builder().id(1L).userId(1L).deletedAt(OffsetDateTime.now()).build());

        assertThatThrownBy(() -> feedService.deleteFeed(1L, 99L))
                .extracting("errorCode").isEqualTo(FeedErrorCode.FEED_NOT_FOUND);
    }

    @Test
    void updateFeed_소프트삭제된피드_404() {
        given(feedRepository.findByIdForUpdate(1L)).willReturn(
                Feed.builder().id(1L).userId(1L).deletedAt(OffsetDateTime.now()).build());

        assertThatThrownBy(() -> feedService.updateFeed(1L, 1L,
                new UpdateFeedCommand("수정", Visibility.PUBLIC, List.of(), List.of())))
                .extracting("errorCode").isEqualTo(FeedErrorCode.FEED_NOT_FOUND);
        verify(feedRepository, never()).save(any());
    }

    @Test
    void deleteFeed_타인피드_삭제시_예외발생() {
        // given: 피드 작성자는 userId=1, 요청자는 userId=99
        given(feedRepository.findByIdForUpdate(1L)).willReturn(sampleFeed());

        // when & then
        assertThatThrownBy(() -> feedService.deleteFeed(1L, 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("피드 작성자만 수정·삭제할 수 있습니다");
    }

    @Test
    void getFeed_존재하지않는id_예외발생() {
        // given: 없는 id 조회 시 BusinessException 던지도록 설정
        given(feedRepository.findById(999L))
                .willThrow(new BusinessException(FeedErrorCode.FEED_NOT_FOUND));

        // when & then
        assertThatThrownBy(() -> feedService.getFeed(999L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("피드를 찾을 수 없습니다");
    }

    @Test
    void updateFeed_존재하지않는id_예외발생() {
        // given: 없는 id 조회 시 BusinessException 던지도록 설정
        given(feedRepository.findByIdForUpdate(999L))
                .willThrow(new BusinessException(FeedErrorCode.FEED_NOT_FOUND));

        // when & then
        assertThatThrownBy(() -> feedService.updateFeed(999L, 1L,
                new UpdateFeedCommand("수정 내용", Visibility.PUBLIC, List.of(), List.of())))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void deleteFeed_존재하지않는id_예외발생() {
        // given: 없는 id 조회 시 BusinessException 던지도록 설정
        given(feedRepository.findByIdForUpdate(999L))
                .willThrow(new BusinessException(FeedErrorCode.FEED_NOT_FOUND));

        // when & then
        assertThatThrownBy(() -> feedService.deleteFeed(999L, 1L))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void getRecommendedFeeds_성공() {
        // given
        given(feedRepository.findRecommendedFeeds(null, List.of(), null, 11))
                .willReturn(List.of(sampleFeed()));
        // when
        FeedPage page = feedService.getRecommendedFeeds(null, null, 10);

        // then
        assertThat(page.getFeeds()).hasSize(1);
        assertThat(page.isHasNext()).isFalse();
    }

    @Test
    void getFollowingFeeds_팔로우목록을_social에서_받아_넘김() {
        // 팔로우 목록은 feed가 follows 테이블을 읽지 않고 social in-port로 받아야 됨
        given(relationQueryUseCase.getFollowingIds(1L)).willReturn(List.of(2L, 3L));
        given(feedRepository.findFollowingFeeds(1L, List.of(2L, 3L), null, 11))
                .willReturn(List.of(sampleFeed()));
        FeedPage page = feedService.getFollowingFeeds(1L, null, 10);

        assertThat(page.getFeeds()).hasSize(1);
        assertThat(page.isHasNext()).isFalse();
    }

    @Test
    void getRecommendedFeeds_차단_회원과_활동_중이_아닌_작성자의_글을_함께_뺌() {
        // #103: 탈퇴 유예 · 정지 등 작성자의 글은 차단 회원과 같은 방식으로 SQL에 넘김 (페이지 크기가 어긋나지 않게)
        given(relationQueryUseCase.blockedUserIds(5L)).willReturn(List.of(7L));
        given(authorStatus.hiddenAuthorIds()).willReturn(Set.of(8L));
        org.mockito.ArgumentCaptor<java.util.Collection<Long>> excluded = org.mockito.ArgumentCaptor.captor();
        given(feedRepository.findRecommendedFeeds(org.mockito.ArgumentMatchers.eq(5L), excluded.capture(),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.eq(11))).willReturn(List.of());

        feedService.getRecommendedFeeds(5L, null, 10);

        assertThat(excluded.getValue()).containsExactlyInAnyOrder(7L, 8L);
    }

    @Test
    void getFollowingFeeds_팔로우해도_활동_중이_아닌_회원의_글은_뺌() {
        // #103: 팔로우 목록 중 정지 · 탈퇴 유예 회원(3)은 빼고 넘김. 내 글은 SQL의 viewerId 조건으로 항상 보임
        given(relationQueryUseCase.getFollowingIds(1L)).willReturn(List.of(2L, 3L));
        given(authorStatus.inactiveAmong(List.of(2L, 3L))).willReturn(Set.of(3L));
        given(feedRepository.findFollowingFeeds(1L, List.of(2L), null, 11)).willReturn(List.of(sampleFeed()));

        assertThat(feedService.getFollowingFeeds(1L, null, 10).getFeeds()).hasSize(1);
    }

    @Test
    void getUserFeeds_남의_프로필은_활동_중인_회원만_본인은_상태와_관계없이() {
        // #103: 남이 보면 프로필 조회와 같은 기준(getActiveByUsername)으로 404, 본인은 묻지 않음
        given(userQueryUseCase.findIdByUsername("paused")).willReturn(3L);
        given(relationQueryUseCase.relationOf(9L, 3L)).willReturn(ViewerRelation.OTHER);
        given(userQueryUseCase.getActiveByUsername("paused"))
                .willThrow(new BusinessException(com.pickong.user.domain.UserErrorCode.USER_NOT_FOUND));
        given(relationQueryUseCase.relationOf(3L, 3L)).willReturn(ViewerRelation.OWNER);
        given(feedRepository.findByOwner(org.mockito.ArgumentMatchers.eq(3L), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.eq(11))).willReturn(List.of(sampleFeed()));

        assertThatThrownBy(() -> feedService.getUserFeeds("paused", 9L, null, 10))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(com.pickong.user.domain.UserErrorCode.USER_NOT_FOUND);
        assertThat(feedService.getUserFeeds("paused", 3L, null, 10).getFeeds()).hasSize(1);
        verify(userQueryUseCase, org.mockito.Mockito.times(1)).getActiveByUsername("paused");
    }

    @Test
    void getFollowingFeeds_비로그인_빈피드반환() {
        FeedPage page = feedService.getFollowingFeeds(null, null, 10);
        assertThat(page.getFeeds()).isEmpty();
    }

    // ── getFeedPlaces ──────────────────────────────────────────────

    @Test
    void getFeedPlaces_잘못된_tab값_400() {
        // recommended·following 외 값은 INVALID_TAB 예외
        assertThatThrownBy(() -> feedService.getFeedPlaces("popular", null))
                .isInstanceOf(BusinessException.class)
                .hasMessage("tab은 recommended 또는 following만 허용됩니다");
    }

    @Test
    void getFeedPlaces_recommended_성공() {
        // given: 장소 2개가 연결된 피드 행 반환
        FeedPlaceSummary row1 = new FeedPlaceSummary(1L, "uuid-1", "카페A", "서울", null, 37.1, 127.1, "CAFE", "MANUAL", "feed-10");
        FeedPlaceSummary row2 = new FeedPlaceSummary(2L, "uuid-2", "식당B", "부산", null, 35.1, 129.1, "RESTAURANT", "MANUAL", "feed-11");
        given(feedPlaceQueryPort.findRecommendedFeedPlaces(null)).willReturn(List.of(row1, row2));

        // when
        List<FeedPlaceGroup> result = feedService.getFeedPlaces("recommended", null);

        // then: 장소 2개, 각각 피드 1개씩
        assertThat(result).hasSize(2);
    }

    @Test
    void getFeedPlaces_following_비로그인_빈목록() {
        // userId null이면 쿼리 호출 없이 바로 빈 목록 반환
        List<FeedPlaceGroup> result = feedService.getFeedPlaces("following", null);
        assertThat(result).isEmpty();
        // DB 쿼리가 아예 나가지 않아야 함
        verify(feedPlaceQueryPort, never()).findFollowingFeedPlaces(any());
    }

    @Test
    void getFeedPlaces_같은장소_여러피드_그룹핑() {
        // given: 같은 장소(placeId=1)에 피드 2개 연결
        FeedPlaceSummary row1 = new FeedPlaceSummary(1L, "uuid-1", "카페A", "서울", null, 37.1, 127.1, "CAFE", "MANUAL", "feed-10");
        FeedPlaceSummary row2 = new FeedPlaceSummary(1L, "uuid-1", "카페A", "서울", null, 37.1, 127.1, "CAFE", "MANUAL", "feed-11");
        given(feedPlaceQueryPort.findRecommendedFeedPlaces(null)).willReturn(List.of(row1, row2));

        // when
        List<FeedPlaceGroup> result = feedService.getFeedPlaces("recommended", null);

        // then: 장소 1개, feedIds 2개
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getFeedIds()).containsExactlyInAnyOrder("feed-10", "feed-11");
    }

    // ── getUserFeeds ───────────────────────────────────────────────

    @Test
    void getUserFeeds_없는_username_404() {
        // given: UserQueryUseCase가 USER_NOT_FOUND 던짐
        given(userQueryUseCase.findIdByUsername("없는유저"))
                .willThrow(new BusinessException(com.pickong.user.domain.UserErrorCode.USER_NOT_FOUND));

        // when & then
        assertThatThrownBy(() -> feedService.getUserFeeds("없는유저", null, null, 10))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void getUserFeeds_본인이면_모든_공개범위() {
        given(userQueryUseCase.findIdByUsername("user1")).willReturn(1L);
        given(relationQueryUseCase.relationOf(1L, 1L)).willReturn(ViewerRelation.OWNER);
        given(feedRepository.findByOwner(eq(1L), any(), any(), anyInt())).willReturn(List.of(sampleFeed()));

        FeedPage page = feedService.getUserFeeds("user1", 1L, null, 10);

        assertThat(page.getFeeds()).hasSize(1);
        verify(feedRepository).findByOwner(eq(1L),
                eq(Set.of(Visibility.PUBLIC, Visibility.FOLLOWERS, Visibility.PRIVATE)), any(), anyInt());
    }

    @Test
    void getUserFeeds_팔로워면_PUBLIC과_FOLLOWERS() {
        given(userQueryUseCase.findIdByUsername("user1")).willReturn(1L);
        given(relationQueryUseCase.relationOf(7L, 1L)).willReturn(ViewerRelation.FOLLOWER);
        given(feedRepository.findByOwner(eq(1L), any(), any(), anyInt())).willReturn(List.of());

        feedService.getUserFeeds("user1", 7L, null, 10);

        verify(feedRepository).findByOwner(eq(1L), eq(Set.of(Visibility.PUBLIC, Visibility.FOLLOWERS)), any(), anyInt());
    }

    @Test
    void getUserFeeds_타인이면_PUBLIC만() {
        given(userQueryUseCase.findIdByUsername("user1")).willReturn(1L);
        given(relationQueryUseCase.relationOf(99L, 1L)).willReturn(ViewerRelation.OTHER);
        given(feedRepository.findByOwner(eq(1L), any(), any(), anyInt())).willReturn(List.of());

        feedService.getUserFeeds("user1", 99L, null, 10);

        verify(feedRepository).findByOwner(eq(1L), eq(Set.of(Visibility.PUBLIC)), any(), anyInt());
    }

    @Test
    void getUserFeeds_비로그인이면_PUBLIC만() {
        given(userQueryUseCase.findIdByUsername("user1")).willReturn(1L);
        given(relationQueryUseCase.relationOf(null, 1L)).willReturn(ViewerRelation.ANONYMOUS);
        given(feedRepository.findByOwner(eq(1L), any(), any(), anyInt())).willReturn(List.of());

        FeedPage page = feedService.getUserFeeds("user1", null, null, 10);

        verify(feedRepository).findByOwner(eq(1L), eq(Set.of(Visibility.PUBLIC)), any(), anyInt());
        assertThat(page.getFeeds()).isEmpty();
    }
}
