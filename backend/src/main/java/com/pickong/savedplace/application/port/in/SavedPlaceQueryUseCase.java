package com.pickong.savedplace.application.port.in;

import com.pickong.savedplace.application.dto.SavedPlaceResult;
import java.util.List;

/** 저장 장소 조회. 본인이 저장한 장소만 다룹니다. */
public interface SavedPlaceQueryUseCase {

    /** 내 저장 장소 전체. 최근에 저장한 순서입니다. */
    List<ListItem> myList(long userId);

    /**
     * @param submissionStatus 이 장소를 원본으로 한 가장 최근 제보의 상태(PENDING · APPROVED · REJECTED). 제보한 적이 없으면 null (#519)
     * @param submissionRejectReason 가장 최근 제보가 반려면 그 사유, 아니면 null (#519)
     */
    record ListItem(SavedPlaceResult savedPlace, boolean canSubmitPlace, String submissionStatus,
                    String submissionRejectReason) {
    }
}
