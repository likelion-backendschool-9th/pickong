package com.pickong.common.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Optional;
import java.util.regex.Pattern;

/** Tomcat이 요청에 확정한 클라이언트 IP를 사용합니다. */
public final class ClientIp {

    private static final Pattern IPV4 = Pattern.compile("^(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}$");
    private static final Pattern IPV6 = Pattern.compile("^[0-9a-fA-F:.]{2,45}$");

    private ClientIp() {
    }

    public static String of(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        return normalize(remote).orElse(remote);
    }

    /** IPv4 · IPv6 문자 그대로만 받습니다(이름 조회 없음). IPv6는 표준 표기로 바꿉니다 */
    public static Optional<String> normalize(String value) {
        if (value == null || value.isBlank() || value.length() > 45) {
            return Optional.empty();
        }
        String ip = value.strip();
        if (IPV4.matcher(ip).matches()) {
            return Optional.of(ip);
        }
        if (ip.contains(":") && IPV6.matcher(ip).matches()) {
            try {
                return Optional.of(InetAddress.getByName(ip).getHostAddress());
            } catch (UnknownHostException e) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }
}
