package com.pickong.savedplace.application.service;

import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.dto.LatestSubmissionView;
import com.pickong.place.application.port.in.PlaceSubmissionUseCase;
import com.pickong.place.application.port.in.PublicPlaceDetailUseCase;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import com.pickong.savedplace.application.port.in.MemberPlaceDetailUseCase;
import com.pickong.savedplace.application.port.in.MemberPlaceDetailUseCase.Submission;
import com.pickong.savedplace.application.port.out.SavedPlaceQueryPort;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberPlaceDetailService implements MemberPlaceDetailUseCase {
    private final PublicPlaceDetailUseCase places;
    private final SavedPlaceQueryPort savedPlaces;
    private final SavedPlacePhotoUrls photoUrls;
    private final PlaceSubmissionUseCase submissions;

    public MemberPlaceDetailService(PublicPlaceDetailUseCase places, SavedPlaceQueryPort savedPlaces,
                                    SavedPlacePhotoUrls photoUrls, PlaceSubmissionUseCase submissions) {
        this.places = places;
        this.savedPlaces = savedPlaces;
        this.photoUrls = photoUrls;
        this.submissions = submissions;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Detail get(long memberId, UUID placeId) {
        // 공개 장소 · 내가 만든 비공개 장소, 또는 내가 볼 수 있는 게시물에 올라간 장소(#312, 게시물 공개 범위를 따름). 그 밖의 비공개 장소는 404
        AdminPlaceDetail place = savedPlaces.isPlaceOnReadableFeed(memberId, placeId)
                ? places.getActive(placeId)
                : places.getVisibleTo(memberId, placeId);
        SavedPlaceResult saved = photoUrls.sign(savedPlaces.findByUserIdAndPlace(memberId, placeId)).orElse(null);
        return new Detail(place, saved, saved == null ? null : submission(memberId, placeId), isOwner(memberId, place));
    }

    /** 수정 · 삭제 API(CustomPlaceUseCase)와 같은 기준: 내 소유의 CUSTOM 장소. 삭제된 장소는 위 조회에서 이미 404입니다 */
    private static boolean isOwner(long memberId, AdminPlaceDetail place) {
        return "CUSTOM".equals(place.summary().sourceType()) && place.ownerId() != null && place.ownerId() == memberId;
    }

    /** 제보 화면이 저장 목록에서 원본을 찾으므로, 저장한 장소에만 제보 정보를 붙입니다 (#524) */
    private Submission submission(long memberId, UUID placeId) {
        List<UUID> ids = List.of(placeId);
        LatestSubmissionView latest = submissions.findLatestSubmissions(memberId, ids).get(placeId);
        return new Submission(submissions.findEligibleSourceIds(memberId, ids).contains(placeId),
                latest == null ? null : latest.status(), latest == null ? null : latest.rejectReason());
    }
}
