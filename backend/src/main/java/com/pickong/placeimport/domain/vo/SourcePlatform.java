package com.pickong.placeimport.domain.vo;

/** 링크 수집 방식 (V53 CHECK). 플랫폼을 늘릴 때 값과 수집 어댑터를 함께 추가합니다. */
public enum SourcePlatform {
    /** 일반 웹페이지: HTML 본문을 그대로 읽음 */
    WEB,
    /** 네이버 블로그: 글 주소는 겉 틀(frame)만 주므로 본문 주소(PostView)로 바꿔 읽음 */
    NAVER_BLOG
}
