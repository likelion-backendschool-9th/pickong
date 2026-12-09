-- 운영 데모 시드. Flyway 마이그레이션이 아닙니다.
-- 한 트랜잭션입니다. 이미 데모 회원이 있거나 같은 아이디가 있으면 아무것도 쓰지 않고 멈춥니다.
-- 회원 글과 이름에는 데모 표식을 넣지 않습니다. 발표가 끝나면 ops-demo-delete.sh 로 지웁니다.
-- 먼저 미리 보기로 지울 행 수를 확인하고, CONFIRM=ops-demo-delete 를 붙여 지웁니다. 실행 전 DB 백업을 받으세요.
-- 탈퇴 처리가 끝난 두 명은 이메일이 비고 아이디가 deleted_{id}가 되지만, 나머지 48명 이메일 때문에 다시 실행해도 멈춥니다.
--
-- 서버 (저장소 루트):
--   CONFIRM=ops-demo bash backend/scripts/ops-demo-seed.sh
--
-- 직접 (운영 compose):
--   docker compose -f compose.prod.yml exec -T db \
--     psql -U pickong -d pickong -v ON_ERROR_STOP=1 -f - \
--     < backend/scripts/ops-demo-seed.sql
--
-- 넣지 않는 것: 새 관리자, 비밀번호, 결제 대기 환불(승인 시 실제 PG 취소), IP 차단,
-- 정산 자동 마감 기록, 정산 계좌, 공지·약관 원문, 사진 파일.
-- 처리 이력은 대상 DB에 이미 있는 ACTIVE SUPER_ADMIN(없으면 OPERATOR)에 붙입니다.
-- 이 파일은 스스로 BEGIN 과 COMMIT 을 합니다. 반드시 ops-demo-seed.sh 처럼 새 psql 세션에서 파일 하나만 실행합니다.
-- 이미 열린 트랜잭션 안에서 실행하면 그 트랜잭션에 섞이므로 그렇게 실행하지 않습니다.
-- (트랜잭션 안인지 SQL로 확실히 알 방법이 없어 검사 대신 실행 방법을 셸 스크립트로 고정합니다.)

BEGIN;

CREATE TEMP TABLE seed_person (
    n            integer PRIMARY KEY,
    username     varchar(20) NOT NULL,
    display_name varchar(30) NOT NULL,
    region       varchar(20),
    bio          text
) ON COMMIT DROP;

-- n: 1 승인 크리에이터, 2 구매 유지, 3 환불 완료, 4 환불 거절, 5 심사 대기, 6 심사 거절,
-- 7~9 정지, 10 정지 해제, 11~12 탈퇴 진행, 13~14 탈퇴 완료(실행 끝에 익명화), 15~50 일반.
INSERT INTO seed_person (n, username, display_name, region, bio) VALUES
    (1,  'haneulp',  '박하늘', '서울 마포',   '비 온 다음 날만 다시 감'),
    (2,  'jiwonkk',  '김지원', '서울 마포',   NULL),
    (3,  'seojunn',  '이서준', '서울 성동',   NULL),
    (4,  'nayeonp',  '최나연', '서울 종로',   NULL),
    (5,  'minjaez',  '정민재', '서울 성동',   '성수 골목만 걷고 있음'),
    (6,  'soyeonc',  '한소연', '서울 성동',   NULL),
    (7,  'dohoonp',  '강도훈', '인천',        NULL),
    (8,  'harink',   '조하린', '서울 마포',   NULL),
    (9,  'taehyun',  '윤태현', '서울 강서',   NULL),
    (10, 'gyurim',   '오규리', '서울 용산',   NULL),
    (11, 'eunjip',   '배은지', '부산 해운대', NULL),
    (12, 'junhop',   '서준호', '대구',        NULL),
    (13, 'wdonea',   '문지호', '서울 관악',   NULL),
    (14, 'wdoneb',   '남세아', '성남',        NULL),
    (15, 'yunap',    '김유나', '서울 마포',   NULL),
    (16, 'minseo',   '박민서', '서울 성동',   NULL),
    (17, 'hoyun',    '이호윤', '서울 종로',   NULL),
    (18, 'daeun',    '최다은', '서울 마포',   NULL),
    (19, 'siwoo',    '정시우', '서울 영등포', NULL),
    (20, 'haein',    '한해인', '서울 성동',   NULL),
    (21, 'gunwoo',   '강건우', '서울 종로',   NULL),
    (22, 'seoa',     '조서아', '서울 마포',   NULL),
    (23, 'jihoo',    '윤지후', '서울 영등포', NULL),
    (24, 'yeeun',    '오예은', '서울 종로',   NULL),
    (25, 'taeho',    '배태호', '서울 성동',   NULL),
    (26, 'sua',      '서수아', '서울 마포',   NULL),
    (27, 'minwoo',   '문민우', '서울 종로',   NULL),
    (28, 'hayun',    '남하윤', '서울 영등포', NULL),
    (29, 'doyun',    '신도윤', '서울 마포',   NULL),
    (30, 'eunseo',   '권은서', '서울 성동',   NULL),
    (31, 'jian',     '황지안', '서울 용산',   NULL),
    (32, 'seojin',   '안서진', '서울 마포',   NULL),
    (33, 'woojin',   '송우진', '서울 성동',   NULL),
    (34, 'areum',    '홍아름', '서울 강서',   NULL),
    (35, 'taeyang',  '고태양', '서울 종로',   NULL),
    (36, 'nari',     '류나리', '분당',        NULL),
    (37, 'seungmin', '임승민', '일산',        NULL),
    (38, 'hyerin',   '백혜린', '수원',        NULL),
    (39, 'seongho',  '노성호', '서울 송파',   NULL),
    (40, 'mina',     '심미나', '서울 강남',   NULL),
    (41, 'donghyun', '양동현', '서울 광진',   NULL),
    (42, 'jihye',    '구지혜', '서울 동대문', NULL),
    (43, 'seungwoo', '차승우', '고양',        NULL),
    (44, 'boyoung',  '우보영', '서울 은평',   NULL),
    (45, 'jaeho',    '전재호', '서울 동작',   NULL),
    (46, 'sujin',    '하수진', '서울 서대문', NULL),
    (47, 'hyunwoo',  '유현우', '부천',        NULL),
    (48, 'eunbi',    '표은비', '서울 중구',   NULL),
    (49, 'taemin',   '마태민', '서울 성북',   NULL),
    (50, 'seoyeon',  '설서연', '안양',        NULL);

-- 글 20. 8은 나중에 숨기고, 9는 비공개. 나머지는 공개.
CREATE TEMP TABLE seed_feed (
    n         integer PRIMARY KEY,
    author_n  integer NOT NULL,
    visibility varchar(20) NOT NULL,
    hide      boolean NOT NULL,
    content   text NOT NULL
) ON COMMIT DROP;

INSERT INTO seed_feed (n, author_n, visibility, hide, content) VALUES
    (1,  1,  'PUBLIC',  false, '연남 골목 비 그친 뒤에 들어갔는데 창가가 습해서 안쪽으로 옮김. 아메리카노는 그냥 그렇고 빵은 이미 다 나감.'),
    (2,  1,  'PUBLIC',  false, '성수에서 사진 찍으려고 골랐던 골목인데 공사 가림막이 반을 가림. 컬렉션에는 가림막 있다고 적어두려고 넣음.'),
    (3,  1,  'PUBLIC',  false, '익선은 6시 넘으니 줄이었음. 칼국수 국물은 담백한데 면이 좀 불었고 웨이팅 20분.'),
    (4,  2,  'PUBLIC',  false, '연남 빵집 보고 갔는데 소금빵은 2시 전에 떨어짐. 스콘 하나 먹고 나옴.'),
    (5,  3,  'PUBLIC',  false, '성수는 가림막이 반이라 사진 각도가 없음. 환불 넣어둠.'),
    (6,  4,  'PUBLIC',  false, '익선 국수는 맛있었는데 환불은 거절됨. 먹긴 먹었으니까 맞지.'),
    (7,  15, 'PUBLIC',  false, '합정에서 연남 걸어가다가 신발에 물 들어옴. 우산은 접고 갔는데 그게 실수.'),
    (8,  16, 'PUBLIC',  true,  '이 카페 사장이 손님 앞에서 알바한테 소리 지름. 다시는 안 감.'),
    (9,  17, 'PRIVATE', false, '엄마랑 간 곳이라 올리지 마. 익선 국수 엄마는 맛있다고 함.'),
    (10, 18, 'PUBLIC',  false, '망원 시장 호떡은 줄 짧을 때 사야 함. 식으면 딱딱해짐. 두 개 먹고 한 바퀴.'),
    (11, 19, 'PUBLIC',  false, '여의나루 잔디는 바람 있으면 자리 지키기 힘들다. 도시락은 가져가는 게 나음. 매점은 김밥만.'),
    (12, 20, 'PUBLIC',  false, '성수 골목 카페 콘센트는 창가 쪽에만 있음. 노트북 들고 가면 안쪽은 곤란.'),
    (13, 21, 'PUBLIC',  false, '익선 저녁은 사람이 많아서 대화가 안 됨. 점심에 다시 가려고 함.'),
    (14, 22, 'PUBLIC',  false, '연남 비 온 다음 날 골목 냄새 좀 남. 빵집 안은 괜찮았음.'),
    (15, 23, 'PUBLIC',  false, '한강 자전거 타다가 여의나루에서 내림. 잔디에 앉으니 해가 빨리 짐.'),
    (16, 24, 'PUBLIC',  false, '익선 칼국수 면 사리 추가했는데 양이 애매함. 국물은 리필 됨.'),
    (17, 25, 'PUBLIC',  false, '성수 카페 디저트는 다 나갔고 음료만 남음. 4시쯤 갔음.'),
    (18, 26, 'PUBLIC',  false, '연남에서 친구 기다리다 30분. 창가 습해서 카운터 쪽으로 옮김.'),
    (19, 27, 'PUBLIC',  false, '세 곳 중에 익선만 감. 나머지 둘은 다음에.'),
    (20, 28, 'PUBLIC',  false, '여의나루 잔디가 지도에 떴길래 가 봄. 주말엔 자리 없음.');

