package com.pickong.placeimport.adapter.out.external.fetch;

import com.pickong.placeimport.application.dto.FetchedContent;
import com.pickong.placeimport.application.port.out.WebContentFetchPort;
import com.pickong.placeimport.domain.policy.UrlNormalizer;
import com.pickong.placeimport.domain.vo.ImportSource;
import com.pickong.placeimport.domain.vo.NormalizedUrl;
import com.pickong.placeimport.domain.vo.SourcePlatform;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 플랫폼에 맞는 수집 어댑터를 고릅니다. 일반 링크가 이동(redirect) 끝에 네이버 블로그 글에 닿으면(naver.me 짧은 주소 등)
 * 네이버 블로그 방식으로 다시 읽습니다.
 */
@Component
public class RoutingWebContentFetchAdapter implements WebContentFetchPort {

    private final SafeHttpClient http;
    private final GenericWebFetchAdapter generic;
    private final NaverBlogFetchAdapter naverBlog;

    RoutingWebContentFetchAdapter(SafeHttpClient http, GenericWebFetchAdapter generic, NaverBlogFetchAdapter naverBlog) {
        this.http = http;
        this.generic = generic;
        this.naverBlog = naverBlog;
    }

    @Override
    public FetchedContent fetch(ImportSource source) {
        if (!source.isUrl()) {
            throw new IllegalArgumentException("링크만 가져옵니다.");
        }
        if (source.platform() == SourcePlatform.NAVER_BLOG) {
            return naverBlog.fetch(source.normalizedUrl());
        }
        SafeHttpClient.Response response = http.get(source.normalizedUrl());
        Optional<NormalizedUrl> landed = UrlNormalizer.normalize(response.uri().toString());
        if (landed.isPresent() && landed.get().platform() == SourcePlatform.NAVER_BLOG) {
            return naverBlog.fetch(landed.get().url());
        }
        return generic.read(response);
    }
}
