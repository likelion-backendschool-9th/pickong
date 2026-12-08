package com.pickong.savedplace.application.port.in;

import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import java.util.UUID;

public interface MemberPlaceDetailUseCase {
    Detail get(long memberId, UUID placeId);

    /**
     * @param saved 내가 저장했으면 내 저장 기록, 아니면 null
     * @param submission 내가 저장한 장소의 제보 정보(저장 목록과 같은 규칙, #524). 저장하지 않았으면 null
     * @param owner 내가 직접 등록한 장소(CUSTOM · 내 소유)인지. 수정 · 삭제(#507 · #508)를 보여 줄지 정합니다(#505)
     */
    record Detail(AdminPlaceDetail place, SavedPlaceResult saved, Submission submission, boolean owner) { }

    /**
     * @param canSubmitPlace 공개 지도에 제보할 수 있는지
     * @param status 가장 최근 제보의 상태 이름. 제보한 적이 없으면 null
     * @param rejectReason 가장 최근 제보가 반려면 그 사유, 아니면 null
     */
    record Submission(boolean canSubmitPlace, String status, String rejectReason) { }
}
