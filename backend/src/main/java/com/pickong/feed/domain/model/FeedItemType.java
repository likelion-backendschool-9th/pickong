package com.pickong.feed.domain.model;

/** 게시물 항목 종류 (#308) */
public enum FeedItemType {
    /** 사진 한 장 (+ 장소 · 사진 본문) */
    PHOTO,
    /** 포스트잇: 사진 자리에 글 자체가 보이는 항목 (+ 장소) */
    NOTE
}
