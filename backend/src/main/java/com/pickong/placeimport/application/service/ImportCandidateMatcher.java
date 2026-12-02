package com.pickong.placeimport.application.service;

import com.pickong.place.application.dto.PlaceSearchItem;
import com.pickong.place.application.port.in.PlaceSearchUseCase;
import com.pickong.placeimport.application.dto.GeocodeResult;
import com.pickong.placeimport.application.dto.GeocodedLocation;
import com.pickong.placeimport.application.dto.ImportCandidate;
import com.pickong.placeimport.application.dto.ImportPlace;
import com.pickong.placeimport.application.port.out.AddressGeocodePort;
import com.pickong.placeimport.domain.policy.CandidateDeduplicationPolicy;
import com.pickong.placeimport.domain.policy.CandidateMatchPolicy;
import com.pickong.placeimport.domain.vo.ExtractedCandidate;
import com.pickong.placeimport.domain.vo.MatchResult;
import com.pickong.placeimport.domain.vo.PlaceOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 추출한 후보를 우리 DB의 공개 장소와 맞춥니다(MATCH 단계). 후보마다 place 모듈에서 이름으로 장소를 찾고,
 * 일치도 · 확인 필요는 {@link CandidateMatchPolicy}, 같은 장소 중복은 {@link CandidateDeduplicationPolicy}가 정합니다.
 * <p>우리 DB에서 확인되지 않았고 주소가 있는 후보만 주소를 좌표로 바꿉니다({@link AddressGeocodePort}). 이미 있는 장소는
 * 그 장소와 좌표를 그대로 쓰므로 바꾸지 않고, 중복 후보도 처음 나온 후보만 바꿉니다. 바꾸지 못해도 후보는 그대로 둡니다.
 */
class ImportCandidateMatcher {

    private static final Logger log = LoggerFactory.getLogger(ImportCandidateMatcher.class);

    /** 후보 하나에 맞춰 볼 장소 수 */
    static final int SEARCH_LIMIT = 20;

    /** 작업 하나에서 좌표로 바꿀 최대 후보 수 (좌표 API 호출 한도를 지키고 작업이 너무 길어지지 않게) */
    static final int MAX_GEOCODES = 15;

    private final PlaceSearchUseCase places;
    private final AddressGeocodePort geocoder;

    ImportCandidateMatcher(PlaceSearchUseCase places, AddressGeocodePort geocoder) {
        this.places = places;
        this.geocoder = geocoder;
    }

    List<ImportCandidate> match(List<ExtractedCandidate> extracted) {
        List<Matched> matched = new ArrayList<>(extracted.size());
        for (int i = 0; i < extracted.size(); i++) {
            ExtractedCandidate candidate = extracted.get(i);
            Map<String, ImportPlace> found = new LinkedHashMap<>();
            for (PlaceSearchItem item : places.searchByName(candidate.name(), SEARCH_LIMIT)) {
                found.putIfAbsent(item.publicId().toString(), ImportPlace.from(item));
            }
            List<PlaceOption> options = found.values().stream()
                    .map(p -> new PlaceOption(p.id(), p.name(), p.address(), p.region()))
                    .toList();
            matched.add(new Matched("c" + (i + 1), candidate, CandidateMatchPolicy.match(candidate, options), found));
        }

        List<String> duplicates = CandidateDeduplicationPolicy.duplicateOf(matched.stream()
                .map(m -> new CandidateDeduplicationPolicy.Item(m.tempId(), m.result().matchedId(), m.candidate().name()))
                .toList());

        List<ImportCandidate> result = new ArrayList<>(matched.size());
        int geocoded = 0;
        for (int i = 0; i < matched.size(); i++) {
            Matched m = matched.get(i);
            MatchResult r = m.result();
            GeocodedLocation location = null;
            if (r.needsReview() && duplicates.get(i) == null && m.candidate().address() != null && geocoded < MAX_GEOCODES) {
                geocoded++;
                location = geocode(m.candidate().address());
            }
            result.add(new ImportCandidate(
                    m.tempId(),
                    m.candidate().name(),
                    m.candidate().address() != null ? m.candidate().address() : m.candidate().region(),
                    m.candidate().evidence(),
                    r.matchedId() == null ? null : m.places().get(r.matchedId()),
                    r.alternativeIds().stream().map(m.places()::get).toList(),
                    r.confidence(),
                    r.needsReview(),
                    duplicates.get(i),
                    location));
        }
        return result;
    }

    private GeocodedLocation geocode(String address) {
        GeocodeResult result;
        try {
            result = geocoder.geocode(address);
        } catch (RuntimeException e) {
            // 좌표는 덤이라 실패해도 후보는 그대로 두고 사용자가 지도에서 직접 지정합니다.
            log.warn("주소 좌표 변환 실패", e);
            return null;
        }
        return result != null && result.status() == GeocodeResult.Status.FOUND
                ? new GeocodedLocation(result.point().latitude(), result.point().longitude(), result.roadAddress())
                : null;
    }

    private record Matched(String tempId, ExtractedCandidate candidate, MatchResult result, Map<String, ImportPlace> places) {
    }
}
