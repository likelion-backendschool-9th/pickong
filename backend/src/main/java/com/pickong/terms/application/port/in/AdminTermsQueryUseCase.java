package com.pickong.terms.application.port.in;

import com.pickong.terms.application.dto.TermsOverview;

/** 관리자 약관 현황. 회원 동의 흐름과는 별도 */
public interface AdminTermsQueryUseCase {

    TermsOverview overview();
}