CREATE TEMP TABLE seed_comment (
    n        integer PRIMARY KEY,
    feed_n   integer NOT NULL,
    author_n integer NOT NULL,
    hide     boolean NOT NULL,
    content  text NOT NULL
) ON COMMIT DROP;

INSERT INTO seed_comment (n, feed_n, author_n, hide, content) VALUES
    (1, 1,  22, false, '빵 없으면 의미가 없긴 해. 나는 비 오기 전에 갔는데 그때도 두 개 남았음.'),
    (2, 1,  21, true,  '여기 사장 태도 개별로던데 홍보하지 마'),
    (3, 4,  27, false, '스콘은 어땠음? 나는 소금빵만 노리고 감.'),
    (4, 6,  28, false, '거절됐으면 그 달은 그냥 매출로 남는 거네.'),
    (5, 10, 24, false, '호떡 시장 안쪽이면 주말에 못 찾겠는데.'),
    (6, 11, 23, false, '김밥도 늦게 가면 없음. 나는 빈손으로 앉기만 함.'),
    (7, 2,  26, false, '가림막 쪽은 사진에서 빼는 게 맞음.'),
    (8, 12, 30, false, '콘센트 정보 고마움. 노트북은 다음에.');

CREATE TEMP TABLE seed_user (
    n        integer PRIMARY KEY,
    id       bigint NOT NULL,
    username text NOT NULL
) ON COMMIT DROP;

CREATE TEMP TABLE seed_feed_id (
    n  integer PRIMARY KEY,
    id bigint NOT NULL
) ON COMMIT DROP;

CREATE TEMP TABLE seed_comment_id (
    n  integer PRIMARY KEY,
    id bigint NOT NULL
) ON COMMIT DROP;

CREATE TEMP TABLE seed_report (
    code text PRIMARY KEY,
    id   bigint NOT NULL
) ON COMMIT DROP;

CREATE TEMP TABLE seed_meta (
    admin_id       bigint,
    admin_username text,
    fee_rate       numeric,
    fee_amount     integer,
    api_gemini     text,
    api_kakao      text
) ON COMMIT DROP;
INSERT INTO seed_meta (admin_id) VALUES (NULL);

CREATE TEMP TABLE seed_note (
    message text NOT NULL
) ON COMMIT DROP;

DO $$
DECLARE
    v_admin_id bigint;
    v_admin_username text;
    v_grade_id bigint;
    v_fee_rate numeric;
    v_fee integer;
    v_now timestamptz := now();
    v_today date;
    v_month_start timestamptz;
    v_this_month_date date;
    v_last_month_date date;
    v_this_year integer;
    v_this_mon integer;
    v_last_year integer;
    v_last_mon integer;
    v_until_7 timestamptz;
    v_until_8  timestamptz;
    v_until_30 timestamptz;
    v_haneul bigint;
    v_place_yeonnam bigint;
    v_place_seongsu bigint;
    v_place_ikseon bigint;
    v_place_park bigint;
    v_paid_col bigint;
    v_free_col bigint;
    v_hidden_col bigint;
    v_version bigint;
    v_app_id bigint;
    v_creator_id bigint;
    v_ts timestamptz;
    v_jiwon_at timestamptz;
    v_seojun_at timestamptz;
    v_nayeon_at timestamptz;
    v_close_at timestamptz;
    v_paid_at timestamptz;
    v_refund_at timestamptz;
    v_refund_requested timestamptz;
    v_nayeon_reject_at timestamptz;
    v_nayeon_requested timestamptz;
    v_hold_close timestamptz;
    v_hold_at timestamptz;
    v_settle_paid bigint;
    v_settle_held bigint;
    v_purchase_seojun bigint;
    v_purchase_nayeon bigint;
    v_sales2 bigint := 7800;
    v_fee2 bigint;
    v_net2 bigint;
    v_net1 bigint;
    v_id bigint;
    v_at timestamptz;
    v_handled timestamptz;
    v_ym text;
    v_api_gemini text;
    v_api_kakao text;
    v_gyu_created timestamptz;
    v_gyu_until timestamptz;
    v_gyu_ended timestamptz;
