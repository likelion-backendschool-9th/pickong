package com.pickong.placeimport.adapter.out.persistence;

import com.pickong.placeimport.application.dto.ExtractionRun;
import com.pickong.placeimport.application.port.out.ExtractionRunPort;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** import_extraction_runs 추가. */
@Component
public class ExtractionRunPersistenceAdapter implements ExtractionRunPort {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public ExtractionRunPersistenceAdapter(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public void record(ExtractionRun run) {
        jdbc.update("""
                INSERT INTO import_extraction_runs (import_job_id, provider, model, prompt_version, status,
                                                    candidate_count, input_tokens, output_tokens, cost_usd,
                                                    duration_ms, error_code, raw_response, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                run.jobId(), run.extractor().provider(), run.extractor().model(), run.extractor().promptVersion(),
                run.succeeded() ? "SUCCEEDED" : "FAILED",
                run.candidateCount(), run.inputTokens(), run.outputTokens(), run.costUsd(),
                (int) Math.min(run.durationMs(), Integer.MAX_VALUE), run.errorCode(), run.rawResponse(),
                OffsetDateTime.now(clock));
    }
}
