package com.pickong.notification.application.dto;

/**
 * 기기에 띄울 푸시 하나 (common 5.21).
 *
 * @param type  알림 종류(NotificationType 이름) 또는 MESSAGE. 앱이 받은 푸시를 구분할 때 씀
 * @param link  누르면 열 화면 경로 (/로 시작, 프론트 주소 뒤에 붙음)
 * @param tag   같은 tag의 알림은 기기에서 하나로 겹침(최신만). 겹치지 않으면 null
 */
public record PushMessage(String title, String body, String type, String link, String tag) {
}
