package com.pickong.placeimport.adapter.in.web.request;

/**
 * POST /place-imports 본문. url과 text 중 하나만 보냅니다(형식 · 길이는 서비스가 확인).
 *
 * @param url  블로그 · 웹페이지 링크 (http · https)
 * @param text 링크를 열 수 없을 때 직접 붙여넣은 본문 (20,000자까지)
 */
public record RequestImportRequest(String url, String text) {
}
