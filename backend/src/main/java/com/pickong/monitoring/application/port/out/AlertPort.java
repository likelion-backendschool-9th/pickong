package com.pickong.monitoring.application.port.out;

public interface AlertPort {

    boolean isConfigured();

    /** 보내지 못하면 false */
    boolean send(String message);
}
