-- 운영 데모 시드 삭제. ops-demo-seed.sql 이 넣은 데이터를 지웁니다. Flyway 마이그레이션이 아닙니다.
--
-- 어떻게 찾는지
--   데모 회원 50명: 카카오 식별자 seed-kakao-% 48명, 탈퇴가 끝난 2명은 시드가 이메일과 카카오 연결을 지웠으므로
--   "탈퇴 상태, 이메일 없음, 아이디 deleted_{id}, updated_at 이 시드 실행 시각(T)과 같음"으로 찾습니다.
--   T 는 데모 회원 48명의 updated_at 중 가장 많은 값입니다. 정확히 50명이 아니면 아무것도 지우지 않고 멈춥니다.
--   그 밖의 행은 데모 회원, 데모 글, 데모 컬렉션, 데모 장소, 주문번호 seed-ops-%에 걸린 것만 지웁니다.
--
-- 진행 순서
--   1. 미리 보기를 실행합니다(아무것도 지우지 않음). 실제 회원이 데모 데이터를 참조하면 그 목록을 보여 주고 멈춥니다.
--      목록을 보고 정리한 뒤 다시 미리 보기를 실행합니다. 참조가 없으면 지울 행 수만 보여 줍니다.
--   2. DB 백업을 받습니다.
--   3. CONFIRM=ops-demo-delete 로 실제 삭제합니다. 한 트랜잭션이라 전부 지우거나, 하나라도 걸리면 전부 취소됩니다.
--   4. 커밋 직전에 데모 행이 남았는지 다시 세어 보고, 남았으면 전부 취소합니다.
--
-- 실제 회원 참조는 세 가지로 나눠 보여 줍니다. 실제 회원 데이터는 이 스크립트가 지우지 않습니다.
--   PAYMENT  실제 회원이 데모 컬렉션을 결제함. 항상 멈춥니다. 환불과 결제 기록 처리를 팀이 정한 뒤 진행합니다.
--   ACTIVITY 실제 회원과 데모 회원 사이의 팔로우, 좋아요, 북마크, 댓글, 알림, 차단, 대화, 신고.
--            항상 멈춥니다. 앱에서 그 회원이 직접 취소하면(언팔로우, 좋아요 취소 등) 카운트도 함께 맞춰집니다.
--   LINK     실제 회원의 저장 장소, 컬렉션, 구매 스냅샷, 글, 일정, 제보가 데모 장소나 데모 컬렉션, 데모 글을 담음.
--            기본은 멈춥니다. detach=1(REAL_LINKS=detach)이면 그 데모 장소만 지우지 않고 소유자(owner_id)를 비워 남기고,
--            저장 장소의 원본 컬렉션, 원본 글 연결은 외래키(ON DELETE SET NULL)대로 비워집니다. 나머지 데모 데이터는 지웁니다.
--
-- ops-demo-seed-extra.sql 이 넣은 데이터(등급 우수 프로, 자동 마감 기록, 제목이 같은 VOC 개선 과제 6건)도 함께 지웁니다.
--   발표 중 관리자가 만든 다른 개선 과제에 데모 문의만 연결했으면 문의만 지우고 과제는 남깁니다.
--   외래키 오류는 없지만 연결된 문의가 없는 과제가 되므로, 필요 없으면 관리자 화면에서 따로 정리합니다.
--
-- 시퀀스(id 번호)는 되돌리지 않습니다. API 사용량은 시드가 넣은 행이 시드 이후 바뀌지 않았을 때만
-- (updated_at 과 호출 수가 시드 값 그대로) 그 날짜, 그 달의 행을 지웁니다. 바뀌었으면 건드리지 않고 알려 줍니다.
--
-- 실행 전에 DB 백업을 받으세요. 예: docker compose -f compose.prod.yml exec -T db pg_dump -U pickong -Fc pickong > pickong-before-demo-delete.dump
-- 되돌릴 때: 운영 DB에 바로 pg_restore --clean 하지 않습니다. 백업 이후 생긴 실제 데이터까지 덮어쓰기 때문입니다.
--   임시 DB를 만들어 덤프를 복원하고, 필요한 행만 비교해 운영 DB로 옮깁니다.
--   예: createdb -U pickong pickong_restore && pg_restore -U pickong -d pickong_restore pickong-before-demo-delete.dump

