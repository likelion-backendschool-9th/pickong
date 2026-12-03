package com.pickong.placeimport.application.dto;

/**
 * 가져오기 요청. url과 text 중 하나만 있어야 합니다(서비스가 확인).
 *
 * @param url  블로그 · 웹페이지 링크
 * @param text 링크를 열 수 없을 때 직접 붙여넣은 본문
 */
public record RequestImportCommand(long userId, String url, String text) {
}