BEGIN
    v_today := (v_now AT TIME ZONE 'Asia/Seoul')::date;
    v_this_month_date := date_trunc('month', v_today)::date;
    v_last_month_date := (v_this_month_date - interval '1 month')::date;
    v_month_start := v_this_month_date::timestamp AT TIME ZONE 'Asia/Seoul';
    v_this_year := extract(year FROM v_this_month_date)::integer;
    v_this_mon := extract(month FROM v_this_month_date)::integer;
    v_last_year := extract(year FROM v_last_month_date)::integer;
    v_last_mon := extract(month FROM v_last_month_date)::integer;
    -- 정지는 시작 시각에서 정확히 7일(168시간) 또는 30일(720시간) 뒤에 끝나야 합니다. 어긋나면 관리자 회원 목록이 500으로 실패합니다.
    -- 정지 시작은 모두 3일 전으로 두고 끝나는 시각을 거기에 맞춥니다.
    v_until_7 := v_now - interval '3 days' + interval '168 hours';
    v_until_8 := v_now - interval '3 days' + interval '720 hours';
    v_until_30 := v_now - interval '3 days' + interval '720 hours';
    v_ym := to_char(v_today, 'YYYY-MM');

    v_jiwon_at := ((v_last_month_date + 8)::timestamp + time '14:10') AT TIME ZONE 'Asia/Seoul';
    v_seojun_at := ((v_last_month_date + 12)::timestamp + time '19:40') AT TIME ZONE 'Asia/Seoul';
    v_nayeon_at := least(v_now - interval '3 hours', v_month_start + interval '30 hours');
    IF v_nayeon_at < v_month_start THEN
        v_nayeon_at := least(v_now - interval '2 minutes', v_month_start + interval '1 minute');
    END IF;

    v_close_at := v_month_start + interval '1 hour';
    IF v_close_at > v_now - interval '4 hours' THEN
        v_close_at := v_now - interval '4 hours';
    END IF;
    v_paid_at := v_close_at + interval '2 hours';
    IF v_paid_at > v_now - interval '2 hours' THEN
        v_paid_at := v_now - interval '2 hours';
    END IF;
    IF v_paid_at <= v_close_at THEN
        v_paid_at := v_close_at + interval '1 minute';
    END IF;
    v_refund_requested := v_paid_at + interval '20 minutes';
    v_refund_at := v_refund_requested + interval '40 minutes';
    IF v_refund_at > v_now - interval '20 minutes' THEN
        v_refund_at := v_now - interval '20 minutes';
    END IF;
    IF v_refund_at <= v_paid_at THEN
        RAISE EXCEPTION '지난달 정산과 환불 시각을 나눌 수 없습니다. 잠시 뒤 다시 실행하세요.';
    END IF;
    IF v_refund_requested >= v_refund_at THEN
        v_refund_requested := v_paid_at + interval '1 minute';
    END IF;
    IF v_refund_requested >= v_refund_at THEN
        RAISE EXCEPTION '환불 시각을 나눌 수 없습니다. 잠시 뒤 다시 실행하세요.';
    END IF;

    v_nayeon_requested := v_nayeon_at + interval '20 minutes';
    v_nayeon_reject_at := least(v_now - interval '10 minutes', v_nayeon_requested + interval '2 hours');
    IF v_nayeon_reject_at <= v_nayeon_requested THEN
        v_nayeon_reject_at := least(v_now - interval '1 minute', v_nayeon_requested + interval '1 minute');
    END IF;
    IF v_nayeon_reject_at <= v_nayeon_at THEN
        RAISE EXCEPTION '이번 달 구매와 환불 거절 시각을 나눌 수 없습니다.';
    END IF;

    v_hold_close := greatest(v_nayeon_at + interval '30 minutes', v_month_start + interval '2 hours');
    IF v_hold_close > v_now - interval '15 minutes' THEN
        v_hold_close := v_now - interval '15 minutes';
    END IF;
    v_hold_at := least(v_now - interval '1 minute', v_hold_close + interval '10 minutes');
    IF v_hold_at <= v_hold_close THEN
        RAISE EXCEPTION '정산 보류 시각을 만들 수 없습니다. 잠시 뒤 다시 실행하세요.';
    END IF;

    IF EXISTS (SELECT 1 FROM users WHERE lower(email) LIKE '%@seed.pickong.local') THEN
        RAISE EXCEPTION '이미 @seed.pickong.local 회원이 있어 넣지 않습니다. 데모 시드는 한 번만 실행합니다.';
    END IF;
    IF EXISTS (SELECT 1 FROM users u JOIN seed_person p ON lower(u.username) = p.username) THEN
        RAISE EXCEPTION '데모로 쓰려던 아이디가 이미 있습니다: %',
            (SELECT string_agg(u.username, ', ' ORDER BY u.username)
               FROM users u JOIN seed_person p ON lower(u.username) = p.username);
    END IF;
    IF EXISTS (
        SELECT 1 FROM user_social_accounts
         WHERE provider = 'KAKAO' AND provider_id LIKE 'seed-kakao-%'
    ) THEN
        RAISE EXCEPTION '데모 카카오 식별자가 이미 있습니다.';
    END IF;
    IF EXISTS (SELECT 1 FROM payments WHERE order_id LIKE 'seed-ops-%') THEN
        RAISE EXCEPTION '데모 주문번호가 이미 있습니다.';
    END IF;

    SELECT a.id, a.username INTO v_admin_id, v_admin_username
      FROM admins a
     WHERE a.status = 'ACTIVE' AND a.role IN ('SUPER_ADMIN', 'OPERATOR')
     ORDER BY CASE a.role WHEN 'SUPER_ADMIN' THEN 0 ELSE 1 END, a.id
     LIMIT 1;
    IF v_admin_id IS NULL THEN
        RAISE EXCEPTION 'ACTIVE 상태의 SUPER_ADMIN 또는 OPERATOR가 없어 처리 이력을 붙일 수 없습니다.';
    END IF;
    IF char_length(v_admin_username) > 50 THEN
        RAISE EXCEPTION '관리자 아이디가 접속 기록 칸(50자)보다 깁니다.';
    END IF;

    SELECT g.id, g.fee_rate INTO v_grade_id, v_fee_rate
      FROM creator_grades g
     WHERE g.name = '일반';
    IF NOT FOUND THEN
        RAISE EXCEPTION '크리에이터 등급 일반이 없습니다.';
    END IF;
    v_fee := round(3900 * v_fee_rate)::integer;
    v_fee2 := v_fee * 2;
    v_net2 := v_sales2 - v_fee2;
    v_net1 := 3900 - v_fee;
    IF v_fee < 0 OR v_fee2 > v_sales2 OR v_net1 < 0 THEN
        RAISE EXCEPTION '등급 일반 수수료율로는 3,900원 정산을 만들 수 없습니다.';
    END IF;

    IF (SELECT count(*) FROM place_categories WHERE code IN ('CAFE', 'RESTAURANT', 'STREET', 'PARK')) <> 4 THEN
        RAISE EXCEPTION '장소 카테고리 CAFE, RESTAURANT, STREET, PARK 가 없습니다.';
    END IF;

    INSERT INTO users (
        username, email, display_name, bio, status, suspended_until, withdrawal_requested_at,
        region, created_at, updated_at, last_login_at
    )
    SELECT p.username,
           p.username || '@seed.pickong.local',
           p.display_name,
           p.bio,
           CASE
               WHEN p.n IN (7, 8, 9) THEN 'SUSPENDED'
               WHEN p.n IN (11, 12, 13, 14) THEN 'WITHDRAWN_PENDING'
               ELSE 'ACTIVE'
           END,
           CASE p.n
               WHEN 7 THEN v_until_7
               WHEN 8 THEN v_until_8
               WHEN 9 THEN v_until_30
               ELSE NULL
           END,
           CASE p.n
               WHEN 11 THEN v_now - interval '6 days'
               WHEN 12 THEN v_now - interval '20 days'
               WHEN 13 THEN v_now - interval '47 days'
               WHEN 14 THEN v_now - interval '50 days'
               ELSE NULL
           END,
           p.region,
           CASE
               WHEN p.n = 13 THEN v_now - interval '70 days'
               WHEN p.n = 14 THEN v_now - interval '75 days'
               WHEN p.n IN (11, 12) THEN v_now - interval '40 days'
               WHEN p.n IN (7, 8, 9) THEN v_now - interval '25 days'
               ELSE v_now - ((p.n % 12) + 1) * interval '1 day'
           END,
           v_now,
           CASE
               WHEN p.n IN (7, 8, 9, 11, 12, 13, 14) THEN NULL
               ELSE v_now - (p.n || ' hours')::interval
           END
      FROM seed_person p;

    INSERT INTO seed_user (n, id, username)
    SELECT p.n, u.id, p.username
      FROM seed_person p
      JOIN users u ON u.username = p.username;

    IF (SELECT count(*) FROM seed_user) <> 50 THEN
        RAISE EXCEPTION '데모 회원이 50명이 아닙니다.';
    END IF;
    SELECT id INTO v_haneul FROM seed_user WHERE n = 1;

    INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
    SELECT u.id, t.id, GREATEST(u.created_at, t.effective_at)
      FROM seed_user s
      JOIN users u ON u.id = s.id
      JOIN (
            SELECT DISTINCT ON (type) id, effective_at
              FROM terms
             WHERE is_required
             ORDER BY type, effective_at DESC, id DESC
           ) t ON true
    ON CONFLICT (user_id, terms_id) WHERE revoked_at IS NULL DO NOTHING;
    IF NOT EXISTS (SELECT 1 FROM terms WHERE is_required) THEN
        INSERT INTO seed_note (message) VALUES ('필수 약관이 없어 동의는 넣지 않았습니다.');
    END IF;

    INSERT INTO user_social_accounts (user_id, provider, provider_id, email)
    SELECT s.id, 'KAKAO', 'seed-kakao-' || lpad(s.n::text, 2, '0'), u.email
      FROM seed_user s
      JOIN users u ON u.id = s.id;

    SELECT u.created_at INTO v_ts FROM users u WHERE u.id = v_haneul;
    INSERT INTO creator_applications (
        user_id, category, intro, plan, status, submitted_at, reviewer_admin_id, reviewed_at
    ) VALUES (
        v_haneul, 'CAFE',
        '연남이랑 익선 위주로, 비 온 다음 날 다시 가 본 곳만 적습니다.',
        '한 달에 한 리스트. 영업 안 하는 곳은 빼거나 메모를 답니다.',
        'APPROVED', v_ts + interval '1 day', v_admin_id, v_ts + interval '1 day 12 hours'
    ) RETURNING id INTO v_app_id;
    INSERT INTO creators (user_id, approved_application_id, grade_id, status, approved_at)
    VALUES (v_haneul, v_app_id, v_grade_id, 'APPROVED', v_ts + interval '1 day 12 hours')
    RETURNING id INTO v_creator_id;
    INSERT INTO creator_status_histories (creator_id, status, changed_by, application_id, changed_at, reason)
    VALUES (v_creator_id, 'APPROVED', v_admin_id, v_app_id, v_ts + interval '1 day 12 hours', '신청 내용 확인하고 승인');

    SELECT u.created_at INTO v_ts FROM users u JOIN seed_user s ON s.id = u.id WHERE s.n = 5;
    INSERT INTO creator_applications (user_id, category, intro, plan, status, submitted_at)
    SELECT s.id, 'FOOD',
           '성수 골목 위주로 걷습니다. 공사 중인 곳은 빼고 올리려고 합니다.',
           '주말에 다녀온 것만 적고, 사진이 안 나온 골목은 글을 안 씁니다.',
           'PENDING', v_ts + interval '2 days'
      FROM seed_user s WHERE s.n = 5;

    SELECT u.created_at INTO v_ts FROM users u JOIN seed_user s ON s.id = u.id WHERE s.n = 6;
    INSERT INTO creator_applications (
        user_id, category, intro, plan, status, submitted_at, reviewer_admin_id, reviewed_at, rejection_reason
    )
    SELECT s.id, 'CAFE',
           '카페 자리 위주로 적었습니다. 콘센트랑 창가 위주입니다.',
           '매주 두 곳. 디저트 떨어진 시간은 글에 적겠습니다.',
           'REJECTED', v_ts + interval '1 day', v_admin_id, v_ts + interval '2 days',
           '소개가 자리 정보 위주라 이번엔 보류합니다. 다녀온 기록을 더 쌓고 다시 넣어 주세요.'
      FROM seed_user s WHERE s.n = 6;

    -- 지역은 비워 둡니다. 좌표 트리거가 시군구 이름을 채웁니다.
    INSERT INTO places (name, address, location, category, source_type, visibility, description, owner_id)
    VALUES (
        '연남 골목 빵집', '서울 마포구 연남동',
        ST_SetSRID(ST_MakePoint(126.9255, 37.5612), 4326)::geography,
        'CAFE', 'CUSTOM', 'PUBLIC',
        '비 그친 다음 날. 창가는 습하고 빵은 오전에 나감.',
        v_haneul
    ) RETURNING id INTO v_place_yeonnam;

    INSERT INTO places (name, address, location, category, source_type, visibility, description, owner_id)
    VALUES (
        '성수 가림막 골목', '서울 성동구 성수동',
        ST_SetSRID(ST_MakePoint(127.0558, 37.5443), 4326)::geography,
        'STREET', 'CUSTOM', 'PUBLIC',
        '사진 골목인데 공사 가림막이 반을 가림.',
        v_haneul
    ) RETURNING id INTO v_place_seongsu;

    INSERT INTO places (name, address, location, category, source_type, visibility, description, owner_id)
    VALUES (
        '익선 칼국수', '서울 종로구 익선동',
        ST_SetSRID(ST_MakePoint(126.9899, 37.5741), 4326)::geography,
        'RESTAURANT', 'CUSTOM', 'PUBLIC',
        '6시 넘으면 줄. 면이 빨리 붐.',
        v_haneul
    ) RETURNING id INTO v_place_ikseon;

    INSERT INTO places (name, address, location, category, source_type, visibility, description, owner_id)
    VALUES (
        '여의나루 잔디', '서울 영등포구 여의동',
        ST_SetSRID(ST_MakePoint(126.9348, 37.5272), 4326)::geography,
        'PARK', 'SYSTEM', 'PUBLIC',
        '바람 있으면 자리 적음. 도시락이 낫다.',
        NULL
    ) RETURNING id INTO v_place_park;

    INSERT INTO saved_places (user_id, place_id, visit_status, visited_at, source_type)
    SELECT v_haneul, p.place_id, 'VISITED', v_now - interval '9 days', 'CUSTOM'
      FROM (VALUES (v_place_yeonnam), (v_place_seongsu), (v_place_ikseon), (v_place_park)) AS p(place_id);

    INSERT INTO saved_places (user_id, place_id, visit_status, visited_at, source_type)
    SELECT s.id, p.place_id, 'VISITED', v_now - interval '4 days', 'CUSTOM'
      FROM (VALUES (2, v_place_yeonnam), (3, v_place_seongsu), (4, v_place_ikseon), (19, v_place_park)) AS p(user_n, place_id)
      JOIN seed_user s ON s.n = p.user_n;

    INSERT INTO collections (
        owner_id, title, description, visibility, is_listed, pin_color, price, place_count, sale_enabled
    ) VALUES (
        v_haneul, '비 그친 다음 날',
        '비 그친 다음 날 다시 가 본 세 곳. 연남 빵, 성수 골목, 익선 국수. 영업은 가서 확인하는 게 맞음.',
        'PUBLIC', true, 'GREEN', 3900, 0, false
    ) RETURNING id INTO v_paid_col;

    INSERT INTO collections (
        owner_id, title, description, visibility, is_listed, pin_color, price, place_count, sale_enabled
    ) VALUES (
        v_haneul, '여의나루만 따로',
        '한강 잔디. 팔려고 만든 건 아님.',
        'PUBLIC', true, 'GREEN', NULL, 0, false
    ) RETURNING id INTO v_free_col;

    INSERT INTO collections (
        owner_id, title, description, visibility, is_listed, pin_color, price, place_count, sale_enabled, hidden_at
    )
    SELECT s.id, '올리다 만 성수', '톤이 세서 내려 둠.',
           'PUBLIC', false, 'GREEN', NULL, 0, false, v_now - interval '3 days'
      FROM seed_user s WHERE s.n = 16
    RETURNING id INTO v_hidden_col;

    INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order)
    SELECT v_paid_col, sp.id, sp.place_id, t.ord
      FROM (VALUES (v_place_yeonnam, 0), (v_place_seongsu, 1), (v_place_ikseon, 2)) AS t(place_id, ord)
      JOIN saved_places sp ON sp.user_id = v_haneul AND sp.place_id = t.place_id;

    INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order)
    SELECT v_free_col, sp.id, sp.place_id, 0
      FROM saved_places sp
     WHERE sp.user_id = v_haneul AND sp.place_id = v_place_park;

    UPDATE collections
       SET place_count = 3, sale_enabled = true, updated_at = v_now
     WHERE id = v_paid_col;
    UPDATE collections
       SET place_count = 1, updated_at = v_now
     WHERE id = v_free_col;

    IF (SELECT sale_enabled FROM collections WHERE id = v_paid_col) IS NOT TRUE THEN
        RAISE EXCEPTION '유료 컬렉션 판매가 켜지지 않았습니다.';
    END IF;
    IF collection_public_place_count(v_paid_col) < 3 THEN
        RAISE EXCEPTION '유료 컬렉션의 공개 장소가 3곳 미만입니다.';
    END IF;

    INSERT INTO collection_versions (
        collection_id, version_no, title, description, place_count, pin_color,
        fingerprint_version, content_fingerprint
    )
    SELECT id, 1, title, description, 3, pin_color, 1,
           decode(md5('ops-seed-paid-v1') || md5('ops-seed-paid-v1b'), 'hex')
      FROM collections
     WHERE id = v_paid_col
    RETURNING id INTO v_version;

    INSERT INTO collection_version_places (
        version_id, place_id, place_public_id, position, place_name, address, location, category
    )
    SELECT v_version, p.id, p.public_id, t.pos, p.name, p.address, p.location, p.category
      FROM (VALUES (v_place_yeonnam, 0), (v_place_seongsu, 1), (v_place_ikseon, 2)) AS t(place_id, pos)
      JOIN places p ON p.id = t.place_id;

    IF (SELECT place_count FROM collection_versions WHERE id = v_version)
       <> (SELECT count(*) FROM collection_version_places WHERE version_id = v_version) THEN
        RAISE EXCEPTION '판매 버전 장소 수가 맞지 않습니다.';
    END IF;

    INSERT INTO creator_settlements (
        creator_id, period_year, period_month, total_sales, total_fee, net_amount,
        status, confirmed_at, paid_at, created_at, updated_at
    ) VALUES (
        v_haneul, v_last_year, v_last_mon, v_sales2, v_fee2, v_net2,
        'PAID', v_close_at + interval '30 minutes', v_paid_at, v_close_at, v_paid_at
    ) RETURNING id INTO v_settle_paid;

    INSERT INTO creator_settlements (
        creator_id, period_year, period_month, total_sales, total_fee, net_amount,
        status, confirmed_at, paid_at, created_at, updated_at
    ) VALUES (
        v_haneul, v_this_year, v_this_mon, 3900, v_fee, v_net1,
        'HELD', NULL, NULL, v_hold_close, v_hold_at
    ) RETURNING id INTO v_settle_held;

    -- 지급 완료로 바꾸는 이벤트 종류는 없습니다. 목록은 행의 PAID 와 paid_at 을 보고, 마감 이벤트만 남깁니다.
    INSERT INTO settlement_events (settlement_id, admin_id, action, from_status, to_status, reason, occurred_at)
    VALUES
        (v_settle_paid, NULL, 'CLOSE', NULL, 'PENDING', NULL, v_close_at),
        (v_settle_held, NULL, 'CLOSE', NULL, 'PENDING', NULL, v_hold_close),
        (v_settle_held, v_admin_id, 'HOLD', 'PENDING', 'HELD', '계좌 확인 전이라 이번 달은 보류', v_hold_at);

    INSERT INTO payments (
        order_id, user_id, purpose, target_id, amount, status, payment_key, method,
        approved_at, created_at, updated_at
    )
    SELECT t.order_id, s.id, 'COLLECTION', v_paid_col, 3900, 'APPROVED', t.pay_key, '카드',
           t.at, t.at, t.at
      FROM (VALUES
            ('seed-ops-jiwon'::varchar, 2, 'seed-pay-jiwon'::varchar, v_jiwon_at),
            ('seed-ops-seojun'::varchar, 3, 'seed-pay-seojun'::varchar, v_seojun_at),
            ('seed-ops-nayeon'::varchar, 4, 'seed-pay-nayeon'::varchar, v_nayeon_at)
           ) AS t(order_id, user_n, pay_key, at)
      JOIN seed_user s ON s.n = t.user_n;

    INSERT INTO collection_purchases (
        collection_id, user_id, seller_id, payment_id, collection_version_id,
        amount, fee_rate, fee_amount, status, first_viewed_at, settlement_id, created_at, updated_at
    )
    SELECT v_paid_col, pay.user_id, v_haneul, pay.id, v_version,
           3900, v_fee_rate, v_fee, 'ACTIVE',
           CASE WHEN pay.order_id = 'seed-ops-seojun' THEN NULL ELSE pay.created_at + interval '1 hour' END,
           CASE WHEN pay.order_id = 'seed-ops-nayeon' THEN v_settle_held ELSE v_settle_paid END,
           pay.created_at, pay.created_at
      FROM payments pay
     WHERE pay.order_id IN ('seed-ops-jiwon', 'seed-ops-seojun', 'seed-ops-nayeon');

    SELECT cp.id INTO v_purchase_seojun
      FROM collection_purchases cp
      JOIN payments pay ON pay.id = cp.payment_id
     WHERE pay.order_id = 'seed-ops-seojun';
    SELECT cp.id INTO v_purchase_nayeon
      FROM collection_purchases cp
      JOIN payments pay ON pay.id = cp.payment_id
     WHERE pay.order_id = 'seed-ops-nayeon';

    UPDATE collection_purchases
       SET status = 'REFUNDED', updated_at = v_refund_at
     WHERE id = v_purchase_seojun;

    INSERT INTO refunds (
        payment_id, requested_by, reason, detail, status, handled_by, reject_reason,
        pg_cancel_key, processed_at, completed_at, created_at, updated_at
    )
    SELECT pay.id, pay.user_id, 'NOT_AS_DESCRIBED',
           '성수 골목은 가림막이라 사진이 안 나와서 환불합니다.',
           'COMPLETED', v_admin_id, NULL, 'seed-cancel-seojun',
           v_refund_at, v_refund_at, v_refund_requested, v_refund_at
      FROM payments pay
     WHERE pay.order_id = 'seed-ops-seojun';

    INSERT INTO refunds (
        payment_id, requested_by, reason, detail, status, handled_by, reject_reason,
        pg_cancel_key, processed_at, completed_at, created_at, updated_at
    )
    SELECT pay.id, pay.user_id, 'ETC',
           '익선은 웨이팅이 길어서 환불하고 싶습니다.',
           'REJECTED', v_admin_id, '장소를 이용한 뒤의 환불이라 이번 건은 반려합니다.',
           NULL, v_nayeon_reject_at, NULL, v_nayeon_requested, v_nayeon_reject_at
      FROM payments pay
     WHERE pay.order_id = 'seed-ops-nayeon';

    INSERT INTO settlement_cancellation_adjustments (purchase_id, settlement_id, disposition, recorded_at)
    VALUES (v_purchase_seojun, v_settle_paid, 'PAID_REVIEW_REQUIRED', v_refund_at);

    -- 별점은 구매 중인 회원만 남김. 환불한 서준은 별점 없음
    INSERT INTO collection_ratings (collection_id, user_id, score, created_at, updated_at)
    SELECT v_paid_col, pay.user_id, t.score, pay.created_at + interval '1 day', pay.created_at + interval '1 day'
      FROM (VALUES ('seed-ops-jiwon'::varchar, 5::smallint), ('seed-ops-nayeon'::varchar, 3::smallint)) AS t(order_id, score)
      JOIN payments pay ON pay.order_id = t.order_id;

    CREATE TEMP TABLE seed_feed_src ON COMMIT DROP AS
    SELECT f.n, su.id AS user_id, f.content, f.visibility, f.hide,
           v_now - ((f.n % 12) + 1) * interval '1 day' + (f.n * interval '17 minutes') AS ts,
           gen_random_uuid() AS public_id
      FROM seed_feed f
      JOIN seed_user su ON su.n = f.author_n;

    INSERT INTO feeds (public_id, user_id, content, visibility, created_at, updated_at)
    SELECT public_id, user_id, content, visibility, ts, ts FROM seed_feed_src;

    INSERT INTO seed_feed_id (n, id)
    SELECT s.n, f.id
      FROM seed_feed_src s
      JOIN feeds f ON f.public_id = s.public_id;

    INSERT INTO comments (feed_id, user_id, content, created_at, updated_at)
    SELECT fi.id, u.id, c.content,
           least(v_now - interval '30 minutes', greatest(src.ts + interval '30 minutes', u.created_at + interval '10 minutes')),
           least(v_now - interval '30 minutes', greatest(src.ts + interval '30 minutes', u.created_at + interval '10 minutes'))
      FROM seed_comment c
      JOIN seed_feed_id fi ON fi.n = c.feed_n
      JOIN seed_feed_src src ON src.n = c.feed_n
      JOIN seed_user su ON su.n = c.author_n
      JOIN users u ON u.id = su.id;

    INSERT INTO seed_comment_id (n, id)
    SELECT c.n, cm.id
      FROM seed_comment c
      JOIN seed_feed_id fi ON fi.n = c.feed_n
      JOIN seed_user su ON su.n = c.author_n
      JOIN comments cm ON cm.feed_id = fi.id AND cm.user_id = su.id AND cm.content = c.content;

    INSERT INTO feed_likes (feed_id, user_id, created_at)
    SELECT fi.id, u.id,
           least(v_now - interval '30 minutes', greatest(src.ts + interval '20 minutes', u.created_at + interval '10 minutes'))
      FROM (VALUES
            (1, 2), (1, 4), (1, 15), (1, 18), (1, 22), (1, 26), (1, 27),
            (2, 15), (2, 19), (2, 22),
            (3, 2), (3, 4),
            (4, 1), (4, 15), (4, 18),
            (6, 1), (6, 27),
            (7, 30),
            (10, 24),
            (11, 23)
           ) AS lk(feed_n, user_n)
      JOIN seed_feed_id fi ON fi.n = lk.feed_n
      JOIN seed_feed_src src ON src.n = lk.feed_n
      JOIN seed_user su ON su.n = lk.user_n
      JOIN users u ON u.id = su.id;

    INSERT INTO feed_bookmarks (feed_id, user_id, created_at)
    SELECT fi.id, u.id,
           least(v_now - interval '30 minutes', greatest(src.ts + interval '25 minutes', u.created_at + interval '10 minutes'))
      FROM (VALUES (1, 2), (1, 4), (1, 18), (3, 2), (11, 1)) AS bm(feed_n, user_n)
      JOIN seed_feed_id fi ON fi.n = bm.feed_n
      JOIN seed_feed_src src ON src.n = bm.feed_n
      JOIN seed_user su ON su.n = bm.user_n
      JOIN users u ON u.id = su.id;

    INSERT INTO feed_places (feed_id, place_id)
    SELECT fi.id, p.place_id
      FROM (VALUES
            (1, v_place_yeonnam),
            (2, v_place_seongsu),
            (3, v_place_ikseon),
            (6, v_place_ikseon),
            (11, v_place_park)
           ) AS p(feed_n, place_id)
      JOIN seed_feed_id fi ON fi.n = p.feed_n;

    INSERT INTO follows (follower_id, followee_id, created_at)
    SELECT f.id, t.id, v_now - interval '12 hours'
      FROM seed_user f
      JOIN seed_user t ON t.n = 1
     WHERE f.n BETWEEN 15 AND 26;
    INSERT INTO follows (follower_id, followee_id, created_at)
    SELECT a.id, b.id, v_now - interval '12 hours'
      FROM seed_user a
      JOIN seed_user b ON b.n IN (2, 4)
     WHERE a.n = 1;

    -- 신고. 대기 4건은 신고자가 서로 다릅니다.
    SELECT src.ts + interval '2 hours' INTO v_at
      FROM seed_feed_src src WHERE src.n = 7;
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, snapshot, created_at)
    SELECT rep.id, 'FEED', fi.id, 'ETC', '같은 골목 글이 자꾸 올라옴', 'PENDING', left(src.content, 180), v_at
      FROM seed_feed_id fi
      JOIN seed_feed_src src ON src.n = fi.n
      JOIN seed_user rep ON rep.n = 28
     WHERE fi.n = 7
    RETURNING id INTO v_id;
    INSERT INTO seed_report (code, id) VALUES ('feed_pending', v_id);

    SELECT least(v_now - interval '30 minutes', cm.created_at + interval '30 minutes') INTO v_at
      FROM comments cm JOIN seed_comment_id ci ON ci.id = cm.id WHERE ci.n = 1;
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, snapshot, created_at)
    SELECT rep.id, 'COMMENT', ci.id, 'ETC', '빵 없다고 한 게 매장 욕처럼 읽힘', 'PENDING', left(cm.content, 180), v_at
      FROM seed_comment_id ci
      JOIN comments cm ON cm.id = ci.id
      JOIN seed_user rep ON rep.n = 27
     WHERE ci.n = 1
    RETURNING id INTO v_id;
    INSERT INTO seed_report (code, id) VALUES ('comment_pending', v_id);

    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, snapshot, created_at)
    SELECT rep.id, 'USER', target.id, 'IMPERSONATION', '다른 사람 사진 쓰는 것 같음', 'PENDING', target.username,
           v_now - interval '2 days'
      FROM seed_user rep
      JOIN seed_user target ON target.n = 29
     WHERE rep.n = 30
    RETURNING id INTO v_id;
    INSERT INTO seed_report (code, id) VALUES ('user_pending', v_id);

    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, snapshot, created_at)
    SELECT rep.id, 'COLLECTION', v_free_col, 'COPYRIGHT', '다른 리스트를 그대로 가져온 것 같음', 'PENDING',
           '여의나루만 따로', v_now - interval '15 minutes'
      FROM seed_user rep
     WHERE rep.n = 31
    RETURNING id INTO v_id;
    INSERT INTO seed_report (code, id) VALUES ('collection_pending', v_id);

    SELECT src.ts + interval '3 hours' INTO v_at FROM seed_feed_src src WHERE src.n = 2;
    v_handled := least(v_now - interval '2 hours', v_at + interval '5 hours');
    INSERT INTO reports (
        reporter_id, target_type, target_id, reason, detail, status, resolution_action, resolution_memo,
        handled_by, handled_at, snapshot, created_at
    )
    SELECT rep.id, 'FEED', fi.id, 'SPAM', '광고처럼 보임', 'RESOLVED', 'DISMISS', NULL,
           v_admin_id, v_handled, left(src.content, 180), v_at
      FROM seed_feed_id fi
      JOIN seed_feed_src src ON src.n = fi.n
      JOIN seed_user rep ON rep.n = 32
     WHERE fi.n = 2
    RETURNING id INTO v_id;
    INSERT INTO seed_report (code, id) VALUES ('feed_dismiss', v_id);

    SELECT src.ts + interval '4 hours' INTO v_at FROM seed_feed_src src WHERE src.n = 8;
    v_handled := least(v_now - interval '2 hours', v_at + interval '6 hours');
    INSERT INTO reports (
        reporter_id, target_type, target_id, reason, detail, status, resolution_action, resolution_memo,
        handled_by, handled_at, snapshot, created_at
    )
    SELECT rep.id, 'FEED', fi.id, 'ABUSE', '손님 앞에서 소리 지른 이야기', 'RESOLVED', 'HIDE_CONTENT',
           '손님 앞 언쟁 서술이라 숨김', v_admin_id, v_handled, left(src.content, 180), v_at
      FROM seed_feed_id fi
      JOIN seed_feed_src src ON src.n = fi.n
      JOIN seed_user rep ON rep.n = 33
     WHERE fi.n = 8
    RETURNING id INTO v_id;
    INSERT INTO seed_report (code, id) VALUES ('feed_hide', v_id);
    UPDATE feeds f
       SET hidden_at = v_handled, updated_at = v_handled
      FROM seed_feed_id fi
     WHERE f.id = fi.id AND fi.n = 8;

    SELECT least(v_now - interval '3 hours', cm.created_at + interval '1 hour') INTO v_at
      FROM comments cm JOIN seed_comment_id ci ON ci.id = cm.id WHERE ci.n = 2;
    v_handled := least(v_now - interval '2 hours', v_at + interval '2 hours');
    IF v_handled <= v_at THEN
        v_handled := least(v_now - interval '1 minute', v_at + interval '1 minute');
    END IF;
    INSERT INTO reports (
        reporter_id, target_type, target_id, reason, detail, status, resolution_action, resolution_memo,
        handled_by, handled_at, snapshot, created_at
    )
    SELECT rep.id, 'COMMENT', ci.id, 'ABUSE', '사장 욕을 댓글에 달아 둠', 'RESOLVED', 'HIDE_CONTENT',
           '사장 비방이라 댓글만 숨김', v_admin_id, v_handled, left(cm.content, 180), v_at
      FROM seed_comment_id ci
      JOIN comments cm ON cm.id = ci.id
      JOIN seed_user rep ON rep.n = 35
     WHERE ci.n = 2
    RETURNING id INTO v_id;
    INSERT INTO seed_report (code, id) VALUES ('comment_hide', v_id);
    UPDATE comments SET hidden_at = v_handled, updated_at = v_handled WHERE id = (SELECT id FROM seed_comment_id WHERE n = 2);

    v_at := v_now - interval '4 days';
    v_handled := v_now - interval '3 days';
    INSERT INTO reports (
        reporter_id, target_type, target_id, reason, detail, status, resolution_action, resolution_memo,
        handled_by, handled_at, snapshot, created_at
    )
    SELECT rep.id, 'USER', target.id, 'ABUSE', '댓글로 반복해서 욕을 함', 'RESOLVED', 'SANCTION_USER',
           '반복 욕설 신고가 맞아 30일 정지', v_admin_id, v_handled, target.username, v_at
      FROM seed_user rep
      JOIN seed_user target ON target.n = 9
     WHERE rep.n = 34
    RETURNING id INTO v_id;
    INSERT INTO seed_report (code, id) VALUES ('user_sanction', v_id);

    INSERT INTO user_sanctions (
        user_id, type, reason, suspended_until, admin_id, created_at
    )
    SELECT s.id, 'SUSPEND', '댓글 도배로 7일 정지', v_until_7, v_admin_id, v_now - interval '3 days'
      FROM seed_user s WHERE s.n = 7;
    INSERT INTO user_sanctions (
        user_id, type, reason, suspended_until, admin_id, created_at
    )
    SELECT s.id, 'SUSPEND', '광고 계정 의심으로 30일 정지', v_until_8, v_admin_id, v_now - interval '3 days'
      FROM seed_user s WHERE s.n = 8;
    INSERT INTO user_sanctions (
        user_id, type, reason, suspended_until, admin_id, source_report_id, created_at
    )
    SELECT s.id, 'SUSPEND', '반복 욕설 신고로 30일 정지', v_until_30, v_admin_id, v_id, v_handled
      FROM seed_user s WHERE s.n = 9;

    v_gyu_created := v_now - interval '20 days';
    v_gyu_until := v_gyu_created + interval '720 hours';
    v_gyu_ended := v_now - interval '10 days';
    INSERT INTO user_sanctions (
        user_id, type, reason, suspended_until, admin_id, created_at,
        ended_at, end_reason, revoked_at, revoked_by_admin_id, revoke_reason
    )
    SELECT s.id, 'SUSPEND', '욕설 신고로 정지했다가 오신고로 해제', v_gyu_until, v_admin_id, v_gyu_created,
           v_gyu_ended, 'REVOKED', v_gyu_ended, v_admin_id, '오신고로 확인돼 정지 해제'
      FROM seed_user s WHERE s.n = 10;

    -- 이용 정지는 시작에서 정확히 7일 또는 30일 뒤에 끝나야 합니다. 아니면 관리자 회원 목록 조회가 500으로 실패합니다.
    IF EXISTS (
        SELECT 1 FROM user_sanctions s
         WHERE s.type = 'SUSPEND' AND s.suspended_until - s.created_at NOT IN (interval '168 hours', interval '720 hours')
    ) THEN
        RAISE EXCEPTION '이용 정지 기간이 7일 또는 30일이 아닌 제재가 있습니다.';
    END IF;

    INSERT INTO user_inquiries (user_id, type, content, status, created_at)
    SELECT s.id, 'PAYMENT',
           '컬렉션 결제했는데 영수증에 주문명만 나오고 장소는 안 보여요. 확인 부탁합니다.',
           'PENDING', v_now - interval '2 days'
      FROM seed_user s WHERE s.n = 2;
    INSERT INTO user_inquiries (user_id, type, content, status, created_at)
    SELECT s.id, 'ACCOUNT',
           '탈퇴를 눌렀는데 아직 글이 보여요. 언제 지워지는지 알고 싶어요.',
           'PENDING', v_now - interval '1 day'
      FROM seed_user s WHERE s.n = 11;
    INSERT INTO user_inquiries (user_id, type, content, status, created_at)
    SELECT s.id, 'CONTENT',
           '숨김된 글이 내 글인 줄 알고 들어왔는데 다른 사람 글이었어요.',
           'PENDING', v_now - interval '20 hours'
      FROM seed_user s WHERE s.n = 15;
    INSERT INTO user_inquiries (user_id, type, content, status, processed_by, processed_at, created_at)
    SELECT s.id, 'PLACE',
           '여의나루 잔디 위치가 매점 쪽으로 찍혀 있어요.',
           'RESOLVED', v_admin_id, v_now - interval '1 day', v_now - interval '3 days'
      FROM seed_user s WHERE s.n = 4;

    INSERT INTO place_submissions (
        submitter_user_id, name, address, category, description, location, status, submitted_at
    )
    SELECT s.id, '망원 골목 호떡', '서울 마포구 망원동', 'RESTAURANT',
           '시장 안쪽. 줄 짧을 때 사야 식기 전에 먹음.',
           ST_SetSRID(ST_MakePoint(126.9058, 37.5563), 4326)::geography,
           'PENDING', v_now - interval '1 day'
      FROM seed_user s WHERE s.n = 18;

    INSERT INTO place_submissions (
        submitter_user_id, name, address, category, description, location, status, submitted_at,
        reviewer_admin_id, reviewed_at, place_id
    )
    SELECT s.id, '여의나루 잔디', '서울 영등포구 여의동', 'PARK',
           '한강 잔디. 바람 있으면 자리가 적음.',
           ST_SetSRID(ST_MakePoint(126.9348, 37.5272), 4326)::geography,
           'APPROVED', v_now - interval '6 days', v_admin_id, v_now - interval '5 days', v_place_park
      FROM seed_user s WHERE s.n = 19;

    INSERT INTO place_submissions (
        submitter_user_id, name, address, category, description, location, status, submitted_at,
        reviewer_admin_id, reviewed_at, reject_reason
    )
    SELECT s.id, '성수 가림막 뒤 공터', '서울 성동구 성수동', 'STREET',
           '가림막 뒤 빈 땅. 사진 자리로 제보.',
           ST_SetSRID(ST_MakePoint(127.0562, 37.5440), 4326)::geography,
           'REJECTED', v_now - interval '4 days', v_admin_id, v_now - interval '3 days',
           '공사 중이라 장소로 올리기 어려워요. 끝나면 다시 넣어 주세요.'
      FROM seed_user s WHERE s.n = 20;

    INSERT INTO daily_visits (visit_date, visitor_id, user_id, source, first_seen_at)
    SELECT v_today - g.days_ago,
           ('00000000-0000-4000-8000-' || lpad(to_hex(g.visitor), 12, '0'))::uuid,
           su.id,
           g.source,
           CASE
               WHEN ((v_today - g.days_ago)::timestamp + time '11:20') AT TIME ZONE 'Asia/Seoul' < v_now
               THEN ((v_today - g.days_ago)::timestamp + time '11:20') AT TIME ZONE 'Asia/Seoul'
               ELSE v_now - interval '1 minute'
           END
      FROM (VALUES
            (0, 1, 1, 'instagram'),
            (1, 1, 1, 'instagram'),
            (3, 1, 1, 'instagram'),
            (6, 1, 1, 'instagram'),
            (10, 1, 1, 'instagram'),
            (13, 1, 1, 'instagram'),
            (0, 2, 2, 'google'),
            (2, 2, 2, 'google'),
            (8, 2, 2, 'google'),
            (0, 3, 0, NULL),
            (1, 3, 0, NULL),
            (4, 3, 0, NULL),
            (9, 3, 0, NULL),
            (0, 4, 0, 'instagram'),
            (5, 4, 0, 'instagram'),
            (0, 5, 4, 'google'),
            (2, 5, 4, 'google'),
            (0, 6, 15, NULL),
            (1, 6, 15, NULL),
            (1, 7, 18, 'instagram'),
            (0, 8, 19, 'google'),
            (7, 8, 19, 'google')
           ) AS g(days_ago, visitor, user_n, source)
      LEFT JOIN seed_user su ON su.n = g.user_n AND g.user_n > 0;

    IF NOT EXISTS (SELECT 1 FROM api_usage_policies WHERE api_id = 'gemini') THEN
        v_api_gemini := '정책 없음';
    ELSIF EXISTS (SELECT 1 FROM api_usage_months WHERE api_id = 'gemini' AND year_month = v_ym)
       OR EXISTS (SELECT 1 FROM api_usage_days WHERE api_id = 'gemini' AND usage_date = v_today) THEN
        v_api_gemini := '이번 달 집계가 이미 있어 건너뜀';
    ELSE
        INSERT INTO api_usage_months (api_id, year_month, call_count, failed_count, updated_at)
        VALUES ('gemini', v_ym, 11, 1, v_now);
        INSERT INTO api_usage_days (api_id, usage_date, call_count) VALUES ('gemini', v_today, 11);
        v_api_gemini := '11회(실패 1) 넣음';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM api_usage_policies WHERE api_id = 'kakao-walk') THEN
        v_api_kakao := '정책 없음';
    ELSIF EXISTS (SELECT 1 FROM api_usage_months WHERE api_id = 'kakao-walk' AND year_month = v_ym)
       OR EXISTS (SELECT 1 FROM api_usage_days WHERE api_id = 'kakao-walk' AND usage_date = v_today) THEN
        v_api_kakao := '이번 달 집계가 이미 있어 건너뜀';
    ELSE
        INSERT INTO api_usage_months (api_id, year_month, call_count, failed_count, updated_at)
        VALUES ('kakao-walk', v_ym, 5, 0, v_now);
        INSERT INTO api_usage_days (api_id, usage_date, call_count) VALUES ('kakao-walk', v_today, 5);
        v_api_kakao := '5회 넣음';
    END IF;

    INSERT INTO admin_action_logs (
        admin_id, action_type, target_type, target_id, reason, detail, source_report_id, created_at
    ) VALUES
        (v_admin_id, 'APPROVE_REFUND', 'PURCHASE', v_purchase_seojun, '가림막이라 안내와 달랐음', NULL, NULL, v_refund_at),
        (v_admin_id, 'REJECT_REFUND', 'PURCHASE', v_purchase_nayeon, '장소를 이용한 뒤의 환불이라 반려', NULL, NULL, v_nayeon_reject_at),
        (v_admin_id, 'HOLD_SETTLEMENT', 'SETTLEMENT', v_settle_held, '계좌 확인 전이라 이번 달은 보류', NULL, NULL, v_hold_at),
        (v_admin_id, 'HIDE_CONTENT', 'FEED', (SELECT id FROM seed_feed_id WHERE n = 8),
         '손님 앞 언쟁 서술이라 숨김', NULL, (SELECT id FROM seed_report WHERE code = 'feed_hide'),
         (SELECT handled_at FROM reports WHERE id = (SELECT id FROM seed_report WHERE code = 'feed_hide'))),
        (v_admin_id, 'HIDE_CONTENT', 'COMMENT', (SELECT id FROM seed_comment_id WHERE n = 2),
         '사장 비방이라 댓글만 숨김', NULL, (SELECT id FROM seed_report WHERE code = 'comment_hide'),
         (SELECT handled_at FROM reports WHERE id = (SELECT id FROM seed_report WHERE code = 'comment_hide'))),
        (v_admin_id, 'SANCTION_USER', 'USER', (SELECT id FROM seed_user WHERE n = 9),
         '반복 욕설 신고로 30일 정지', NULL, (SELECT id FROM seed_report WHERE code = 'user_sanction'),
         v_handled);

    INSERT INTO admin_access_logs (admin_id, username, event, failure_reason, ip, user_agent, created_at)
    VALUES
        (v_admin_id, v_admin_username, 'LOGIN_FAILURE', 'BAD_CREDENTIALS', '203.0.113.10',
         'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/121.0.0.0 Safari/537.36',
         v_now - interval '2 days'),
        (v_admin_id, v_admin_username, 'LOGIN_SUCCESS', NULL, '203.0.113.10',
         'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/121.0.0.0 Safari/537.36',
         v_now - interval '2 days' + interval '4 minutes'),
        (v_admin_id, v_admin_username, 'LOGOUT', NULL, '203.0.113.10',
         'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/121.0.0.0 Safari/537.36',
         v_now - interval '1 day');

    UPDATE users u
       SET feed_count = c.cnt
      FROM (
            SELECT m.id, count(f.id) AS cnt
              FROM seed_user m
              LEFT JOIN feeds f
                ON f.user_id = m.id
               AND f.visibility <> 'PRIVATE'
               AND f.hidden_at IS NULL
               AND f.deleted_at IS NULL
             GROUP BY m.id
           ) c
     WHERE u.id = c.id;

    UPDATE feeds f
       SET like_count = (SELECT count(*) FROM feed_likes l WHERE l.feed_id = f.id),
           bookmark_count = (SELECT count(*) FROM feed_bookmarks b WHERE b.feed_id = f.id),
           comment_count = (SELECT count(*) FROM comments c WHERE c.feed_id = f.id AND c.deleted_at IS NULL)
     WHERE f.id IN (SELECT id FROM seed_feed_id);

    UPDATE users u
       SET follower_count = (SELECT count(*) FROM follows f WHERE f.followee_id = u.id),
           following_count = (SELECT count(*) FROM follows f WHERE f.follower_id = u.id)
     WHERE u.id IN (SELECT id FROM seed_user);

    IF EXISTS (
        SELECT 1
          FROM seed_user s
          JOIN users u ON lower(u.username) = 'deleted_' || s.id::text
         WHERE s.n IN (13, 14)
    ) OR EXISTS (
        SELECT 1 FROM seed_user s
         WHERE s.n IN (13, 14) AND char_length('deleted_' || s.id::text) > 20
    ) THEN
        RAISE EXCEPTION '탈퇴 아이디 deleted_{id}를 만들 수 없습니다.';
    END IF;

    DELETE FROM user_social_accounts a
     USING seed_user s
     WHERE a.user_id = s.id AND s.n IN (13, 14);

    UPDATE users u
       SET username = 'deleted_' || u.id,
           email = NULL,
           password_hash = NULL,
           display_name = NULL,
           bio = NULL,
           region = NULL,
           profile_image_url = NULL,
           status = 'WITHDRAWN',
           deleted_at = u.withdrawal_requested_at + interval '31 days',
           updated_at = v_now
      FROM seed_user s
     WHERE u.id = s.id AND s.n IN (13, 14);

    -- 탈퇴 사유는 회원과 연결하지 않습니다. 날짜도 탈퇴 시각과 맞추지 않습니다.
    INSERT INTO withdrawal_reasons (reason, detail, requested_on) VALUES
        ('RARELY_USED', NULL, v_today - 16),
        ('PRIVACY', NULL, v_today - 22),
        ('MISSING_FEATURE', '저장한 장소가 지도에서 빠져서', v_today - 40),
        ('ETC', '그냥 잘 안 열게 됨', v_today - 9),
        ('OTHER_SERVICE', NULL, v_today - 55);

    IF (SELECT count(*) FROM users WHERE lower(email) LIKE '%@seed.pickong.local') <> 48 THEN
        RAISE EXCEPTION '시드 이메일이 48개가 아닙니다.';
    END IF;
    IF (SELECT count(*) FROM users u JOIN seed_user s ON s.id = u.id
         WHERE s.n IN (13, 14) AND u.status = 'WITHDRAWN' AND u.email IS NULL
           AND u.username = 'deleted_' || u.id::text AND u.display_name IS NULL) <> 2 THEN
        RAISE EXCEPTION '탈퇴 익명화가 맞지 않습니다.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM user_social_accounts a JOIN seed_user s ON s.id = a.user_id WHERE s.n IN (13, 14)
    ) THEN
        RAISE EXCEPTION '탈퇴 회원 소셜 연결이 남아 있습니다.';
    END IF;
    IF (SELECT count(*) FROM feeds f JOIN seed_user s ON s.id = f.user_id) <> 20 THEN
        RAISE EXCEPTION '게시물이 20개가 아닙니다.';
    END IF;
    IF (SELECT count(*) FROM feeds f JOIN users u ON u.id = f.user_id AND u.status = 'ACTIVE'
         WHERE f.user_id IN (SELECT id FROM seed_user)
           AND f.deleted_at IS NULL AND f.hidden_at IS NULL AND f.visibility = 'PUBLIC') <> 18 THEN
        RAISE EXCEPTION '콘텐츠 성과에 잡히는 글이 18개가 아닙니다.';
    END IF;
    IF (SELECT feed_count FROM users WHERE id = v_haneul) <> 3
       OR (SELECT feed_count FROM users WHERE id = (SELECT id FROM seed_user WHERE n = 16)) <> 0
       OR (SELECT feed_count FROM users WHERE id = (SELECT id FROM seed_user WHERE n = 17)) <> 0 THEN
        RAISE EXCEPTION '프로필 게시물 수가 맞지 않습니다.';
    END IF;
    IF (SELECT follower_count FROM users WHERE id = v_haneul) <> 12
       OR (SELECT following_count FROM users WHERE id = v_haneul) <> 2 THEN
        RAISE EXCEPTION '팔로우 수가 맞지 않습니다.';
    END IF;
    IF (SELECT like_count FROM feeds WHERE id = (SELECT id FROM seed_feed_id WHERE n = 1)) <> 7
       OR (SELECT comment_count FROM feeds WHERE id = (SELECT id FROM seed_feed_id WHERE n = 1)) <> 2
       OR (SELECT bookmark_count FROM feeds WHERE id = (SELECT id FROM seed_feed_id WHERE n = 1)) <> 3 THEN
        RAISE EXCEPTION '글 반응 수가 맞지 않습니다.';
    END IF;
    IF (SELECT count(*) FROM reports r JOIN seed_report x ON x.id = r.id WHERE r.status = 'PENDING') <> 4
       OR (SELECT count(*) FROM reports r JOIN seed_report x ON x.id = r.id WHERE r.status = 'RESOLVED') <> 4 THEN
        RAISE EXCEPTION '신고 상태가 맞지 않습니다.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM refunds r JOIN payments p ON p.id = r.payment_id
         WHERE p.order_id LIKE 'seed-ops-%' AND r.status = 'REQUESTED'
    ) THEN
        RAISE EXCEPTION '대기 중 환불이 있습니다.';
    END IF;
    IF (SELECT count(*) FROM collection_purchases cp JOIN payments p ON p.id = cp.payment_id
         WHERE p.order_id LIKE 'seed-ops-%' AND cp.status = 'ACTIVE') <> 2
       OR (SELECT count(*) FROM collection_purchases cp JOIN payments p ON p.id = cp.payment_id
            WHERE p.order_id = 'seed-ops-seojun' AND cp.status = 'REFUNDED') <> 1 THEN
        RAISE EXCEPTION '구매 상태가 맞지 않습니다.';
    END IF;
    IF (SELECT count(*) FROM collection_ratings WHERE collection_id = v_paid_col) <> 2 THEN
        RAISE EXCEPTION '별점이 2건이 아닙니다.';
    END IF;
    IF (SELECT count(*) FROM user_sanctions s JOIN seed_user u ON u.id = s.user_id WHERE s.ended_at IS NULL) <> 3 THEN
        RAISE EXCEPTION '열린 정지가 3건이 아닙니다.';
    END IF;
    IF (SELECT count(*) FROM user_sanctions s JOIN seed_user u ON u.id = s.user_id
         WHERE u.n = 10 AND s.end_reason = 'REVOKED' AND s.revoked_at = s.ended_at) <> 1 THEN
        RAISE EXCEPTION '해제된 제재가 없습니다.';
    END IF;
    IF (SELECT sale_enabled FROM collections WHERE id = v_paid_col) IS NOT TRUE
       OR (SELECT sale_enabled FROM collections WHERE id = v_hidden_col) IS NOT FALSE
       OR (SELECT hidden_at IS NOT NULL FROM collections WHERE id = v_hidden_col) IS NOT TRUE THEN
        RAISE EXCEPTION '컬렉션 판매 상태가 맞지 않습니다.';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM creators c WHERE c.user_id = v_haneul AND c.status = 'APPROVED'
    ) OR (SELECT status FROM users WHERE id = v_haneul) <> 'ACTIVE' THEN
        RAISE EXCEPTION '승인 크리에이터 상태가 맞지 않습니다.';
    END IF;
    IF (SELECT count(*) FROM daily_visits
         WHERE visitor_id = '00000000-0000-4000-8000-000000000001'::uuid) < 2 THEN
        RAISE EXCEPTION '재방문 기록이 없습니다.';
    END IF;

    UPDATE seed_meta
       SET admin_id = v_admin_id,
           admin_username = v_admin_username,
           fee_rate = v_fee_rate,
           fee_amount = v_fee,
           api_gemini = v_api_gemini,
           api_kakao = v_api_kakao;

    RAISE NOTICE '데모 시드 검사를 통과했습니다. 아래 조회는 관리자 화면이 읽는 테이블과 같습니다.';
