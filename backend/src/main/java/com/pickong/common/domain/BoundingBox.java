package com.pickong.common.domain;

/**
 * 지도 화면 범위 (서경 · 남위 · 동경 · 북위, WGS84). 지도 범위 조회(place 지도 장소, feed 지도 범위 게시물 장소 #300)가 같은 규칙으로 씁니다.
 * <p>
 * 한 번에 받는 범위 크기는 {@link #MAX_SPAN_METERS}까지입니다. 프론트(entities/place/boundsQuery.ts)는 한 변이 15km를 넘으면
 * 요청하지 않고, 보낼 때 범위를 바깥쪽으로 약 100m씩 넓히므로 서버는 여유를 두고 16km까지 받습니다.
 */
public record BoundingBox(double west, double south, double east, double north) {

    /** 가로 · 세로 한 변의 최대 길이(m) */
    public static final double MAX_SPAN_METERS = 16_000;
    private static final double EARTH_RADIUS_METERS = 6_371_000;

    /** @throws IllegalArgumentException 숫자가 아니거나(NaN · 무한대) 서 &gt; 동, 남 &gt; 북이거나 좌표 범위 밖 */
    public BoundingBox {
        for (double value : new double[] {west, south, east, north}) {
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException("지도 범위는 숫자여야 합니다");
            }
        }
        if (west > east || south > north || south < -90 || north > 90 || west < -180 || east > 180) {
            throw new IllegalArgumentException("지도 범위를 확인해 주세요");
        }
    }

    /**
     * "서,남,동,북" 문자열을 읽습니다 (예: {@code 127.0,37.5,127.1,37.6}).
     *
     * @throws IllegalArgumentException 네 값이 아니거나 숫자가 아니거나 범위가 맞지 않음
     */
    public static BoundingBox parse(String bbox) {
        if (bbox == null) {
            throw new IllegalArgumentException("지도 범위가 필요합니다");
        }
        String[] parts = bbox.split(",");
        if (parts.length != 4) {
            throw new IllegalArgumentException("지도 범위는 서,남,동,북 네 값입니다");
        }
        double[] v = new double[4];
        for (int i = 0; i < 4; i++) {
            v[i] = Double.parseDouble(parts[i].trim());
        }
        return new BoundingBox(v[0], v[1], v[2], v[3]);
    }

    /** 가로(중앙 위도 기준) 또는 세로 길이가 {@link #MAX_SPAN_METERS}를 넘으면 true */
    public boolean isTooLarge() {
        double midLatitude = (south + north) / 2;
        double height = distanceMeters(south, west, north, west);
        double width = distanceMeters(midLatitude, west, midLatitude, east);
        return width > MAX_SPAN_METERS || height > MAX_SPAN_METERS;
    }

    /** 두 좌표 사이 거리(m). 프론트 shared/lib/geo.ts의 distanceMeters와 같은 하버사인 공식입니다. */
    public static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(h));
    }
}
