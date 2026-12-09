-- 운영 데모 시드 삭제. ops-demo-seed.sql 이 넣은 데이터를 지웁니다. Flyway 마이그레이션이 아닙니다.
--
-- 어떻게 찾는지
--   데모 회원 50명: 카카오 식별자 seed-kakao-% 48명, 탈퇴가 끝난 2명은 시드가 이메일과 카카오 연결을 지웠으므로
--   "탈퇴 상태, 이메일 없음, 아이디 deleted_{id}, updated_at 이 시드 실행 시각(T)과 같음"으로 찾습니다.
--   T 는 데모 회원 48명의 updated_at 중 가장 많은 값입니다. 정확히 50명이 아니면 아무것도 지우지 않고 멈춥니다.
--   그 밖의 행은 데모 회원, 데모 글, 데모 컬렉션, 데모 장소, 주문번호 seed-ops-%에 걸린 것만 지웁니다.
--
-- 기본은 미리 보기입니다. 지울 행 수를 보여 주고 되돌립니다. apply=1 일 때만 지웁니다.
--   bash backend/scripts/ops-demo-delete.sh            (미리 보기)
--   CONFIRM=ops-demo-delete bash backend/scripts/ops-demo-delete.sh   (실제 삭제)
--
-- 한 트랜잭션입니다. 지우다 외래키에 걸리면 아무것도 지우지 않습니다. 걸린 이유는 데모 이후에 실제 이용자가
-- 데모 데이터를 참조한 경우입니다(예: 데모 장소를 실제 글에 연결). 그 행을 먼저 정리한 뒤 다시 실행합니다.
--
-- 데모 이용 중에 데모 회원이 만든 행(좋아요, 댓글, 알림 등)은 회원, 글, 컬렉션에 매달린 것을 함께 지웁니다.
-- 시퀀스(id 번호)는 되돌리지 않습니다. api=1 을 주면 데모가 넣은 API 사용량(Gemini 11회 실패 1, 도보 5회)을 뺍니다.
--
-- 실행 전에 DB 백업을 받으세요. 예: docker compose -f compose.prod.yml exec -T db pg_dump -U pickong -Fc pickong > pickong-before-demo-delete.dump
-- 되돌릴 때: pg_restore 로 위 덤프를 복원합니다.

\if :{?apply}
\else
\set apply 0
\endif
\if :{?api}
\else
\set api 0
\endif

BEGIN;

-- 지운 행 수 기록
CREATE TEMP TABLE del_log (seq serial, tbl text, n bigint) ON COMMIT DROP;

-- 1. 데모 회원
CREATE TEMP TABLE del_user (id bigint PRIMARY KEY) ON COMMIT DROP;
INSERT INTO del_user
SELECT user_id FROM user_social_accounts
 WHERE provider = 'KAKAO' AND provider_id LIKE 'seed-kakao-%';

DO $$
DECLARE
    v_kakao integer := (SELECT count(*) FROM del_user);
BEGIN
    IF v_kakao = 0 THEN
        RAISE EXCEPTION '데모 회원(seed-kakao-%%)이 없습니다. 이미 지웠거나 데모 시드를 실행하지 않은 DB입니다.';
    END IF;
    IF v_kakao <> 48 THEN
        RAISE EXCEPTION '데모 카카오 회원이 48명이 아니라 %명입니다. 아무것도 지우지 않습니다.', v_kakao;
    END IF;
END $$;

-- 시드 실행 시각 T. 데모 회원 48명의 updated_at 중 가장 많은 값
CREATE TEMP TABLE del_meta ON COMMIT DROP AS
SELECT mode() WITHIN GROUP (ORDER BY u.updated_at) AS t,
       (mode() WITHIN GROUP (ORDER BY u.updated_at) AT TIME ZONE 'Asia/Seoul')::date AS seed_day
  FROM users u JOIN del_user d ON d.id = u.id;

-- 탈퇴가 끝난 데모 회원 2명
INSERT INTO del_user
SELECT u.id
  FROM users u, del_meta m
 WHERE u.status = 'WITHDRAWN' AND u.email IS NULL AND u.username = 'deleted_' || u.id
   AND u.updated_at = m.t
   AND u.id NOT IN (SELECT id FROM del_user);

DO $$
BEGIN
    IF (SELECT count(*) FROM del_user) <> 50 THEN
        RAISE EXCEPTION '데모 회원이 50명이 아니라 %명입니다(탈퇴 완료 회원 2명을 못 찾은 경우 포함). 아무것도 지우지 않습니다.',
            (SELECT count(*) FROM del_user);
    END IF;
END $$;

