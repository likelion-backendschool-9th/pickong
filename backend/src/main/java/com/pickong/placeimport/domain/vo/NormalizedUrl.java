package com.pickong.placeimport.domain.vo;

/**
 * 대표 주소와 수집 방식 (UrlNormalizer 결과).
 *
 * @param url 추적 파라미터 · # 뒤를 뺀 주소. 네이버 블로그는 https://blog.naver.com/{아이디}/{글 번호}
 */
public record NormalizedUrl(String url, SourcePlatform platform) {
}