\if :{?apply}
\else
\set apply 0
\endif
\if :{?detach}
\else
\set detach 0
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
    OR (target_type = 'USER'    AND target_id IN (SELECT id FROM del_user))
    OR (target_type = 'COLLECTION' AND target_id IN (SELECT id FROM del_collection));

-- 3. 실제 회원 참조 확인. 데모가 아닌 행이 데모 행을 가리키면 여기 모읍니다.
CREATE TEMP TABLE real_ref (kind text, tbl text, row_id bigint, user_id bigint, demo_place_id bigint) ON COMMIT DROP;

-- PAYMENT: 실제 회원의 결제와 구매
INSERT INTO real_ref (kind, tbl, row_id, user_id)
SELECT 'PAYMENT', 'collection_purchases', id, user_id FROM collection_purchases
 WHERE id IN (SELECT id FROM del_purchase) AND user_id NOT IN (SELECT id FROM del_user);
INSERT INTO real_ref (kind, tbl, row_id, user_id)
SELECT 'PAYMENT', 'payments', id, user_id FROM payments
 WHERE id IN (SELECT id FROM del_payment) AND user_id NOT IN (SELECT id FROM del_user);

-- LINK: 실제 데이터가 데모 장소, 데모 컬렉션, 데모 글을 담음
INSERT INTO real_ref
SELECT 'LINK', 'saved_places', s.id, s.user_id, CASE WHEN s.place_id IN (SELECT id FROM del_place) THEN s.place_id END
  FROM saved_places s
 WHERE s.user_id NOT IN (SELECT id FROM del_user)
   AND (s.place_id IN (SELECT id FROM del_place)
        OR s.source_collection_id IN (SELECT id FROM del_collection)
        OR s.source_feed_id IN (SELECT id FROM del_feed));
INSERT INTO real_ref
SELECT 'LINK', 'collection_places', cp.id, c.owner_id, cp.place_id
  FROM collection_places cp JOIN collections c ON c.id = cp.collection_id
 WHERE cp.collection_id NOT IN (SELECT id FROM del_collection) AND cp.place_id IN (SELECT id FROM del_place);
INSERT INTO real_ref
SELECT 'LINK', 'collection_version_places', vp.id, c.owner_id, vp.place_id
  FROM collection_version_places vp
  JOIN collection_versions v ON v.id = vp.version_id
  JOIN collections c ON c.id = v.collection_id
 WHERE v.collection_id NOT IN (SELECT id FROM del_collection) AND vp.place_id IN (SELECT id FROM del_place);
INSERT INTO real_ref
SELECT 'LINK', 'feed_places', fp.feed_id, f.user_id, fp.place_id
  FROM feed_places fp JOIN feeds f ON f.id = fp.feed_id
 WHERE fp.feed_id NOT IN (SELECT id FROM del_feed) AND fp.place_id IN (SELECT id FROM del_place);
INSERT INTO real_ref
SELECT 'LINK', 'feed_notes', n.feed_id, f.user_id, n.place_id
  FROM feed_notes n JOIN feeds f ON f.id = n.feed_id
 WHERE n.feed_id NOT IN (SELECT id FROM del_feed) AND n.place_id IN (SELECT id FROM del_place);
INSERT INTO real_ref
SELECT 'LINK', 'plan_items', i.id, pl.user_id, i.place_id
  FROM plan_items i JOIN plans pl ON pl.id = i.plan_id
 WHERE pl.user_id NOT IN (SELECT id FROM del_user) AND i.place_id IN (SELECT id FROM del_place);
INSERT INTO real_ref
SELECT 'LINK', 'place_submissions', ps.id, ps.submitter_user_id, ps.place_id
  FROM place_submissions ps
 WHERE ps.submitter_user_id NOT IN (SELECT id FROM del_user) AND ps.place_id IN (SELECT id FROM del_place);
INSERT INTO real_ref
SELECT 'LINK', 'places(copied_from_place_id)', p.id, p.owner_id, p.copied_from_place_id
  FROM places p
 WHERE p.id NOT IN (SELECT id FROM del_place) AND p.copied_from_place_id IN (SELECT id FROM del_place);

-- ACTIVITY: 실제 회원과 데모 회원 사이의 활동. 한쪽만 데모인 행
INSERT INTO real_ref (kind, tbl, row_id, user_id)
SELECT 'ACTIVITY', 'follows', NULL,
       CASE WHEN follower_id IN (SELECT id FROM del_user) THEN followee_id ELSE follower_id END
  FROM follows
 WHERE (follower_id IN (SELECT id FROM del_user)) <> (followee_id IN (SELECT id FROM del_user));
