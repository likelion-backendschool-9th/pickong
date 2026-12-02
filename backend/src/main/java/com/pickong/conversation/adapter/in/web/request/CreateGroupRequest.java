package com.pickong.conversation.adapter.in.web.request;

import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * POST /conversations/group 요청 본문: {@code {"title":"성수 카페 투어","usernames":["jimin","minsu"],"imageMediaId":"123"}}.
 * 나를 포함해 3~10명이고, 이름은 1~20자입니다 (규칙 확인은 서비스 · domain). 대표 사진은 선택입니다.
 *
 * @param imageMediaId 대표 사진: 내가 올리고 업로드 확인까지 끝난 그룹 사진(GROUP_IMAGE) id (문자열). 없으면 사진 없이 만듦
 */
public record CreateGroupRequest(String title, @NotNull(message = "초대할 사람을 골라 주세요.") List<String> usernames,
                                 String imageMediaId) {

    /** @throws com.pickong.common.error.BusinessException 400 INVALID_INPUT — 사진 id가 양의 정수가 아님 */
    public Long imageMediaIdValue() {
        return imageMediaId == null || imageMediaId.isBlank() ? null : RequestIds.positiveLong(imageMediaId);
    }
}
