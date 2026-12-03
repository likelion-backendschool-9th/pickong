package com.pickong.placeimport.adapter.out.external.fetch;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;

/**
 * 서버가 사용자 링크로 연결하면 안 되는 주소 (SSRF 차단). 루프백 · 사설망 · 링크 로컬(클라우드 메타데이터 169.254.169.254 포함) ·
 * 공유 주소(100.64/10) · 멀티캐스트 · 예약 대역, IPv6 고유 로컬(fc00::/7)과 그 안의 IPv4 주소를 막습니다.
 */
final class BlockedAddresses {

    private BlockedAddresses() {
    }

    static boolean isBlocked(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        if (address instanceof Inet4Address) {
            return isBlockedIpv4(address.getAddress());
        }
        if (address instanceof Inet6Address) {
            byte[] b = address.getAddress();
            // 고유 로컬 fc00::/7
            if ((b[0] & 0xFE) == 0xFC) {
                return true;
            }
            // IPv4 대응(::ffff:a.b.c.d) · 호환(::a.b.c.d) 주소는 안의 IPv4로 판단
            if (isZero(b, 0, 10) && ((b[10] == (byte) 0xFF && b[11] == (byte) 0xFF) || isZero(b, 10, 12))) {
                return isBlockedIpv4(new byte[] {b[12], b[13], b[14], b[15]});
            }
        }
        return false;
    }

    private static boolean isBlockedIpv4(byte[] b) {
        int first = b[0] & 0xFF;
        int second = b[1] & 0xFF;
        return first == 0                                   // 0.0.0.0/8
                || first == 10                              // 10/8
                || first == 127                             // 루프백
                || (first == 100 && second >= 64 && second <= 127) // 100.64/10 공유 주소
                || (first == 169 && second == 254)          // 링크 로컬 · 메타데이터
                || (first == 172 && second >= 16 && second <= 31)
                || (first == 192 && second == 168)
                || (first == 192 && second == 0 && (b[2] & 0xFF) == 0) // 192.0.0/24
                || (first == 198 && (second == 18 || second == 19))    // 198.18/15 벤치마크
                || first >= 224;                            // 멀티캐스트 · 예약 · 브로드캐스트
    }

    private static boolean isZero(byte[] b, int from, int to) {
        for (int i = from; i < to; i++) {
            if (b[i] != 0) {
                return false;
            }
        }
        return true;
    }
}
