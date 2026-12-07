package com.pickong.terms.application.service;

import com.pickong.terms.application.dto.TermsOverview;
import com.pickong.terms.application.port.in.AdminTermsQueryUseCase;
import com.pickong.terms.application.port.out.AdminTermsQueryPort;
import com.pickong.terms.application.port.out.AdminTermsQueryPort.ValidCount;
import com.pickong.terms.application.port.out.AdminTermsQueryPort.VersionCount;
import com.pickong.terms.domain.vo.TermsType;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminTermsQueryService implements AdminTermsQueryUseCase {

    private final AdminTermsQueryPort terms;
    private final Clock clock;

    public AdminTermsQueryService(AdminTermsQueryPort terms, Clock clock) {
        this.terms = terms;
        this.clock = clock;
    }

    @Override
    public TermsOverview overview() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        Map<TermsType, List<TermsOverview.Version>> versions = new EnumMap<>(TermsType.class);
        for (VersionCount row : terms.versions()) {
            versions.computeIfAbsent(row.type(), type -> new ArrayList<>()).add(new TermsOverview.Version(
                    row.version(), row.title(), row.effectiveAt(), row.required(), row.requiresReconsent(),
                    row.contentUrl(), row.agreed()));
        }
        Map<TermsType, Long> valid = new EnumMap<>(TermsType.class);
        for (ValidCount row : terms.validAgreed(now)) {
            valid.put(row.type(), row.count());
        }
        List<TermsOverview.Type> types = new ArrayList<>();
        for (TermsType type : TermsType.values()) {
            List<TermsOverview.Version> rows = versions.get(type);
            if (rows == null) {
                continue;
            }
            types.add(new TermsOverview.Type(type, List.copyOf(rows), valid.getOrDefault(type, 0L)));
        }
        return new TermsOverview(now, terms.members(), List.copyOf(types));
    }
}
