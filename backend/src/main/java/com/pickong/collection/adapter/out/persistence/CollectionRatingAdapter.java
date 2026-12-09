package com.pickong.collection.adapter.out.persistence;

import com.pickong.collection.application.dto.CollectionStats;
import com.pickong.collection.application.port.out.CollectionRatingPort;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** collection_ratings 읽기 · 쓰기. 구매 행은 잠그지 않습니다. */
@Component
public class CollectionRatingAdapter implements CollectionRatingPort {

    private final JdbcTemplate jdbc;

    public CollectionRatingAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Integer> findScore(long collectionId, long userId) {
        return jdbc.query("""
                SELECT score FROM collection_ratings WHERE collection_id = ? AND user_id = ?
                """, (rs, row) -> rs.getInt("score"), collectionId, userId).stream().findFirst();
    }

    @Override
    public void save(long collectionId, long userId, int score, OffsetDateTime at) {
        jdbc.update("""
                INSERT INTO collection_ratings (collection_id, user_id, score, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (collection_id, user_id)
                DO UPDATE SET score = EXCLUDED.score, updated_at = EXCLUDED.updated_at
                """, collectionId, userId, score, at, at);
    }

    @Override
    public void delete(long collectionId, long userId) {
        jdbc.update("DELETE FROM collection_ratings WHERE collection_id = ? AND user_id = ?", collectionId, userId);
    }

    @Override
    public CollectionStats stats(long collectionId) {
        return jdbc.queryForObject("""
                SELECT
                    (SELECT COUNT(*) FROM collection_purchases
                      WHERE collection_id = ? AND status = 'ACTIVE') AS sales_count,
                    (SELECT COUNT(*) FROM collection_ratings WHERE collection_id = ?) AS rating_count,
                    (SELECT ROUND(AVG(score)::numeric, 1) FROM collection_ratings WHERE collection_id = ?) AS rating_average
                """, (rs, row) -> new CollectionStats(rs.getBigDecimal("rating_average"), rs.getInt("rating_count"),
                rs.getLong("sales_count")), collectionId, collectionId, collectionId);
    }
}
