package com.pickong.placeimport.application.dto;

/**
 * 링크에서 가져온 본문.
 *
 * @param title    글 제목. 없으면 null
 * @param text     본문 글자 (HTML 태그를 뺀 것)
 * @param finalUrl 이동(redirect)을 따라간 뒤 실제로 읽은 주소
 */
public record FetchedContent(String title, String text, String finalUrl) {
}
