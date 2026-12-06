package com.pickong.media.application.dto;

import java.time.Duration;

/**
 * 비공개 사진의 서명된 주소
 *
 * @param url      몇 분 동안만 열리는 저장소 주소 (Presigned GET)
 * @param validFor 서명이 유효한 시간. 브라우저 캐시 시간을 이보다 짧게 정할 때 씀
 */
public record PrivateMediaLink(String url, Duration validFor) {
}
