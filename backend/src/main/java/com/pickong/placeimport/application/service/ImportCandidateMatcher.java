package com.pickong.placeimport.application.service;

import com.pickong.place.application.dto.PlaceSearchItem;
import com.pickong.place.application.port.in.PlaceSearchUseCase;
import com.pickong.placeimport.application.dto.ImportCandidate;
import com.pickong.placeimport.application.dto.ImportPlace;
import com.pickong.placeimport.domain.policy.CandidateDeduplicationPolicy;
import com.pickong.placeimport.domain.policy.CandidateMatchPolicy;
import com.pickong.placeimport.domain.vo.ExtractedCandidate;
import com.pickong.placeimport.domain.vo.MatchResult;
import com.pickong.placeimport.domain.vo.PlaceOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 추출한 후보를 우리 DB의 공개 장소와 맞춥니다(MATCH 단계). 후보마다 place 모듈에서 이름으로 장소를 찾고,
 * 일치도 · 확인 필요는 {@link CandidateMatchPolicy}, 같은 장소 중복은 {@link CandidateDeduplicationPolicy}가 정합니다.
 */
class ImportCandidateMatcher {

    /** 후보 하나에 맞춰 볼 장소 수 */
    static final int SEARCH_LIMIT = 20;

    private final PlaceSearchUseCase places;

    ImportCandidateMatcher(PlaceSearchUseCase places) {
        this.places = places;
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
        for (int i = 0; i < matched.size(); i++) {
            Matched m = matched.get(i);
            MatchResult r = m.result();
            result.add(new ImportCandidate(
                    m.tempId(),
                    m.candidate().name(),
                    m.candidate().address() != null ? m.candidate().address() : m.candidate().region(),
                    m.candidate().evidence(),
                    r.matchedId() == null ? null : m.places().get(r.matchedId()),
                    r.alternativeIds().stream().map(m.places()::get).toList(),
                    r.confidence(),
                    r.needsReview(),
                    duplicates.get(i)));
        }
        return result;
    }

    private record Matched(String tempId, ExtractedCandidate candidate, MatchResult result, Map<String, ImportPlace> places) {
    }
}
