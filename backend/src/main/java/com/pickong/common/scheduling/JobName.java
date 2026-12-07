package com.pickong.common.scheduling;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 관리자 운영 상태에 보이는 정기 작업 이름. 비우면 클래스와 메서드 이름을 씀 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface JobName {

    String value();
}
