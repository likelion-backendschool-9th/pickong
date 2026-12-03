package com.pickong.placeimport.domain.policy;

import com.pickong.placeimport.domain.vo.NormalizedUrl;
import com.pickong.placeimport.domain.vo.SourcePlatform;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 받은 링크를 대표 주소로 바꿉니다. 같은 글을 가리키는 링크가 같은 대표 주소가 되어 결과 재사용(캐시) 키로 씁니다.
 * <ul>
 *   <li>http(s)만, 계정 정보(user@)가 있는 주소는 받지 않음</li>
 *   <li>호스트는 소문자, 기본 포트 · # 뒤 · 추적 파라미터(utm_* 등)는 뺌</li>
 *   <li>네이버 블로그 글(PC · 모바일 · PostView 주소)은 https://blog.naver.com/{아이디}/{글 번호}로</li>
 * </ul>
 * 이 검사는 형식만 봅니다. 내부 주소 차단(SSRF)은 실제로 연결할 때 수집 어댑터가 합니다.
 */
public final class UrlNormalizer {

    public static final int MAX_URL_LENGTH = 2048;

    private static final Set<String> TRACKING_PARAMS = Set.of(
            "fbclid", "gclid", "dclid", "msclkid", "igshid", "si", "fromrss", "trackingcode", "ref_src");

    private static final Set<String> NAVER_BLOG_HOSTS = Set.of("blog.naver.com", "m.blog.naver.com");

    private static final Pattern NAVER_POST_PATH = Pattern.compile("^/([A-Za-z0-9_-]+)/(\\d+)/?$");
    private static final Pattern NAVER_POST_VIEW_PATH = Pattern.compile("^/PostView\\.(naver|nhn)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BLOG_ID = Pattern.compile("^[A-Za-z0-9_-]+$");
    private static final Pattern LOG_NO = Pattern.compile("^\\d+$");

    private UrlNormalizer() {
    }

    /** 형식이 맞지 않으면 빈 값 */
    public static Optional<NormalizedUrl> normalize(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String trimmed = raw.strip();
        if (trimmed.isEmpty() || trimmed.length() > MAX_URL_LENGTH) {
            return Optional.empty();
        }
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            return Optional.empty();
        }
        if (uri.getRawUserInfo() != null || uri.getHost() == null || uri.getHost().isBlank()) {
            return Optional.empty();
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        List<String[]> params = queryParams(uri.getRawQuery());

        if (NAVER_BLOG_HOSTS.contains(host)) {
            Optional<NormalizedUrl> post = naverBlogPost(path, params);
            if (post.isPresent()) {
                return post;
            }
        }

        StringBuilder url = new StringBuilder(scheme).append("://").append(host);
        int port = uri.getPort();
        if (port != -1 && !(scheme.equals("http") && port == 80) && !(scheme.equals("https") && port == 443)) {
            url.append(':').append(port);
        }
        url.append(path);
        String query = joinParams(params.stream().filter(p -> !isTracking(p[0])).toList());
        if (!query.isEmpty()) {
            url.append('?').append(query);
        }
        return Optional.of(new NormalizedUrl(url.toString(), SourcePlatform.WEB));
    }

    private static Optional<NormalizedUrl> naverBlogPost(String path, List<String[]> params) {
        Matcher post = NAVER_POST_PATH.matcher(path);
        if (post.matches()) {
            return Optional.of(naverBlog(post.group(1), post.group(2)));
        }
        if (NAVER_POST_VIEW_PATH.matcher(path).matches()) {
            String blogId = param(params, "blogId");
            String logNo = param(params, "logNo");
            if (blogId != null && logNo != null && BLOG_ID.matcher(blogId).matches() && LOG_NO.matcher(logNo).matches()) {
                return Optional.of(naverBlog(blogId, logNo));
            }
        }
        return Optional.empty();
    }

    private static NormalizedUrl naverBlog(String blogId, String logNo) {
        return new NormalizedUrl("https://blog.naver.com/" + blogId + "/" + logNo, SourcePlatform.NAVER_BLOG);
    }

    private static List<String[]> queryParams(String rawQuery) {
        List<String[]> params = new ArrayList<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return params;
        }
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            params.add(eq < 0 ? new String[] {pair, null} : new String[] {pair.substring(0, eq), pair.substring(eq + 1)});
        }
        return params;
    }

    private static String param(List<String[]> params, String name) {
        return params.stream().filter(p -> p[0].equals(name)).map(p -> p[1]).findFirst().orElse(null);
    }

    private static boolean isTracking(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.startsWith("utm_") || TRACKING_PARAMS.contains(lower);
    }

    private static String joinParams(List<String[]> params) {
        StringBuilder query = new StringBuilder();
        for (String[] p : params) {
            if (!query.isEmpty()) {
                query.append('&');
            }
            query.append(p[0]);
            if (p[1] != null) {
                query.append('=').append(p[1]);
            }
        }
        return query.toString();
    }
}