INSERT INTO real_ref (kind, tbl, row_id, user_id)
SELECT 'ACTIVITY', 'user_blocks', NULL,
       CASE WHEN blocker_id IN (SELECT id FROM del_user) THEN blocked_id ELSE blocker_id END
  FROM user_blocks
 WHERE (blocker_id IN (SELECT id FROM del_user)) <> (blocked_id IN (SELECT id FROM del_user));
INSERT INTO real_ref (kind, tbl, row_id, user_id)
SELECT 'ACTIVITY', 'feed_likes', l.feed_id, CASE WHEN l.user_id IN (SELECT id FROM del_user) THEN f.user_id ELSE l.user_id END
  FROM feed_likes l JOIN feeds f ON f.id = l.feed_id
 WHERE (l.user_id IN (SELECT id FROM del_user)) <> (l.feed_id IN (SELECT id FROM del_feed));
INSERT INTO real_ref (kind, tbl, row_id, user_id)
SELECT 'ACTIVITY', 'feed_bookmarks', b.feed_id, CASE WHEN b.user_id IN (SELECT id FROM del_user) THEN f.user_id ELSE b.user_id END
  FROM feed_bookmarks b JOIN feeds f ON f.id = b.feed_id
 WHERE (b.user_id IN (SELECT id FROM del_user)) <> (b.feed_id IN (SELECT id FROM del_feed));
INSERT INTO real_ref (kind, tbl, row_id, user_id)
SELECT 'ACTIVITY', 'comments', c.id, CASE WHEN c.user_id IN (SELECT id FROM del_user) THEN f.user_id ELSE c.user_id END
  FROM comments c JOIN feeds f ON f.id = c.feed_id
 WHERE (c.user_id IN (SELECT id FROM del_user)) <> (c.feed_id IN (SELECT id FROM del_feed));
INSERT INTO real_ref (kind, tbl, row_id, user_id)
SELECT 'ACTIVITY', 'comment_likes', l.comment_id, CASE WHEN l.user_id IN (SELECT id FROM del_user) THEN c.user_id ELSE l.user_id END
  FROM comment_likes l JOIN comments c ON c.id = l.comment_id
 WHERE (l.user_id IN (SELECT id FROM del_user)) <> (l.comment_id IN (SELECT id FROM del_comment));
INSERT INTO real_ref (kind, tbl, row_id, user_id)
SELECT 'ACTIVITY', 'notifications', id, CASE WHEN user_id IN (SELECT id FROM del_user) THEN actor_id ELSE user_id END
  FROM notifications
 WHERE actor_id IS NOT NULL AND (user_id IN (SELECT id FROM del_user)) <> (actor_id IN (SELECT id FROM del_user));
INSERT INTO real_ref (kind, tbl, row_id, user_id)
SELECT 'ACTIVITY', 'conversation_members', m.conversation_id, m.user_id
  FROM conversation_members m
 WHERE m.user_id NOT IN (SELECT id FROM del_user)
   AND EXISTS (SELECT 1 FROM conversation_members d
                WHERE d.conversation_id = m.conversation_id AND d.user_id IN (SELECT id FROM del_user));
INSERT INTO real_ref (kind, tbl, row_id, user_id)
SELECT 'ACTIVITY', 'reports', id, reporter_id FROM reports
 WHERE id IN (SELECT id FROM del_report) AND reporter_id NOT IN (SELECT id FROM del_user);

SELECT EXISTS (SELECT 1 FROM real_ref) AS has_real_ref \gset
\if :has_real_ref
\echo '실제 회원이 참조하는 데모 데이터가 있습니다. 실제 회원 데이터는 지우지 않습니다.'
SELECT kind AS "종류", tbl AS "테이블", count(*) AS "행 수",
       array_agg(DISTINCT user_id ORDER BY user_id) AS "실제 회원 id",
       array_agg(DISTINCT demo_place_id ORDER BY demo_place_id) FILTER (WHERE demo_place_id IS NOT NULL) AS "데모 장소 id"
  FROM real_ref GROUP BY kind, tbl ORDER BY kind, tbl;