-- 2. 데모 데이터 집합
CREATE TEMP TABLE del_feed       (id bigint PRIMARY KEY) ON COMMIT DROP;
CREATE TEMP TABLE del_comment    (id bigint PRIMARY KEY) ON COMMIT DROP;
CREATE TEMP TABLE del_collection (id bigint PRIMARY KEY) ON COMMIT DROP;
CREATE TEMP TABLE del_place      (id bigint PRIMARY KEY) ON COMMIT DROP;
CREATE TEMP TABLE del_payment    (id bigint PRIMARY KEY) ON COMMIT DROP;
CREATE TEMP TABLE del_purchase   (id bigint PRIMARY KEY) ON COMMIT DROP;
CREATE TEMP TABLE del_settlement (id bigint PRIMARY KEY) ON COMMIT DROP;
CREATE TEMP TABLE del_creator    (id bigint PRIMARY KEY) ON COMMIT DROP;
CREATE TEMP TABLE del_report     (id bigint PRIMARY KEY) ON COMMIT DROP;

INSERT INTO del_feed SELECT id FROM feeds WHERE user_id IN (SELECT id FROM del_user);
INSERT INTO del_comment
SELECT id FROM comments
 WHERE user_id IN (SELECT id FROM del_user) OR feed_id IN (SELECT id FROM del_feed);
INSERT INTO del_collection SELECT id FROM collections WHERE owner_id IN (SELECT id FROM del_user);
-- 장소: 데모 회원이 만든 3곳과, 소유자 없이 시드 실행 시각에 만들어진 시스템 장소 1곳
INSERT INTO del_place
SELECT p.id FROM places p, del_meta m
 WHERE p.owner_id IN (SELECT id FROM del_user)
    OR (p.owner_id IS NULL AND p.source_type = 'SYSTEM' AND p.created_at = m.t);
INSERT INTO del_payment
SELECT id FROM payments
 WHERE order_id LIKE 'seed-ops-%' OR user_id IN (SELECT id FROM del_user);
INSERT INTO del_purchase
SELECT id FROM collection_purchases
 WHERE payment_id IN (SELECT id FROM del_payment)
    OR collection_id IN (SELECT id FROM del_collection)
    OR user_id IN (SELECT id FROM del_user)
    OR seller_id IN (SELECT id FROM del_user);
INSERT INTO del_settlement SELECT id FROM creator_settlements WHERE creator_id IN (SELECT id FROM del_user);
INSERT INTO del_creator SELECT id FROM creators WHERE user_id IN (SELECT id FROM del_user);
INSERT INTO del_report
SELECT id FROM reports
 WHERE reporter_id IN (SELECT id FROM del_user)
    OR (target_type = 'FEED'    AND target_id IN (SELECT id FROM del_feed))
    OR (target_type = 'COMMENT' AND target_id IN (SELECT id FROM del_comment))
    OR (target_type = 'USER'    AND target_id IN (SELECT id FROM del_user));

-- 3. 삭제. 자식 테이블부터 지웁니다. 각 줄은 지운 행 수를 del_log 에 남깁니다.

