package com.pickong.savedplace.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.place.application.dto.AdminPlaceDetail.BusinessHours;
import com.pickong.place.application.dto.AdminPlaceDetail.HoursException;
import com.pickong.savedplace.adapter.in.web.response.SavedPlaceResponse;
import com.pickong.savedplace.application.port.in.MemberPlaceDetailUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MemberPlaceDetailController {
    private final MemberPlaceDetailUseCase places;

    public MemberPlaceDetailController(MemberPlaceDetailUseCase places) {
        this.places = places;
    }

    @GetMapping("/places/{placeId}")
    public Detail detail(@CurrentUser LoginUser member, @PathVariable String placeId) {
        UUID id;
        try {
            id = UUID.fromString(placeId);
            if (!id.toString().equalsIgnoreCase(placeId)) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        var detail = places.get(member.userId(), id);
        var place = detail.place();
        var summary = place.summary();
        return new Detail(
                new Place(summary.id(), summary.name(), summary.address(), summary.category(), summary.sourceType(),
                        summary.imageUrl(), place.visibility(), place.lat(), place.lng(), "CUSTOM".equals(summary.sourceType())),
                detail.saved() == null ? null : SavedPlaceResponse.from(detail.saved()),
                place.businessHours(), place.hoursExceptions());
    }

    public record Detail(Place place, SavedPlaceResponse saved, List<BusinessHours> weeklyHours,
                         List<HoursException> hoursExceptions) { }

    public record Place(UUID id, String name, String address, String category, String sourceType, String imageUrl,
                        String visibility, double lat, double lng, boolean isCustom) { }
}
