package com.pickong.media.domain.vo;

/**
 * 사진을 어떤 저장소에 두고 어떻게 보여 주는지.
 * <ul>
 *   <li>PUBLIC: 공개 버킷. 서명 없이 열리는 공개 주소(url)를 저장함</li>
 *   <li>PRIVATE: 공개 주소가 없는 버킷. 볼 권한은 부르는 모듈이 확인하고, 볼 때마다 몇 분짜리 서명된 주소를 만듦</li>
 * </ul>
 */
public enum MediaAccess {
    PUBLIC,
    PRIVATE
}