\endif

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM real_ref WHERE kind = 'PAYMENT') THEN
        RAISE EXCEPTION '실제 회원이 데모 컬렉션을 결제했습니다(PAYMENT). 환불과 결제 기록 처리를 팀이 정한 뒤 다시 실행하세요.';
    END IF;
    IF EXISTS (SELECT 1 FROM real_ref WHERE kind = 'ACTIVITY') THEN
        RAISE EXCEPTION '실제 회원과 데모 회원 사이의 활동이 있습니다(ACTIVITY). 앱에서 취소한 뒤 다시 실행하세요.';
    END IF;
END $$;

\if :detach
-- 실제 데이터가 담은 데모 장소는 지우지 않고 소유자만 비워 남깁니다
CREATE TEMP TABLE keep_place ON COMMIT DROP AS
SELECT DISTINCT demo_place_id AS id FROM real_ref WHERE kind = 'LINK' AND demo_place_id IS NOT NULL;
DELETE FROM del_place WHERE id IN (SELECT id FROM keep_place);
WITH d AS (UPDATE places SET owner_id = NULL WHERE id IN (SELECT id FROM keep_place) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'places(소유자 비우고 남김)', count(*) FROM d;
\else
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM real_ref WHERE kind = 'LINK') THEN
        RAISE EXCEPTION '실제 데이터가 데모 장소, 컬렉션, 글을 담고 있습니다(LINK). 정리하거나 REAL_LINKS=detach 로 다시 실행하세요.';
    END IF;
END $$;
\endif

-- 4. 삭제. 자식 테이블부터 지웁니다. 각 줄은 지운 행 수를 del_log 에 남깁니다.

