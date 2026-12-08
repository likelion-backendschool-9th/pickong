/**
 * auth 모듈이 발행하는 도메인 이벤트(record). 통계에 필요한 최소 값만 담고 회원 id · 토큰 값은 넣지 않습니다.
 * 다른 모듈은 adapter/in/event에서만 구독합니다. 필드 변경은 공개 API 변경과 같게 리뷰합니다.
 */
package com.pickong.auth.domain.event;
