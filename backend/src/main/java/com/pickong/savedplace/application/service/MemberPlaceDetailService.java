package com.pickong.savedplace.application.service;

import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.port.in.PublicPlaceDetailUseCase;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import com.pickong.savedplace.application.port.in.MemberPlaceDetailUseCase;
import com.pickong.savedplace.application.port.out.SavedPlaceQueryPort;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberPlaceDetailService implements MemberPlaceDetailUseCase {
    private final PublicPlaceDetailUseCase places;
    private final SavedPlaceQueryPort savedPlaces;
    private final SavedPlacePhotoUrls photoUrls;

    public MemberPlaceDetailService(PublicPlaceDetailUseCase places, SavedPlaceQueryPort savedPlaces,
                                    SavedPlacePhotoUrls photoUrls) {
        this.places = places;
        this.savedPlaces = savedPlaces;
        this.photoUrls = photoUrls;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Detail get(long memberId, UUID placeId) {
        // 공개 장소 · 내가 만든 비공개 장소, 또는 내가 볼 수 있는 게시물에 올라간 장소(#312, 게시물 공개 범위를 따름). 그 밖의 비공개 장소는 404
        AdminPlaceDetail place = savedPlaces.isPlaceOnReadableFeed(memberId, placeId)
                ? places.getActive(placeId)
                : places.getVisibleTo(memberId, placeId);
        return new Detail(place, photoUrls.sign(savedPlaces.findByUserIdAndPlace(memberId, placeId)).orElse(null));
    }
}
