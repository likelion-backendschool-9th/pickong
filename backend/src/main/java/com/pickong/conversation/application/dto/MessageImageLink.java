package com.pickong.conversation.application.dto;

import java.time.Duration;

/**
 * 메시지 사진 · 그룹 대표 사진을 잠깐 볼 수 있는 서명된 저장소 주소 (common 5.10)
 *
 * @param url      몇 분 동안만 열리는 주소. 브라우저를 302로 보냄
 * @param validFor 서명이 유효한 시간. 브라우저 캐시 시간은 이보다 짧게 둡니다
 */
public record MessageImageLink(String url, Duration validFor) {
}
