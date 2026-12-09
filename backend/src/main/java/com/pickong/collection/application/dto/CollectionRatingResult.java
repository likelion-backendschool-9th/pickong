package com.pickong.collection.application.dto;

/** 방금 저장한 별점과 그 컬렉션의 집계. */
public record CollectionRatingResult(int score, CollectionStats stats) {
}
