package com.pickong.place.application.dto;

import java.util.UUID;

/**
 * 직접 등록한 장소 수정 (#507). 보낸 값만 바꿉니다(null이면 그대로). 공개 범위는 받지 않습니다(#312, 항상 PRIVATE).
 *
 * @param ownerId     수정하는 회원. 이 회원의 장소가 아니면 404
 * @param publicId    장소 공개 id
 * @param description null이면 그대로, 빈 문자열(공백만 포함)이면 설명을 지웁니다
 */
public record UpdateCustomPlaceCommand(long ownerId, UUID publicId, String name, String category, String description) {
}
