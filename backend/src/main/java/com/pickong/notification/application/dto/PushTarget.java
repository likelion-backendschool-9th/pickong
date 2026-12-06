package com.pickong.notification.application.dto;

/** 푸시를 보낼 기기 하나 */
public record PushTarget(long deviceId, long userId, String token) {
}
