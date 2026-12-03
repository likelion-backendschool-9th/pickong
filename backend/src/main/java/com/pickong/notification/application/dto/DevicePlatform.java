package com.pickong.notification.application.dto;

/** 푸시를 받는 기기의 종류 (user_devices.platform, V58 CHECK) */
public enum DevicePlatform {
    WEB("웹 브라우저"),
    IOS("iOS 앱"),
    ANDROID("Android 앱");

    private final String label;

    DevicePlatform(String label) {
        this.label = label;
    }

    /** 기기 이름이 비어 있을 때 쓰는 이름 */
    public String label() {
        return label;
    }
}