END $$;

-- 관리자 화면이 읽는 값. 커밋 전에 출력됩니다.
SELECT '회원' AS 화면, u.status, count(*) AS 건수
  FROM users u
  JOIN seed_user s ON s.id = u.id
 GROUP BY u.status
 ORDER BY u.status;

SELECT '게시물' AS 화면,
       count(*) FILTER (WHERE f.visibility = 'PUBLIC' AND f.hidden_at IS NULL) AS 공개,
       count(*) FILTER (WHERE f.hidden_at IS NOT NULL) AS 숨김,
       count(*) FILTER (WHERE f.visibility = 'PRIVATE') AS 비공개
  FROM feeds f
  JOIN seed_user s ON s.id = f.user_id;

SELECT '콘텐츠 성과' AS 화면, count(*) AS 공개_활동중
  FROM feeds f
  JOIN users u ON u.id = f.user_id AND u.status = 'ACTIVE'
 WHERE f.deleted_at IS NULL AND f.hidden_at IS NULL AND f.visibility = 'PUBLIC'
   AND f.user_id IN (SELECT id FROM seed_user);

SELECT '신고' AS 화면, r.status, r.target_type, r.resolution_action, count(*) AS 건수
  FROM reports r
  JOIN seed_report x ON x.id = r.id
 GROUP BY r.status, r.target_type, r.resolution_action
 ORDER BY r.status, r.target_type;