-- 관리자 작업 기록: 데모 대상에 붙은 것과 데모가 넣은 접속 기록(문서용 IP 203.0.113.10, 시드가 정한 이벤트와 시각)
WITH d AS (
    DELETE FROM admin_action_logs
     WHERE source_report_id IN (SELECT id FROM del_report)
        OR (target_type = 'PURCHASE'   AND target_id IN (SELECT id FROM del_purchase))
        OR (target_type = 'SETTLEMENT' AND target_id IN (SELECT id FROM del_settlement))
        OR (target_type = 'FEED'       AND target_id IN (SELECT id FROM del_feed))
        OR (target_type = 'COMMENT'    AND target_id IN (SELECT id FROM del_comment))
        OR (target_type = 'USER'       AND target_id IN (SELECT id FROM del_user))
        OR (target_type = 'COLLECTION' AND target_id IN (SELECT id FROM del_collection))
        OR (target_type = 'PLACE'      AND target_id IN (SELECT id FROM del_place))
        OR (target_type = 'REPORT'     AND target_id IN (SELECT id FROM del_report))
        OR (target_type = 'CREATOR'    AND target_id IN (SELECT id FROM del_creator))
        OR (target_type = 'CREATOR_APPLICATION'
            AND target_id IN (SELECT id FROM creator_applications WHERE user_id IN (SELECT id FROM del_user)))
        OR (target_type = 'INQUIRY'
            AND target_id IN (SELECT id FROM user_inquiries WHERE user_id IN (SELECT id FROM del_user)))
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'admin_action_logs', count(*) FROM d;
WITH d AS (
    DELETE FROM admin_access_logs a
     USING del_meta m
     WHERE a.ip = '203.0.113.10'
       AND (a.event, a.created_at) IN (
            ('LOGIN_FAILURE', m.t - interval '2 days'),
            ('LOGIN_SUCCESS', m.t - interval '2 days' + interval '4 minutes'),
            ('LOGOUT', m.t - interval '1 day'))
    RETURNING 1
)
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
-- 별점은 구매자만 남기므로 실제 회원 별점이 있으면 3번 PAYMENT 에서 이미 멈춤
WITH d AS (DELETE FROM collection_ratings
            WHERE collection_id IN (SELECT id FROM del_collection) OR user_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'collection_ratings', count(*) FROM d;
WITH d AS (DELETE FROM collection_purchases WHERE id IN (SELECT id FROM del_purchase) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'collection_purchases', count(*) FROM d;
WITH d AS (DELETE FROM creator_settlements WHERE id IN (SELECT id FROM del_settlement) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'creator_settlements', count(*) FROM d;
WITH d AS (DELETE FROM payments WHERE id IN (SELECT id FROM del_payment) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'payments', count(*) FROM d;

-- 컬렉션
-- 컬렉션 버전은 수정과 삭제를 막는 트리거(collection_immutable_*)가 있습니다. 데모 컬렉션의 버전만 지우려고
-- (실제 컬렉션 버전이 데모 장소를 담았으면 3번에서 이미 멈췄거나, detach 면 그 장소를 남깁니다)
-- 이 트랜잭션 안에서만 끄고 바로 다시 켭니다. 롤백하면 원래대로입니다.
ALTER TABLE collection_version_places DISABLE TRIGGER collection_immutable_version_places;
ALTER TABLE collection_versions DISABLE TRIGGER collection_immutable_versions;
WITH d AS (
    DELETE FROM collection_version_places
     WHERE version_id IN (SELECT id FROM collection_versions WHERE collection_id IN (SELECT id FROM del_collection))
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'collection_version_places', count(*) FROM d;
WITH d AS (DELETE FROM collection_versions WHERE collection_id IN (SELECT id FROM del_collection) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'collection_versions', count(*) FROM d;
ALTER TABLE collection_versions ENABLE TRIGGER collection_immutable_versions;
ALTER TABLE collection_version_places ENABLE TRIGGER collection_immutable_version_places;
WITH d AS (
    DELETE FROM collection_places
     WHERE collection_id IN (SELECT id FROM del_collection)
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'collection_places', count(*) FROM d;
WITH d AS (
    DELETE FROM saved_places
     WHERE user_id IN (SELECT id FROM del_user)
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
     WHERE submitter_user_id IN (SELECT id FROM del_user)
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'place_submissions', count(*) FROM d;
WITH d AS (DELETE FROM places WHERE id IN (SELECT id FROM del_place) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'places', count(*) FROM d;

-- 회원에 매달린 것
WITH d AS (DELETE FROM follows WHERE follower_id IN (SELECT id FROM del_user) OR followee_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'follows', count(*) FROM d;
-- VOC 개선 과제: 추가 시드가 만든 6건 중, 연결된 문의가 데모 문의뿐인 과제만 지움(제목으로 식별). 실제 문의가 하나라도 연결된 과제는 남김
CREATE TEMP TABLE del_improvement ON COMMIT DROP AS
SELECT v.id FROM voc_improvements v
 WHERE v.title IN ('결제 직후 구매한 컬렉션이 목록에 바로 보이게 하기', '탈퇴 신청 후 글과 댓글이 지워지는 시점 안내 추가',
                   '지도에서 장소 위치 오류를 바로 제보하는 버튼', '컬렉션 환불 가능 기간과 조건을 구매 전 화면에 표시',
                   '댓글 입력창을 눌러도 화면이 확대되지 않게 하기(iOS)', '알림 종류별로 끄고 켜는 설정')
   AND NOT EXISTS (SELECT 1 FROM user_inquiries i
                    WHERE i.improvement_id = v.id AND i.user_id NOT IN (SELECT id FROM del_user));
WITH d AS (DELETE FROM user_inquiries WHERE user_id IN (SELECT id FROM del_user) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'user_inquiries', count(*) FROM d;
WITH d AS (DELETE FROM voc_improvements WHERE id IN (SELECT id FROM del_improvement) RETURNING 1)
INSERT INTO del_log (tbl, n) SELECT 'voc_improvements', count(*) FROM d;
-- 자동 마감 완료 기록과 크리에이터 등급: 추가 시드가 한 트랜잭션에서 같은 시각(now())으로 넣었으므로 등급 생성 시각으로 식별함
-- 등급은 남은 크리에이터가 쓰고 있으면 지우지 않음
WITH d AS (
    DELETE FROM settlement_auto_runs
     WHERE completed_at IN (SELECT created_at FROM creator_grades WHERE name IN ('우수', '프로'))
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'settlement_auto_runs', count(*) FROM d;
WITH d AS (
    DELETE FROM creator_grades g
     WHERE g.name IN ('우수', '프로')
       AND NOT EXISTS (SELECT 1 FROM creators c WHERE c.grade_id = g.id)
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'creator_grades', count(*) FROM d;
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

-- API 사용량: 시드가 넣은 행이 그대로일 때만(달 집계의 updated_at 이 시드 시각, 호출 수가 시드 값) 그 달과 그날 행을 지웁니다.
-- 시드가 기존 집계가 있어 건너뛰었거나, 시드 이후 실제 호출이 더해졌으면 조건에 맞지 않아 건드리지 않습니다.
CREATE TEMP TABLE del_api ON COMMIT DROP AS
SELECT u.api_id, u.year_month, x.calls, m.seed_day
  FROM api_usage_months u, del_meta m,
       (VALUES ('gemini', 11, 1), ('kakao-walk', 5, 0)) AS x(api_id, calls, failed)
 WHERE u.api_id = x.api_id AND u.year_month = to_char(m.seed_day, 'YYYY-MM')
   AND u.updated_at = m.t AND u.call_count = x.calls AND u.failed_count = x.failed;
WITH d AS (
    DELETE FROM api_usage_days u USING del_api a
     WHERE u.api_id = a.api_id AND u.usage_date = a.seed_day AND u.call_count = a.calls
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'api_usage_days', count(*) FROM d;
WITH d AS (
    DELETE FROM api_usage_months u USING del_api a
     WHERE u.api_id = a.api_id AND u.year_month = a.year_month
    RETURNING 1
) INSERT INTO del_log (tbl, n) SELECT 'api_usage_months', count(*) FROM d;
SELECT coalesce(string_agg(x.api_id, ', '), '') AS api_left
  FROM (VALUES ('gemini'), ('kakao-walk')) AS x(api_id)
 WHERE x.api_id NOT IN (SELECT api_id FROM del_api)
   AND EXISTS (SELECT 1 FROM api_usage_months u, del_meta m
                WHERE u.api_id = x.api_id AND u.year_month = to_char(m.seed_day, 'YYYY-MM')) \gset
SELECT :'api_left' <> '' AS has_api_left \gset
\if :has_api_left
\echo 'API 사용량은 시드 이후 바뀌었거나 시드가 넣지 않은 집계라 건드리지 않았습니다:' :api_left
\endif

-- 5. 검증: 데모 행이 남았으면 전부 취소합니다
DO $$
DECLARE
    v_left text;
BEGIN
    SELECT string_agg(tbl || ' ' || n, ', ') INTO v_left FROM (
        SELECT 'users' AS tbl, count(*) AS n FROM users WHERE id IN (SELECT id FROM del_user)
        UNION ALL SELECT 'user_social_accounts(seed-kakao)', count(*) FROM user_social_accounts
                   WHERE provider = 'KAKAO' AND provider_id LIKE 'seed-kakao-%'
        UNION ALL SELECT 'feeds', count(*) FROM feeds WHERE id IN (SELECT id FROM del_feed)
        UNION ALL SELECT 'comments', count(*) FROM comments WHERE id IN (SELECT id FROM del_comment)
        UNION ALL SELECT 'collections', count(*) FROM collections WHERE id IN (SELECT id FROM del_collection)
        UNION ALL SELECT 'places', count(*) FROM places WHERE id IN (SELECT id FROM del_place)
        UNION ALL SELECT 'collection_ratings', count(*) FROM collection_ratings
                   WHERE collection_id IN (SELECT id FROM del_collection) OR user_id IN (SELECT id FROM del_user)
        UNION ALL SELECT 'payments(seed-ops)', count(*) FROM payments WHERE order_id LIKE 'seed-ops-%'
        UNION ALL SELECT 'creator_settlements', count(*) FROM creator_settlements WHERE id IN (SELECT id FROM del_settlement)
        UNION ALL SELECT 'reports', count(*) FROM reports WHERE id IN (SELECT id FROM del_report)
        UNION ALL SELECT 'daily_visits(데모 방문자)', count(*) FROM daily_visits
                   WHERE visitor_id::text LIKE '00000000-0000-4000-8000-%'
    ) c WHERE n > 0;
    IF v_left IS NOT NULL THEN
        RAISE EXCEPTION '삭제 후에도 데모 행이 남았습니다: %. 아무것도 지우지 않습니다.', v_left;
    END IF;
END $$;

SELECT tbl AS "테이블", n AS "지운 행" FROM del_log WHERE n > 0 ORDER BY seq;

\if :apply
COMMIT;
\echo '삭제를 확정했습니다.'
\else
ROLLBACK;
\echo '미리 보기입니다. 아무것도 지우지 않았습니다. 지우려면 CONFIRM=ops-demo-delete 를 붙여 실행하세요.'
\endif
