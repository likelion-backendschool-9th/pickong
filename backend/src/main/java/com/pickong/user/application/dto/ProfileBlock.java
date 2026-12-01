package com.pickong.user.application.dto;

/**
 * 프로필을 보는 사람과 프로필 주인 사이의 차단 상태 (#179)
 *
 * @param blocking  보는 사람이 프로필 주인을 차단했는지
 * @param blockedBy 프로필 주인이 보는 사람을 차단했는지
 */
public record ProfileBlock(boolean blocking, boolean blockedBy) {
}