SELECT '구매' AS 화면, pay.order_id, cp.status AS 구매, rf.status AS 환불, cp.amount, cp.fee_amount, cp.settlement_id IS NOT NULL AS 정산연결
  FROM collection_purchases cp
  JOIN payments pay ON pay.id = cp.payment_id
  LEFT JOIN refunds rf ON rf.payment_id = pay.id
 WHERE pay.order_id LIKE 'seed-ops-%'
 ORDER BY pay.order_id;

SELECT '정산' AS 화면, s.period_year, s.period_month, s.status, s.total_sales, s.total_fee, s.net_amount,
       s.paid_at IS NOT NULL AS 지급시각
  FROM creator_settlements s
 WHERE s.creator_id = (SELECT id FROM seed_user WHERE n = 1)
 ORDER BY s.period_year, s.period_month;

SELECT '정산 이벤트' AS 화면, e.action, e.from_status, e.to_status, e.reason
  FROM settlement_events e
 WHERE e.settlement_id IN (
       SELECT id FROM creator_settlements WHERE creator_id = (SELECT id FROM seed_user WHERE n = 1)
 )
 ORDER BY e.occurred_at, e.id;

SELECT '문의' AS 화면, i.status, i.type, count(*) AS 건수
  FROM user_inquiries i
  JOIN seed_user s ON s.id = i.user_id
 GROUP BY i.status, i.type
 ORDER BY i.status, i.type;

SELECT '제보' AS 화면, p.status, count(*) AS 건수
  FROM place_submissions p
  JOIN seed_user s ON s.id = p.submitter_user_id
 GROUP BY p.status
 ORDER BY p.status;

SELECT '정지' AS 화면, u.username, s.type, s.end_reason, s.suspended_until
  FROM user_sanctions s
  JOIN users u ON u.id = s.user_id
  JOIN seed_user su ON su.id = u.id
 ORDER BY s.ended_at NULLS FIRST, u.username;

SELECT '방문' AS 화면, count(DISTINCT visit_date) AS 일수, count(*) AS 행
  FROM daily_visits
 WHERE visitor_id IN (
       SELECT ('00000000-0000-4000-8000-' || lpad(to_hex(n), 12, '0'))::uuid
         FROM generate_series(1, 8) AS n
 );

SELECT '수수료·API' AS 화면, admin_username, fee_rate, fee_amount, api_gemini, api_kakao
  FROM seed_meta;

SELECT '메모' AS 화면, message FROM seed_note;

COMMIT;
