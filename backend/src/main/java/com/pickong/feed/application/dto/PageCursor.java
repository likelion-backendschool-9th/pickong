package com.pickong.feed.application.dto;

/** 게시물 목록의 다음 페이지 위치. 밖으로는 알아보기 어려운 문자열로 내보냄 (#200 · #602) */
public interface PageCursor {

    String encode();
}
