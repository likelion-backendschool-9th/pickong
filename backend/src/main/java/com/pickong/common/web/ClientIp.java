package com.pickong.common.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 요청을 보낸 실제 IP (#502).
 * <p>운영은 호스트 프록시 → nginx → Next → 백엔드 순서라 백엔드가 보는 상대 주소는 내부 컨테이너입니다.
 * 그래서 상대 주소가 내부(루프백 · 사설망)일 때만 {@code X-Forwarded-For}를 보고, <b>오른쪽부터</b> 내부 주소를 건너뛰어
 * 처음 나오는 공인 주소를 씁니다. 사용자가 헤더 앞쪽에 넣은 가짜 값은 그보다 왼쪽이라 쓰이지 않습니다.
 * 모두 내부 주소면(로컬 개발) 가장 왼쪽 값을 씁니다.
 * <p>호스트 프록시가 {@code X-Forwarded-For}에 실제 주소를 덧붙여야 이 방식이 맞게 동작합니다.
 */
public final class ClientIp {

    private static final Pattern IPV4 = Pattern.compile("^(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}$");
    private static final Pattern IPV6 = Pattern.compile("^[0-9a-fA-F:.]{2,45}$");

    private ClientIp() {
    }

    public static String of(HttpServletRequest request) {
        String remote = normalize(request.getRemoteAddr()).orElse(request.getRemoteAddr());
        if (!isInternal(remote)) {
            return remote;
        }
        String header = request.getHeader("X-Forwarded-For");
        if (header == null || header.isBlank()) {
            return remote;
        }
        String[] hops = header.split(",");
        String leftmost = null;
        for (int i = hops.length - 1; i >= 0; i--) {
            Optional<String> hop = normalize(hops[i].strip());
            if (hop.isEmpty()) {
                // 형식이 틀린 값이 끼어 있으면 그보다 왼쪽은 믿지 않습니다.
                break;
            }
            if (!isInternal(hop.get())) {
                return hop.get();
            }
            leftmost = hop.get();
        }
        return leftmost != null ? leftmost : remote;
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

    private static boolean isInternal(String ip) {
        try {
            InetAddress address = InetAddress.getByName(ip);
            return address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                    || address.isAnyLocalAddress() || isUniqueLocalV6(address);
        } catch (UnknownHostException e) {
            return false;
        }
    }

    /** IPv6 사설망(fc00::/7). Docker IPv6 네트워크가 씁니다 */
    private static boolean isUniqueLocalV6(InetAddress address) {
        byte[] bytes = address.getAddress();
        return bytes.length == 16 && (bytes[0] & 0xfe) == 0xfc;
    }
}