-- 관리자 작업 기록: 데모 대상에 붙은 것과 데모가 넣은 접속 기록(문서용 IP 203.0.113.10)
WITH d AS (
    DELETE FROM admin_action_logs
     WHERE source_report_id IN (SELECT id FROM del_report)
        OR (target_type = 'PURCHASE'   AND target_id IN (SELECT id FROM del_purchase))
        OR (target_type = 'SETTLEMENT' AND target_id IN (SELECT id FROM del_settlement))
        OR (target_type = 'FEED'       AND target_id IN (SELECT id FROM del_feed))
        OR (target_type = 'COMMENT'    AND target_id IN (SELECT id FROM del_comment))
        OR (target_type = 'USER'       AND target_id IN (SELECT id FROM del_user))
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'admin_action_logs', count(*) FROM d;
WITH d AS (DELETE FROM admin_access_logs WHERE ip = '203.0.113.10' RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'admin_access_logs', count(*) FROM d;

-- 정산, 환불, 구매, 결제
WITH d AS (
    DELETE FROM settlement_cancellation_adjustments
     WHERE settlement_id IN (SELECT id FROM del_settlement) OR purchase_id IN (SELECT id FROM del_purchase)
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'settlement_cancellation_adjustments', count(*) FROM d;
-- 정산 이벤트는 수정과 삭제를 막는 트리거(settlement_events_append_only)가 있습니다. 데모가 만든 가짜 이벤트만 지우려고
-- 이 트랜잭션 안에서만 트리거를 끄고 바로 다시 켭니다. 롤백하면 트리거는 원래대로입니다. 삭제 대상은 데모 정산에 속한 행뿐입니다.
ALTER TABLE settlement_events DISABLE TRIGGER settlement_events_append_only;
WITH d AS (DELETE FROM settlement_events WHERE settlement_id IN (SELECT id FROM del_settlement) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'settlement_events', count(*) FROM d;
ALTER TABLE settlement_events ENABLE TRIGGER settlement_events_append_only;
WITH d AS (DELETE FROM refunds WHERE payment_id IN (SELECT id FROM del_payment) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'refunds', count(*) FROM d;
WITH d AS (DELETE FROM collection_purchases WHERE id IN (SELECT id FROM del_purchase) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'collection_purchases', count(*) FROM d;
WITH d AS (DELETE FROM creator_settlements WHERE id IN (SELECT id FROM del_settlement) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'creator_settlements', count(*) FROM d;
WITH d AS (DELETE FROM payments WHERE id IN (SELECT id FROM del_payment) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'payments', count(*) FROM d;

-- 컬렉션
-- 컬렉션 버전은 수정과 삭제를 막는 트리거(collection_immutable_*)가 있습니다. 데모 컬렉션의 버전만 지우려고
-- 이 트랜잭션 안에서만 끄고 바로 다시 켭니다. 롤백하면 원래대로입니다.
ALTER TABLE collection_version_places DISABLE TRIGGER collection_immutable_version_places;
ALTER TABLE collection_versions DISABLE TRIGGER collection_immutable_versions;
WITH d AS (
    DELETE FROM collection_version_places
     WHERE version_id IN (SELECT id FROM collection_versions WHERE collection_id IN (SELECT id FROM del_collection))
        OR place_id IN (SELECT id FROM del_place)
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'collection_version_places', count(*) FROM d;
WITH d AS (DELETE FROM collection_versions WHERE collection_id IN (SELECT id FROM del_collection) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'collection_versions', count(*) FROM d;
ALTER TABLE collection_versions ENABLE TRIGGER collection_immutable_versions;
ALTER TABLE collection_version_places ENABLE TRIGGER collection_immutable_version_places;
WITH d AS (
    DELETE FROM collection_places
     WHERE collection_id IN (SELECT id FROM del_collection) OR place_id IN (SELECT id FROM del_place)
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'collection_places', count(*) FROM d;
WITH d AS (
    DELETE FROM saved_places
     WHERE user_id IN (SELECT id FROM del_user) OR place_id IN (SELECT id FROM del_place)
        OR source_collection_id IN (SELECT id FROM del_collection)
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'saved_places', count(*) FROM d;
WITH d AS (DELETE FROM collections WHERE id IN (SELECT id FROM del_collection) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'collections', count(*) FROM d;

-- 신고와 제재
WITH d AS (
    DELETE FROM user_sanctions
     WHERE user_id IN (SELECT id FROM del_user) OR source_report_id IN (SELECT id FROM del_report)
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'user_sanctions', count(*) FROM d;
WITH d AS (DELETE FROM reports WHERE id IN (SELECT id FROM del_report) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'reports', count(*) FROM d;

-- 크리에이터
WITH d AS (DELETE FROM creator_status_histories WHERE creator_id IN (SELECT id FROM del_creator) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'creator_status_histories', count(*) FROM d;
WITH d AS (DELETE FROM creators WHERE id IN (SELECT id FROM del_creator) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'creators', count(*) FROM d;
WITH d AS (DELETE FROM creator_applications WHERE user_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'creator_applications', count(*) FROM d;

-- 글과 댓글. 좋아요, 북마크, 장소 연결, 사진은 글에 매달려 함께 지워집니다.
WITH d AS (DELETE FROM comments WHERE id IN (SELECT id FROM del_comment) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'comments', count(*) FROM d;
WITH d AS (
    DELETE FROM feed_likes WHERE user_id IN (SELECT id FROM del_user) OR feed_id IN (SELECT id FROM del_feed) RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'feed_likes', count(*) FROM d;
WITH d AS (
    DELETE FROM feed_bookmarks WHERE user_id IN (SELECT id FROM del_user) OR feed_id IN (SELECT id FROM del_feed) RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'feed_bookmarks', count(*) FROM d;
WITH d AS (DELETE FROM feed_places WHERE feed_id IN (SELECT id FROM del_feed) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'feed_places', count(*) FROM d;
WITH d AS (DELETE FROM feeds WHERE id IN (SELECT id FROM del_feed) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'feeds', count(*) FROM d;

-- 장소와 제보
WITH d AS (
    DELETE FROM place_submissions
     WHERE submitter_user_id IN (SELECT id FROM del_user) OR place_id IN (SELECT id FROM del_place)
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'place_submissions', count(*) FROM d;
WITH d AS (DELETE FROM places WHERE id IN (SELECT id FROM del_place) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'places', count(*) FROM d;

-- 회원에 매달린 것
WITH d AS (DELETE FROM follows WHERE follower_id IN (SELECT id FROM del_user) OR followee_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'follows', count(*) FROM d;
WITH d AS (DELETE FROM user_inquiries WHERE user_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'user_inquiries', count(*) FROM d;
WITH d AS (DELETE FROM user_terms_agreements WHERE user_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'user_terms_agreements', count(*) FROM d;
WITH d AS (DELETE FROM user_social_accounts WHERE user_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'user_social_accounts', count(*) FROM d;
-- 데모 이용 중 생길 수 있는 로그인 토큰과 지도 설정
WITH d AS (DELETE FROM refresh_tokens WHERE user_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'refresh_tokens', count(*) FROM d;
WITH d AS (DELETE FROM user_category_pin_colors WHERE user_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'user_category_pin_colors', count(*) FROM d;
WITH d AS (DELETE FROM user_saved_pin_colors WHERE user_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'user_saved_pin_colors', count(*) FROM d;
WITH d AS (DELETE FROM user_map_category_settings WHERE user_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'user_map_category_settings', count(*) FROM d;

-- 방문 기록: 데모 방문자 uuid 는 00000000-0000-4000-8000-… 로 시작합니다. 실제 방문자는 무작위 uuid 입니다.
WITH d AS (
    DELETE FROM daily_visits
     WHERE visitor_id::text LIKE '00000000-0000-4000-8000-%' OR user_id IN (SELECT id FROM del_user)
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'daily_visits', count(*) FROM d;

WITH d AS (DELETE FROM users WHERE id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'users', count(*) FROM d;

-- 탈퇴 사유: 회원과 연결이 없어 값으로 찾습니다. 시드가 연속으로 넣은 5건 중 값이 유일한 두 건(MISSING_FEATURE, ETC)이
-- 기준이고, 그 id 앞뒤 범위 안에서 시드 값과 같은 행만 지웁니다. 실제 탈퇴 사유와 겹치지 않게 하려는 제한입니다.
WITH anchor AS (
    SELECT min(w.id) AS id
      FROM withdrawal_reasons w, del_meta m
     WHERE w.reason = 'MISSING_FEATURE' AND w.detail = '저장한 장소가 지도에서 빠져서'
       AND w.requested_on = m.seed_day - 40
), d AS (
    DELETE FROM withdrawal_reasons w
     USING anchor a, del_meta m
     WHERE w.id BETWEEN a.id - 2 AND a.id + 2
       AND (w.reason, w.detail IS NOT DISTINCT FROM NULL, w.requested_on) IN (
            ('RARELY_USED', true, m.seed_day - 16),
            ('PRIVACY', true, m.seed_day - 22),
            ('OTHER_SERVICE', true, m.seed_day - 55))
       OR (w.id BETWEEN a.id - 2 AND a.id + 2 AND w.reason = 'MISSING_FEATURE' AND w.detail = '저장한 장소가 지도에서 빠져서'
           AND w.requested_on = m.seed_day - 40)
       OR (w.id BETWEEN a.id - 2 AND a.id + 2 AND w.reason = 'ETC' AND w.detail = '그냥 잘 안 열게 됨'
           AND w.requested_on = m.seed_day - 9)
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'withdrawal_reasons', count(*) FROM d;

-- API 사용량은 api=1 일 때만 뺍니다. 시드가 이번 달 집계가 이미 있어 건너뛰었다면 빼면 안 되므로 기본은 건드리지 않습니다.
\if :api
WITH d AS (
    UPDATE api_usage_days u
       SET call_count = greatest(u.call_count - x.calls, 0)
      FROM del_meta m, (VALUES ('gemini', 11), ('kakao-walk', 5)) AS x(api_id, calls)
     WHERE u.api_id = x.api_id AND u.usage_date = m.seed_day
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'api_usage_days(뺌)', count(*) FROM d;
WITH d AS (
    UPDATE api_usage_months u
       SET call_count = greatest(u.call_count - x.calls, 0),
           failed_count = greatest(u.failed_count - x.failed, 0)
      FROM del_meta m, (VALUES ('gemini', 11, 1), ('kakao-walk', 5, 0)) AS x(api_id, calls, failed)
     WHERE u.api_id = x.api_id AND u.year_month = to_char(m.seed_day, 'YYYY-MM')
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'api_usage_months(뺌)', count(*) FROM d;
DELETE FROM api_usage_days WHERE call_count = 0 AND api_id IN ('gemini', 'kakao-walk');
DELETE FROM api_usage_months WHERE call_count = 0 AND failed_count = 0 AND api_id IN ('gemini', 'kakao-walk');
\endif

SELECT tbl AS "테이블", n AS "지운 행" FROM del_log WHERE n > 0 ORDER BY seq;

\if :apply
COMMIT;
\echo '삭제를 확정했습니다.'
\else
ROLLBACK;
\echo '미리 보기입니다. 아무것도 지우지 않았습니다. 지우려면 CONFIRM=ops-demo-delete 를 붙여 실행하세요.'
\endif
