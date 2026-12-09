-- 운영 데모 시드 보강. Flyway 마이그레이션이 아닙니다.
-- ops-demo-seed.sql 을 먼저 실행한 DB 에 데이터를 더 얹습니다. 기본 시드의 회원 50명을 그대로 씁니다.
-- 한 트랜잭션입니다. 기본 시드가 없거나 이미 실행했으면 아무것도 쓰지 않고 멈춥니다.
-- 발표가 끝나면 ops-demo-delete.sh 로 기본 시드와 함께 지웁니다. 이 파일이 넣은 것도 같은 스크립트가 지웁니다.
--
-- 서버 (저장소 루트):
--   CONFIRM=ops-demo-extra bash backend/scripts/ops-demo-seed-extra.sh
--
-- 무엇을 넣는가
--   크리에이터 3명(등급 우수·프로 두 개를 새로 만듦), 유료 컬렉션 7개와 무료·비공개 컬렉션 3개, 장소 28곳
--   최근 3개월에 걸친 구매, 환불, 별점, 월별 정산(지급 완료·보류), 지난달 미마감 정산
--   VOC 문의 26건(유형·원인 분류 포함)과 개선 과제 6건, 신고, 제재, 장소 제보, 크리에이터 신청
--   글 40개, 댓글, 좋아요, 저장, 팔로우, 방문 기록. 사진 파일은 넣지 않습니다.
--
-- 시연에서 정산 월 마감을 눌러 볼 수 있도록 지난달 정산은 일부러 남겨 둡니다.
--   - 크리에이터 2명(유나, 민서)은 지난달 정산액이 최소 정산액(10만원)을 넘어 마감이 됩니다.
--   - 크리에이터 1명(호윤)은 정산액이 모자라 마감해도 만들어지지 않고 다음 달로 넘어갑니다.
--   자동 마감(매시 정각)이 시연 전에 먼저 마감하지 않도록 지난달 자동 마감 완료 기록이 없으면 넣습니다.
--
-- 기본 시드 회원의 가입일을 일부 앞당깁니다(1~44번). 최근 3개월 구매 기록이 가입일보다 앞서지 않게 하려는 것입니다.
-- 이 파일이 만든 행은 모두 데모 회원 소유이거나 주문번호가 seed-ops-x 로 시작합니다. 등급 두 개와 개선 과제,
-- 자동 마감 기록만 소유자가 없어서 ops-demo-delete.sql 이 따로 찾아 지웁니다.
--
-- 이 파일은 스스로 BEGIN 과 COMMIT 을 합니다. 반드시 ops-demo-seed-extra.sh 처럼 새 psql 세션에서 파일 하나만 실행합니다.

BEGIN;

-- 기본 시드 회원: 카카오 식별자 seed-kakao-NN 의 NN 이 회원 번호입니다. 탈퇴 완료 2명(13, 14)은 식별자가 없습니다.
CREATE TEMP TABLE xu (n integer PRIMARY KEY, id bigint NOT NULL UNIQUE) ON COMMIT DROP;
INSERT INTO xu (n, id)
SELECT substring(a.provider_id FROM 12)::integer, a.user_id
  FROM user_social_accounts a
 WHERE a.provider = 'KAKAO' AND a.provider_id LIKE 'seed-kakao-%';

-- 크리에이터 3명. 등급은 새로 만들 두 개와 기존 일반
CREATE TEMP TABLE xcreator (n integer PRIMARY KEY, grade text NOT NULL, category text NOT NULL, intro text NOT NULL, plan text NOT NULL) ON COMMIT DROP;
INSERT INTO xcreator (n, grade, category, intro, plan) VALUES
    (15, '우수', 'CAFE',
     '합정 망원 서촌 위주로 오전에 갈 수 있는 곳만 모읍니다.',
     '한 달에 한 리스트. 영업시간이 바뀐 곳은 다음 달 리스트에서 고칩니다.'),
    (16, '프로', 'FOOD',
     '성수 디저트와 을지로 노포를 직접 먹어 보고 적습니다.',
     '매주 한 곳씩 다녀오고, 줄 서는 시간대와 메뉴 가격을 같이 적습니다.'),
    (17, '일반', 'CULTURE',
     '종로 북촌 익선을 걸어서 반나절에 도는 코스를 만듭니다.',
     '점심 한 곳과 걷는 길 위주로 적고, 비 오는 날은 따로 표시합니다.');

-- 장소 28곳. 데모 크리에이터 소유라 삭제 스크립트가 데모 회원 소유로 찾아 지웁니다
CREATE TEMP TABLE xplace (code integer PRIMARY KEY, owner_n integer NOT NULL, name text NOT NULL, address text NOT NULL,
    category text NOT NULL, descr text NOT NULL, lng double precision NOT NULL, lat double precision NOT NULL, id bigint) ON COMMIT DROP;
INSERT INTO xplace (code, owner_n, name, address, category, descr, lng, lat) VALUES
    (1,  15, '망원 한 평 로스터리',     '서울 마포구 망원동',   'CAFE',       '원두는 매일 볶고 좌석은 네 개. 오전 열 시 전에 가야 앉음.', 126.9013, 37.5565),
    (2,  15, '합정 아침 빵집',          '서울 마포구 합정동',   'CAFE',       '아침 일곱 시 반에 열고 열한 시면 소금빵이 없음.',          126.9140, 37.5496),
    (3,  15, '연희 골목 브런치',        '서울 서대문구 연희동', 'RESTAURANT', '주말은 한 시간 대기. 평일 열한 시 전이 안전함.',            126.9318, 37.5667),
    (4,  15, '상수 창가 카페',          '서울 마포구 상수동',   'CAFE',       '창가 자리는 콘센트가 없음. 안쪽 긴 테이블에 있음.',          126.9227, 37.5478),
    (5,  15, '통인시장 옆 분식',        '서울 종로구 통인동',   'RESTAURANT', '시장 입구 오른쪽. 떡볶이는 점심 전에 끝남.',                 126.9690, 37.5807),
    (6,  15, '인왕산 자락 전망대',      '서울 종로구 누상동',   'PARK',       '계단이 길지만 해 질 무렵 서울 서쪽이 다 보임.',              126.9611, 37.5842),
    (7,  15, '서촌 골목 서점 카페',     '서울 종로구 체부동',   'CAFE',       '책을 사면 음료가 천 원 빠짐. 사진은 안쪽만 허용.',            126.9708, 37.5788),
    (8,  16, '성수 연무장 디저트',      '서울 성동구 성수동',   'CAFE',       '케이크는 오후 세 시면 두 종류만 남음. 포장 줄이 따로 있음.', 127.0560, 37.5446),
    (9,  16, '서울숲 앞 케이크집',      '서울 성동구 성수동',   'CAFE',       '생크림이 가벼운 편. 일요일은 예약 없이 못 들어감.',          127.0443, 37.5470),
    (10, 16, '성수 수제 푸딩 가게',     '서울 성동구 성수동',   'CAFE',       '푸딩은 하루 서른 개. 다 나가면 문을 닫음.',                 127.0535, 37.5427),
    (11, 16, '성수 베이글 골목',        '서울 성동구 성수동',   'RESTAURANT', '베이글은 아침에만 따뜻함. 크림치즈는 따로 사야 함.',          127.0576, 37.5439),
    (12, 16, '뚝섬 한강 야경 자리',     '서울 광진구 자양동',   'PARK',       '해 지고 나서가 좋음. 돗자리는 오른쪽 잔디 쪽이 넓음.',        127.0670, 37.5313),
    (13, 16, '성수 소금빵 전문점',      '서울 성동구 성수동',   'CAFE',       '소금빵 두 개 한도. 오픈 직후가 제일 큼.',                   127.0591, 37.5461),
    (14, 16, '을지로 골뱅이 노포',      '서울 중구 을지로3가',  'RESTAURANT', '현금만 받음. 소면 추가는 천 원.',                          126.9918, 37.5662),
    (15, 16, '을지로 노가리 골목',      '서울 중구 을지로3가',  'STREET',     '저녁 여섯 시부터 골목에 테이블이 나옴. 소란스러움.',          126.9940, 37.5655),
    (16, 16, '청계천 뒤 국밥집',        '서울 중구 산림동',     'RESTAURANT', '점심 시간 지나면 한산함. 깍두기가 맛있음.',                  126.9925, 37.5675),
    (17, 16, '을지로 인쇄골목 카페',    '서울 중구 을지로3가',   'CAFE',       '인쇄소 사이 이층. 간판이 작아 지나치기 쉬움.',               126.9902, 37.5668),
    (18, 16, '충무로 쫄면집',           '서울 중구 충무로',     'RESTAURANT', '쫄면은 매운 맛과 보통 맛 중 고름. 만두는 필수.',              126.9946, 37.5617),
    (19, 17, '종로 점심 백반집',        '서울 종로구 낙원동',   'RESTAURANT', '백반은 여덟 가지 반찬. 열두 시 반에 줄이 짧음.',              126.9898, 37.5730),
    (20, 17, '종로3가 돈가스',          '서울 종로구 종로3가',  'RESTAURANT', '돈가스가 두꺼움. 소스는 따로 달라고 해야 함.',                126.9913, 37.5709),
    (21, 17, '북촌 한옥 찻집',          '서울 종로구 가회동',   'CAFE',       '마루 자리는 신발을 벗음. 전통차는 두 종류.',                  126.9855, 37.5826),
    (22, 17, '익선 닭곰탕',             '서울 종로구 익선동',   'RESTAURANT', '국물이 진해서 간이 센 편. 밥 리필 됨.',                      126.9893, 37.5738),
    (23, 17, '삼청동 수제비',           '서울 종로구 삼청동',   'RESTAURANT', '수제비는 반죽이 두꺼움. 겉절이가 같이 나옴.',                126.9822, 37.5836),
    (24, 17, '북촌 전망 골목',          '서울 종로구 가회동',   'STREET',     '한옥 지붕 사이로 서울 시내가 보이는 골목. 조용히 걸어야 함.',  126.9852, 37.5824),
    (25, 1,  '반포 달빛광장 벤치',      '서울 서초구 반포동',   'PARK',       '분수 시간 맞춰 가면 좌석이 없음. 저녁 아홉 시 이후가 한산.',  126.9970, 37.5101),
    (26, 1,  '망원 한강공원 선착장',    '서울 마포구 망원동',   'PARK',       '자전거 길이 겹쳐서 돗자리는 강쪽 말고 안쪽에 펴야 함.',      126.8956, 37.5558),
    (27, 1,  '여의도 샛강 산책로',      '서울 영등포구 여의도동', 'PARK',     '그늘이 길어서 낮에도 걷기 좋음. 화장실이 적음.',             126.9268, 37.5200),
    (28, 1,  '노들섬 잔디 언덕',        '서울 용산구 이촌동',   'PARK',       '언덕 위가 바람이 셈. 돗자리는 아래쪽이 편함.',               126.9578, 37.5176);

-- 컬렉션 10개. price 가 있으면 유료. sold 는 구매 기록을 만들 대상(period 0=이번 달, 1=지난달, 2=두 달 전, 3=세 달 전)
CREATE TEMP TABLE xcol (code text PRIMARY KEY, owner_n integer NOT NULL, title text NOT NULL, descr text NOT NULL,
    price integer, visibility text NOT NULL, pin_color text NOT NULL, place_codes integer[] NOT NULL,
    born_period integer NOT NULL, id bigint, version_id bigint) ON COMMIT DROP;
INSERT INTO xcol (code, owner_n, title, descr, price, visibility, pin_color, place_codes, born_period) VALUES
    ('A', 15, '합정 망원 오전 카페',  '열한 시 전에 앉을 수 있는 합정 망원 카페 네 곳. 영업시간은 가기 전에 확인.',          7900, 'PUBLIC',  'GREEN', ARRAY[1,2,3,4], 3),
    ('B', 15, '서촌 반나절 산책',     '통인시장 분식에서 인왕산 전망대까지 걸어서 반나절. 계단이 있어 편한 신발 필요.',        5900, 'PUBLIC',  'LIME',  ARRAY[5,6,7],   3),
    ('C', 16, '성수 디저트 지도',     '성수 디저트 다섯 곳. 몇 시에 가야 남아 있는지 곳마다 적음.',                           8900, 'PUBLIC',  'BROWN', ARRAY[8,9,10,11,13], 3),
    ('D', 16, '을지로 노포 메뉴판',   '현금만 받는 곳과 줄 서는 시간대, 메뉴 가격까지 적은 을지로 노포 다섯 곳.',            9900, 'PUBLIC',  'GREEN', ARRAY[14,15,16,17,18], 3),
    ('E', 17, '종로 점심 여섯 곳',    '종로3가 근처에서 점심시간에 줄이 짧은 곳 위주.',                                       3900, 'PUBLIC',  'LIME',  ARRAY[19,20,22,23], 3),
    ('F', 17, '북촌 반나절 코스',     '북촌 한옥 찻집에서 전망 골목까지. 조용히 걷는 구간이 많음.',                           2900, 'PUBLIC',  'BROWN', ARRAY[21,24,22], 3),
    ('G', 1,  '비 온 날 한강 코스',   '비 그치고 나서 가기 좋은 한강 네 곳. 돗자리 위치까지 적음.',                          6900, 'PUBLIC',  'GREEN', ARRAY[25,26,27,28], 1),
    ('H', 16, '서울숲 가는 길',       '서울숲 근처 케이크집과 한강 자리를 잇는 무료 코스.',                                   NULL, 'PUBLIC',  'LIME',  ARRAY[9,12], 3),
    ('I', 15, '혼자 가기 좋은 카페',  '혼자 앉아도 눈치 안 보이는 카페 두 곳.',                                               NULL, 'PUBLIC',  'GREEN', ARRAY[1,4], 2),
    ('J', 17, '가 보고 싶은 곳',      '다음에 갈 곳 메모.',                                                                    NULL, 'PRIVATE', 'BROWN', ARRAY[21], 2);

-- 구매 계획: 컬렉션, 기간, 건수. 지난달 건수는 지난달 말 7일을 빼고도 정산 대상이 되도록 넉넉히 둠
CREATE TEMP TABLE xsale (code text NOT NULL, period integer NOT NULL, cnt integer NOT NULL, PRIMARY KEY (code, period)) ON COMMIT DROP;
INSERT INTO xsale (code, period, cnt) VALUES
    ('A', 3, 7),  ('A', 2, 12), ('A', 1, 17), ('A', 0, 2),
    ('B', 2, 9),  ('B', 1, 16), ('B', 0, 4),
    ('C', 3, 4),  ('C', 2, 9),  ('C', 1, 13), ('C', 0, 6),
    ('D', 2, 6),  ('D', 1, 10), ('D', 0, 4),
    ('E', 3, 4),  ('E', 2, 6),  ('E', 1, 9),  ('E', 0, 4),
    ('F', 2, 4),  ('F', 1, 6),  ('F', 0, 3),
    ('G', 0, 7);

-- 실행 중에 만든 구매 기록(환불·정산 계산용)
CREATE TEMP TABLE xpur (id bigint PRIMARY KEY, code text NOT NULL, period integer NOT NULL, buyer_id bigint NOT NULL,
    seller_id bigint NOT NULL, payment_id bigint NOT NULL, created_at timestamptz NOT NULL, viewed boolean NOT NULL) ON COMMIT DROP;

-- 크리에이터 신청(심사 대기·거절)
CREATE TEMP TABLE xapp (n integer PRIMARY KEY, category text NOT NULL, intro text NOT NULL, plan text NOT NULL, status text NOT NULL, rejection text, age_days integer NOT NULL) ON COMMIT DROP;
INSERT INTO xapp (n, category, intro, plan, status, rejection, age_days) VALUES
    (18, 'FOOD',    '망원 시장 먹거리를 줄 서는 시간까지 적어 보려고 합니다.', '주말마다 시장을 돌고 한 곳씩 글을 씁니다.', 'PENDING', NULL, 3),
    (19, 'TRAVEL',  '한강 따라 걷는 코스를 구간별로 정리하겠습니다.', '구간마다 화장실과 쉴 곳을 같이 적습니다.', 'PENDING', NULL, 1),
    (20, 'CULTURE', '성수 공방 전시를 모아 보고 싶습니다.', '전시가 바뀔 때마다 목록을 고칩니다.', 'REJECTED',
         '소개가 전시 이름 나열에 가까워 이번엔 보류합니다. 다녀온 기록을 더 쌓고 다시 넣어 주세요.', 9);

DO $$
DECLARE
    v_now timestamptz := now();
    v_today date;
    v_dom integer;
    v_m0 date;
    v_ms timestamptz[];
    v_admin_id bigint;
    v_off integer;
    v_i integer;
    v_k integer;
    v_row record;
    v_s record;
    v_c record;
    v_id bigint;
    v_pay bigint;
    v_ts timestamptz;
    v_day integer;
    v_len integer;
    v_hash integer;
    v_buyers integer[];
    v_buyer_n integer;
    v_buyer_id bigint;
    v_buyer_at timestamptz;
    v_amount integer;
    v_rate numeric;
    v_fee integer;
    v_seq integer := 0;
    v_total bigint;
    v_fees bigint;
    v_stl bigint;
    v_cutoff timestamptz;
    v_grade_id bigint;
    v_app_id bigint;
    v_creator_id bigint;
    v_at timestamptz;
BEGIN
    IF (SELECT count(*) FROM xu) <> 48 THEN
        RAISE EXCEPTION '기본 데모 시드가 없습니다. 먼저 ops-demo-seed.sh 를 실행하세요.';
    END IF;
    IF EXISTS (SELECT 1 FROM payments WHERE order_id LIKE 'seed-ops-x%') THEN
        RAISE EXCEPTION '추가 데모 주문번호가 이미 있습니다. 이미 실행한 DB 입니다.';
    END IF;
    IF EXISTS (SELECT 1 FROM creator_grades WHERE name IN ('우수', '프로')) THEN
        RAISE EXCEPTION '크리에이터 등급 우수 또는 프로가 이미 있습니다. 같은 이름을 새로 만들 수 없어 멈춥니다.';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM creator_grades WHERE name = '일반') THEN
        RAISE EXCEPTION '크리에이터 등급 일반이 없습니다.';
    END IF;
    IF EXISTS (SELECT 1 FROM creators c JOIN xu ON xu.id = c.user_id WHERE xu.n IN (15, 16, 17)) THEN
        RAISE EXCEPTION '추가 크리에이터가 될 데모 회원(15, 16, 17)이 이미 크리에이터입니다.';
    END IF;

    SELECT a.id INTO v_admin_id
      FROM admins a
     WHERE a.status = 'ACTIVE' AND a.role IN ('SUPER_ADMIN', 'OPERATOR')
     ORDER BY CASE a.role WHEN 'SUPER_ADMIN' THEN 0 ELSE 1 END, a.id
     LIMIT 1;
    IF v_admin_id IS NULL THEN
        RAISE EXCEPTION 'ACTIVE 상태의 SUPER_ADMIN 또는 OPERATOR가 없어 처리 이력을 붙일 수 없습니다.';
    END IF;

    -- 달 경계(서울 시간). v_ms[0]=이번 달 1일, [1]=지난달 1일, [2]=두 달 전, [3]=세 달 전, [4]=네 달 전
    v_today := (v_now AT TIME ZONE 'Asia/Seoul')::date;
    v_dom := extract(day FROM v_today)::integer;
    v_m0 := date_trunc('month', v_today)::date;
    FOR v_off IN 0..4 LOOP
        v_ms[v_off] := ((v_m0 - make_interval(months => v_off))::timestamp) AT TIME ZONE 'Asia/Seoul';
    END LOOP;

    -- 1. 등급 두 개. 수수료율은 0~1, 소수 둘째 자리
    INSERT INTO creator_grades (name, fee_rate) VALUES ('우수', 0.20), ('프로', 0.10);

    -- 2. 회원 가입일 앞당기기. 1~44번만(45번 이후는 최근 가입으로 둠). updated_at 은 건드리지 않음
    UPDATE users u
       SET created_at = LEAST(u.created_at, v_ms[3] - make_interval(days => 60 - (xu.n * 37) % 40))
      FROM xu
     WHERE xu.id = u.id AND xu.n <= 44 AND xu.n NOT IN (7, 8, 9, 11, 12);

    -- 3. 크리에이터 3명: 신청 승인 → 크리에이터 → 상태 이력
    FOR v_row IN SELECT c.*, xu.id AS user_id FROM xcreator c JOIN xu ON xu.n = c.n ORDER BY c.n LOOP
        v_ts := v_ms[3] - interval '3 days';
        SELECT g.id INTO v_grade_id FROM creator_grades g WHERE g.name = v_row.grade;
        INSERT INTO creator_applications (user_id, category, intro, plan, status, submitted_at, reviewer_admin_id, reviewed_at)
        VALUES (v_row.user_id, v_row.category, v_row.intro, v_row.plan, 'APPROVED', v_ts - interval '2 days', v_admin_id, v_ts)
        RETURNING id INTO v_app_id;
        INSERT INTO creators (user_id, approved_application_id, grade_id, status, approved_at)
        VALUES (v_row.user_id, v_app_id, v_grade_id, 'APPROVED', v_ts)
        RETURNING id INTO v_creator_id;
        INSERT INTO creator_status_histories (creator_id, status, changed_by, application_id, changed_at, reason)
        VALUES (v_creator_id, 'APPROVED', v_admin_id, v_app_id, v_ts, '신청 내용 확인하고 승인');
    END LOOP;

    -- 크리에이터 신청 대기 2건, 거절 1건
    FOR v_row IN SELECT a.*, xu.id AS user_id FROM xapp a JOIN xu ON xu.n = a.n ORDER BY a.n LOOP
        v_ts := v_now - make_interval(days => v_row.age_days);
        IF v_row.status = 'PENDING' THEN
            INSERT INTO creator_applications (user_id, category, intro, plan, status, submitted_at)
            VALUES (v_row.user_id, v_row.category, v_row.intro, v_row.plan, 'PENDING', v_ts);
        ELSE
            INSERT INTO creator_applications (user_id, category, intro, plan, status, submitted_at, reviewer_admin_id, reviewed_at, rejection_reason)
            VALUES (v_row.user_id, v_row.category, v_row.intro, v_row.plan, 'REJECTED', v_ts, v_admin_id, v_ts + interval '1 day', v_row.rejection);
        END IF;
    END LOOP;

    -- 4. 장소 28곳 (지역은 비워 둠. 좌표 트리거가 시군구 이름을 채움)
    FOR v_row IN SELECT p.*, xu.id AS owner_id FROM xplace p JOIN xu ON xu.n = p.owner_n ORDER BY p.code LOOP
        INSERT INTO places (name, address, location, category, source_type, visibility, description, owner_id, created_at, updated_at)
        VALUES (v_row.name, v_row.address,
                ST_SetSRID(ST_MakePoint(v_row.lng, v_row.lat), 4326)::geography,
                v_row.category, 'CUSTOM', 'PUBLIC', v_row.descr, v_row.owner_id,
                v_ms[3] - interval '2 days', v_ms[3] - interval '2 days')
        RETURNING id INTO v_id;
        UPDATE xplace SET id = v_id WHERE code = v_row.code;
    END LOOP;

    -- 5. 컬렉션 10개: 컬렉션 → 소유자 저장 장소 → 컬렉션 장소 → (유료면) 판매 버전
    FOR v_row IN SELECT c.*, xu.id AS owner_id FROM xcol c JOIN xu ON xu.n = c.owner_n ORDER BY c.code LOOP
        v_ts := v_ms[v_row.born_period] + interval '12 hours';
        INSERT INTO collections (owner_id, title, description, visibility, is_listed, pin_color, price, place_count, sale_enabled, created_at, updated_at)
        VALUES (v_row.owner_id, v_row.title, v_row.descr, v_row.visibility, v_row.visibility = 'PUBLIC', v_row.pin_color,
                v_row.price, 0, false, v_ts, v_ts)
        RETURNING id INTO v_id;
        UPDATE xcol SET id = v_id WHERE code = v_row.code;

        INSERT INTO saved_places (user_id, place_id, visit_status, visited_at, source_type, created_at, updated_at)
        SELECT v_row.owner_id, p.id, 'VISITED', v_ts - interval '3 days', 'CUSTOM', v_ts - interval '3 days', v_ts - interval '3 days'
          FROM unnest(v_row.place_codes) AS t(code)
          JOIN xplace p ON p.code = t.code
         WHERE NOT EXISTS (SELECT 1 FROM saved_places s WHERE s.user_id = v_row.owner_id AND s.place_id = p.id);

        INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order)
        SELECT v_id, s.id, s.place_id, t.ord - 1
          FROM unnest(v_row.place_codes) WITH ORDINALITY AS t(code, ord)
          JOIN xplace p ON p.code = t.code
          JOIN saved_places s ON s.user_id = v_row.owner_id AND s.place_id = p.id;

        UPDATE collections
           SET place_count = cardinality(v_row.place_codes), sale_enabled = (v_row.price IS NOT NULL), updated_at = v_ts
         WHERE id = v_id;

        IF v_row.price IS NOT NULL THEN
            IF collection_public_place_count(v_id) < 3 THEN
                RAISE EXCEPTION '유료 컬렉션 %의 공개 장소가 3곳 미만입니다.', v_row.code;
            END IF;
            INSERT INTO collection_versions (collection_id, version_no, title, description, place_count, pin_color,
                                             fingerprint_version, content_fingerprint, created_at)
            VALUES (v_id, 1, v_row.title, v_row.descr, cardinality(v_row.place_codes), v_row.pin_color, 1,
                    decode(md5('ops-seed-extra-' || v_row.code) || md5('ops-seed-extra-b-' || v_row.code), 'hex'), v_ts)
            RETURNING id INTO v_pay;
            UPDATE xcol SET version_id = v_pay WHERE code = v_row.code;
            INSERT INTO collection_version_places (version_id, place_id, place_public_id, position, place_name, address, location, category)
            SELECT v_pay, p.id, p.public_id, t.ord - 1, p.name, p.address, p.location, p.category
              FROM unnest(v_row.place_codes) WITH ORDINALITY AS t(code, ord)
              JOIN xplace xp ON xp.code = t.code
              JOIN places p ON p.id = xp.id;
        END IF;
    END LOOP;

    -- 6. 구매: 기간 순서(오래된 것부터)로 구매자를 차례로 뽑음. 가입일이 앞당겨진 1~40번이 먼저 나오고, 41번 이후는 뒤에 나옴
    FOR v_row IN SELECT * FROM xcol WHERE price IS NOT NULL ORDER BY code LOOP
        SELECT array_agg(n ORDER BY CASE WHEN n <= 44 THEN 0 ELSE 1 END, md5(v_row.code || n::text))
          INTO v_buyers
          FROM xu
         WHERE n NOT IN (7, 8, 9, 11, 12) AND n <> v_row.owner_n;
        v_hash := abs(hashtext(v_row.code));
        v_i := 0;
        SELECT c.id INTO v_creator_id FROM creators c JOIN xu ON xu.id = c.user_id WHERE xu.n = v_row.owner_n;
        SELECT g.fee_rate INTO v_rate FROM creators c JOIN creator_grades g ON g.id = c.grade_id WHERE c.id = v_creator_id;
        IF v_rate IS NULL THEN
            SELECT g.fee_rate INTO v_rate FROM creator_grades g WHERE g.name = '일반';
        END IF;
        FOR v_s IN SELECT * FROM xsale WHERE code = v_row.code ORDER BY period DESC LOOP
            FOR v_k IN 1..v_s.cnt LOOP
                v_i := v_i + 1;
                v_buyer_n := v_buyers[v_i];
                IF v_buyer_n IS NULL THEN
                    RAISE EXCEPTION '컬렉션 %의 구매자가 모자랍니다(%건).', v_row.code, v_i;
                END IF;
                SELECT id, created_at INTO v_buyer_id, v_buyer_at FROM users WHERE id = (SELECT id FROM xu WHERE n = v_buyer_n);

                IF v_s.period = 0 THEN
                    v_len := GREATEST(v_dom - 2, 1);
                    v_day := 1 + (v_k * 7919 + v_hash) % v_len;
                ELSIF v_k % 5 = 0 THEN
                    v_day := 24 + (v_k * 7) % 5;
                ELSE
                    v_day := 2 + (v_k * 7919 + v_hash) % 21;
                END IF;
                v_ts := v_ms[v_s.period] + make_interval(days => v_day - 1, hours => 8 + (v_k * 5) % 15, mins => (v_k * 13 + v_hash) % 60);
                v_ts := GREATEST(v_ts, v_buyer_at + interval '1 day');
                v_ts := LEAST(v_ts, v_now - interval '3 hours' - make_interval(mins => v_i));

                v_seq := v_seq + 1;
                v_amount := v_row.price;
                v_fee := round(v_amount * v_rate)::integer;
                INSERT INTO payments (order_id, user_id, purpose, target_id, amount, status, payment_key, method, approved_at, created_at, updated_at)
                VALUES ('seed-ops-x' || lpad(v_seq::text, 3, '0'), v_buyer_id, 'COLLECTION', v_row.id, v_amount, 'APPROVED',
                        'seed-pay-x' || lpad(v_seq::text, 3, '0'), '카드', v_ts, v_ts, v_ts)
                RETURNING id INTO v_pay;
                INSERT INTO collection_purchases (collection_id, user_id, seller_id, payment_id, collection_version_id,
                                                  amount, fee_rate, fee_amount, status, first_viewed_at, settlement_id, created_at, updated_at)
                VALUES (v_row.id, v_buyer_id, (SELECT id FROM xu WHERE n = v_row.owner_n), v_pay, v_row.version_id,
                        v_amount, v_rate, v_fee, 'ACTIVE',
                        CASE WHEN (v_k + v_hash) % 10 < 3 THEN NULL ELSE LEAST(v_ts + make_interval(hours => 1 + (v_k * 7) % 30), v_now - interval '1 minute') END,
                        NULL, v_ts, v_ts)
                RETURNING id INTO v_id;
                INSERT INTO xpur (id, code, period, buyer_id, seller_id, payment_id, created_at, viewed)
                VALUES (v_id, v_row.code, v_s.period, v_buyer_id, (SELECT id FROM xu WHERE n = v_row.owner_n), v_pay, v_ts,
                        (SELECT first_viewed_at IS NOT NULL FROM collection_purchases WHERE id = v_id));
            END LOOP;
        END LOOP;
    END LOOP;

    -- 7. 환불 6건: 완료 3건(열람 전), 반려 3건(열람 후라 규정상 반려). 승인 대기 환불은 승인 시 실제 PG 취소가 일어나므로 넣지 않음
    v_i := 0;
    FOR v_row IN
        SELECT * FROM (VALUES
            (2, false, 'COMPLETED', 'NOT_AS_DESCRIBED', '설명에는 오전 영업이라고 했는데 가 보니 문을 안 열었어요.', NULL::text),
            (1, false, 'COMPLETED', 'CLOSED_PLACES',    '두 곳이 폐업해서 쓸 수 없는 목록이에요.',                   NULL),
            (0, false, 'COMPLETED', 'WRONG_PURCHASE',   '다른 컬렉션을 산 걸 바로 알았습니다.',                       NULL),
            (2, true,  'REJECTED',  'ETC',              '생각했던 코스가 아니라서 환불하고 싶어요.',                  '장소를 확인한 뒤의 환불이라 이번 건은 반려합니다.'),
            (1, true,  'REJECTED',  'NOT_AS_DESCRIBED', '사진이 달라서 환불을 요청합니다.',                           '컬렉션을 열어 본 뒤에는 환불이 불가능합니다.'),
            (0, true,  'REJECTED',  'DUPLICATE',        '실수로 두 번 눌렀어요.',                                      '결제는 한 건이고 열람 이력이 있어 반려합니다.')
        ) AS r(period, viewed, status, reason, detail, reject_reason)
    LOOP
        v_i := v_i + 1;
        SELECT p.* INTO v_c
          FROM xpur p
         WHERE p.period = v_row.period AND p.viewed = v_row.viewed
           AND p.period <= 2
           AND p.created_at < v_ms[v_row.period] + interval '20 days'
           AND p.created_at <= v_now - interval '3 days'
           AND NOT EXISTS (SELECT 1 FROM refunds r WHERE r.payment_id = p.payment_id)
         ORDER BY md5(p.id::text || v_i::text)
         LIMIT 1;
        IF v_c.id IS NULL THEN
            RAISE EXCEPTION '환불 % 대상 구매를 찾지 못했습니다(기간 %, 열람 %).', v_i, v_row.period, v_row.viewed;
        END IF;
        v_at := v_c.created_at + interval '6 hours';
        IF v_row.status = 'COMPLETED' THEN
            INSERT INTO refunds (payment_id, requested_by, reason, detail, status, handled_by, reject_reason,
                                 pg_cancel_key, processed_at, completed_at, created_at, updated_at)
            VALUES (v_c.payment_id, v_c.buyer_id, v_row.reason, v_row.detail, 'COMPLETED', v_admin_id, NULL,
                    'seed-cancel-x' || lpad(v_i::text, 2, '0'), v_at + interval '40 minutes', v_at + interval '40 minutes', v_at, v_at + interval '40 minutes');
            UPDATE collection_purchases SET status = 'REFUNDED', updated_at = v_at + interval '40 minutes' WHERE id = v_c.id;
        ELSE
            INSERT INTO refunds (payment_id, requested_by, reason, detail, status, handled_by, reject_reason,
                                 pg_cancel_key, processed_at, completed_at, created_at, updated_at)
            VALUES (v_c.payment_id, v_c.buyer_id, v_row.reason, v_row.detail, 'REJECTED', v_admin_id, v_row.reject_reason,
                    NULL, v_at + interval '5 hours', NULL, v_at, v_at + interval '5 hours');
        END IF;
    END LOOP;
    IF (SELECT count(*) FROM refunds r JOIN payments p ON p.id = r.payment_id WHERE p.order_id LIKE 'seed-ops-x%') <> 6 THEN
        RAISE EXCEPTION '환불이 6건이 아닙니다.';
    END IF;

    -- 별점: 열람한 구매 중 절반
    INSERT INTO collection_ratings (collection_id, user_id, score, created_at, updated_at)
    SELECT cp.collection_id, cp.user_id,
           (ARRAY[5, 5, 4, 5, 3, 4, 5, 2, 4, 5])[1 + (cp.id % 10)::integer]::smallint,
           cp.first_viewed_at + interval '1 day', cp.first_viewed_at + interval '1 day'
      FROM collection_purchases cp
      JOIN xpur p ON p.id = cp.id
     WHERE cp.status = 'ACTIVE' AND cp.first_viewed_at IS NOT NULL AND cp.id % 2 = 0
       AND cp.first_viewed_at + interval '1 day' < v_now;

    -- 8. 정산. 두 달 전과 세 달 전 두 달만 마감하고, 지난달은 남겨 시연에서 마감하게 함
    --    정산 대상: 판매 후 7일이 지난 구매(그 달 말 기준), 환불 완료가 아닌 구매, 아직 정산에 안 묶인 구매
    --    합계에서 수수료를 뺀 금액이 10만원 이상일 때만 마감함. 모자라면 다음 달로 넘어감
    FOR v_off IN REVERSE 3..2 LOOP
        v_cutoff := v_ms[v_off - 1];
        FOR v_c IN SELECT n, id FROM xu WHERE n IN (15, 16, 17) ORDER BY n LOOP
            SELECT coalesce(sum(cp.amount), 0), coalesce(sum(cp.fee_amount), 0)
              INTO v_total, v_fees
              FROM collection_purchases cp
             WHERE cp.seller_id = v_c.id AND cp.status = 'ACTIVE' AND cp.settlement_id IS NULL
               AND cp.created_at + interval '168 hours' <= v_cutoff
               AND NOT EXISTS (SELECT 1 FROM refunds r WHERE r.payment_id = cp.payment_id AND r.status <> 'REJECTED');
            IF v_total - v_fees >= 100000 THEN
                v_ts := v_cutoff + interval '5 minutes';
                INSERT INTO creator_settlements (creator_id, period_year, period_month, total_sales, total_fee, net_amount,
                                                 status, confirmed_at, paid_at, created_at, updated_at)
                VALUES (v_c.id, extract(year FROM v_ms[v_off] AT TIME ZONE 'Asia/Seoul')::integer,
                        extract(month FROM v_ms[v_off] AT TIME ZONE 'Asia/Seoul')::integer,
                        v_total, v_fees, v_total - v_fees,
                        CASE WHEN v_c.n = 16 AND v_off = 2 THEN 'HELD' ELSE 'PAID' END,
                        CASE WHEN v_c.n = 16 AND v_off = 2 THEN NULL ELSE v_ts + interval '30 minutes' END,
                        CASE WHEN v_c.n = 16 AND v_off = 2 THEN NULL ELSE v_ts + interval '2 hours' END,
                        v_ts, CASE WHEN v_c.n = 16 AND v_off = 2 THEN v_ts + interval '1 day' ELSE v_ts + interval '2 hours' END)
                RETURNING id INTO v_stl;
                UPDATE collection_purchases cp
                   SET settlement_id = v_stl
                 WHERE cp.seller_id = v_c.id AND cp.status = 'ACTIVE' AND cp.settlement_id IS NULL
                   AND cp.created_at + interval '168 hours' <= v_cutoff
                   AND NOT EXISTS (SELECT 1 FROM refunds r WHERE r.payment_id = cp.payment_id AND r.status <> 'REJECTED');
                INSERT INTO settlement_events (settlement_id, admin_id, action, from_status, to_status, reason, occurred_at)
                VALUES (v_stl, NULL, 'CLOSE', NULL, 'PENDING', NULL, v_ts);
                IF v_c.n = 16 AND v_off = 2 THEN
                    INSERT INTO settlement_events (settlement_id, admin_id, action, from_status, to_status, reason, occurred_at)
                    VALUES (v_stl, v_admin_id, 'HOLD', 'PENDING', 'HELD', '계좌 확인 전이라 이번 달은 보류', v_ts + interval '1 day');
                END IF;
            END IF;
        END LOOP;
    END LOOP;

    -- 자동 마감 완료 기록. 없으면 넣어서 시연 전에 자동 마감이 지난달 미마감 건을 먼저 처리하지 않게 함
    INSERT INTO settlement_auto_runs (period, completed_at)
    SELECT (v_ms[o] AT TIME ZONE 'Asia/Seoul')::date, v_now
      FROM generate_series(1, 3) AS o
     WHERE NOT EXISTS (SELECT 1 FROM settlement_auto_runs r WHERE r.period = (v_ms[o] AT TIME ZONE 'Asia/Seoul')::date);

    RAISE NOTICE '추가 데모 구매 %건, 정산 %건을 넣었습니다.', v_seq,
        (SELECT count(*) FROM creator_settlements s JOIN xu ON xu.id = s.creator_id WHERE xu.n IN (15, 16, 17));
END $$;

-- 글 40개. 작성자는 가입일을 앞당긴 회원 중에서 고름. 2개는 비공개
CREATE TEMP TABLE xfeed (i integer PRIMARY KEY, content text NOT NULL, visibility text NOT NULL, place_code integer, id bigint, user_id bigint, ts timestamptz) ON COMMIT DROP;
INSERT INTO xfeed (i, content, visibility, place_code) VALUES
    (1,  '합정 아침 빵집 일곱 시 반에 갔더니 소금빵이 막 나옴. 열 시 넘으면 없다는 말이 맞았음.', 'PUBLIC', 2),
    (2,  '망원 로스터리는 좌석이 네 개라 못 앉고 서서 마심. 원두는 사 옴.', 'PUBLIC', 1),
    (3,  '연희 브런치는 평일 열한 시에 가니 바로 앉음. 에그 베네딕트가 짭짤함.', 'PUBLIC', 3),
    (4,  '상수 카페 창가는 콘센트가 없어서 안쪽 긴 테이블로 옮김. 조용해서 일은 됨.', 'PUBLIC', 4),
    (5,  '통인시장 분식 떡볶이는 열두 시 반에 이미 다 팔렸음. 순대만 먹음.', 'PUBLIC', 5),
    (6,  '인왕산 전망대는 계단이 길다. 해 질 때 올라가니 서쪽 하늘이 다 보임.', 'PUBLIC', 6),
    (7,  '서촌 서점 카페에서 책 한 권 사고 음료 천 원 할인받음. 사진은 안쪽만 가능.', 'PUBLIC', 7),
    (8,  '성수 연무장 디저트 오후 세 시에 갔더니 케이크가 두 종류. 포장 줄이 더 짧음.', 'PUBLIC', 8),
    (9,  '서울숲 앞 케이크집 일요일은 예약 안 하면 입장이 안 됨. 헛걸음함.', 'PUBLIC', 9),
    (10, '성수 푸딩은 하루 서른 개라 열두 시에 완판. 다음엔 오픈런.', 'PUBLIC', 10),
    (11, '성수 베이글 골목은 아침에만 따끈함. 크림치즈는 따로 사야 해서 추가 비용.', 'PUBLIC', 11),
    (12, '뚝섬 한강 야경 자리는 해 지고 나서가 낫다. 돗자리는 오른쪽이 넓음.', 'PUBLIC', 12),
    (13, '성수 소금빵 전문점은 두 개 한도. 오픈 직후 줄이 이십 분.', 'PUBLIC', 13),
    (14, '을지로 골뱅이 노포는 현금만 받음. 소면 추가는 천 원이었음.', 'PUBLIC', 14),
    (15, '을지로 노가리 골목은 여섯 시부터 테이블이 나옴. 시끄럽지만 분위기는 좋음.', 'PUBLIC', 15),
    (16, '청계천 뒤 국밥집은 점심시간 지나니 한산함. 깍두기를 따로 팔았으면 함.', 'PUBLIC', 16),
    (17, '인쇄골목 카페는 간판이 작아서 두 번 지나침. 이층이 조용함.', 'PUBLIC', 17),
    (18, '충무로 쫄면은 매운 맛 선택해서 후회. 만두는 맛있음.', 'PUBLIC', 18),
    (19, '종로 백반집은 열두 시 반이 줄이 짧음. 반찬이 여덟 가지.', 'PUBLIC', 19),
    (20, '종로3가 돈가스는 두껍고 소스는 따로 달라고 해야 함.', 'PUBLIC', 20),
    (21, '북촌 한옥 찻집은 마루에 신발을 벗고 앉음. 전통차 두 종류 중 대추차 마심.', 'PUBLIC', 21),
    (22, '익선 닭곰탕은 국물이 진하고 간이 셈. 밥 리필 됨.', 'PUBLIC', 22),
    (23, '삼청동 수제비 반죽이 두툼해서 배부름. 겉절이가 같이 나옴.', 'PUBLIC', 23),
    (24, '북촌 전망 골목은 조용히 걸어야 해서 이어폰 끼고 갔다가 눈치 보임.', 'PUBLIC', 24),
    (25, '반포 달빛광장은 분수 시간 맞추면 자리가 없음. 아홉 시 넘으면 한산함.', 'PUBLIC', 25),
    (26, '망원 한강 선착장 근처는 자전거 길이 겹쳐서 돗자리를 안쪽에 폄.', 'PUBLIC', 26),
    (27, '엄마랑 간 곳이라 비공개로 저장. 서촌 분식은 엄마가 좋아함.', 'PRIVATE', 5),
    (28, '여의도 샛강은 그늘이 길어서 낮에도 걷기 좋음. 화장실이 적음.', 'PUBLIC', 27),
    (29, '노들섬 잔디 언덕은 바람이 셈. 돗자리는 아래쪽이 편함.', 'PUBLIC', 28),
    (30, '비 온 다음 날 한강은 땅이 젖어 있어서 돗자리 방수가 필수.', 'PUBLIC', 26),
    (31, '이번 달에 간 카페 중에 합정 빵집이 제일 나음. 소금빵 사서 상수까지 걸어감.', 'PUBLIC', 2),
    (32, '성수는 평일 오전이 제일 한가함. 주말은 어디든 대기.', 'PUBLIC', 8),
    (33, '북촌에서 익선까지 걸어가는 데 사십 분. 점심 시간 맞추면 딱 맞음.', 'PUBLIC', 22),
    (34, '을지로 노포는 현금 챙기기. 카드 되는 곳이 하나도 없었음.', 'PUBLIC', 16),
    (35, '혼자 가기 좋은 카페는 창가보다 구석 자리가 낫다는 결론.', 'PUBLIC', 4),
    (36, '디저트 지도를 보고 성수 세 곳을 도는 데 세 시간 걸렸음.', 'PUBLIC', 10),
    (37, '서촌 반나절 코스 따라가 보니 계단이 생각보다 많음. 신발 중요.', 'PUBLIC', 6),
    (38, '비 오면 한옥 찻집은 지붕 소리가 좋음. 사진은 흐리게 나옴.', 'PUBLIC', 21),
    (39, '종로 점심 줄이 긴 곳은 열두 시를 피하는 게 답임.', 'PUBLIC', 19),
    (40, '한강 야경 보려고 나왔는데 구름이 껴서 접음. 다음에 다시.', 'PUBLIC', 12);

CREATE TEMP TABLE xcomment (i integer PRIMARY KEY, content text NOT NULL) ON COMMIT DROP;
INSERT INTO xcomment (i, content) VALUES
    (1, '저도 가 봤는데 같은 생각이에요.'), (2, '오전에 가야 하는군요. 메모해 둘게요.'), (3, '사진 보니까 가고 싶네요.'),
    (4, '줄이 이 정도면 평일에 가야겠어요.'), (5, '컬렉션에 담아 갈게요.'), (6, '가격은 어땠나요?'),
    (7, '주차는 되나요?'), (8, '여기 저번에 갔는데 문 닫았어요. 확인하고 가세요.'), (9, '좋은 정보 감사합니다.'),
    (10, '비 오는 날에는 어떤가요?'), (11, '친구랑 같이 가 보려고요.'), (12, '메뉴판 사진 있으면 올려 주세요.'),
    (13, '웨이팅 시간은 얼마나 되나요?'), (14, '저는 못 먹어 봤어요. 부럽네요.'), (15, '저장했어요.'),
    (16, '현금만 받는 건 몰랐네요.'), (17, '분위기 좋아 보여요.'), (18, '혼자 가기에도 괜찮나요?'),
    (19, '지난주에 갔는데 사람 많았어요.'), (20, '다음에 같이 가요.'), (21, '화장실은 가까웠나요?'),
    (22, '여기 디저트 종류 많이 바뀌었어요.'), (23, '정보 정리가 깔끔하네요.'), (24, '오픈 시간이 언제인가요?');

-- VOC 문의 26건: 유형(type), 분류(kind 문제 종류, cause 근본 원인), 연결할 개선 과제(imp)
CREATE TEMP TABLE xinq (seq integer PRIMARY KEY, user_n integer NOT NULL, type text NOT NULL, content text NOT NULL,
    status text NOT NULL, age_days numeric NOT NULL, kind text, cause text, imp text) ON COMMIT DROP;
INSERT INTO xinq (seq, user_n, type, content, status, age_days, kind, cause, imp) VALUES
    (1,  21, 'PAYMENT', '결제하고 나서 내 컬렉션 목록에 바로 안 보여요. 새로고침하니까 나왔어요.',            'RESOLVED', 26, 'BUG', 'PRODUCT', 'I1'),
    (2,  22, 'PAYMENT', '결제는 됐다고 뜨는데 구매한 컬렉션이 안 열려요.',                                    'RESOLVED', 19, 'BUG', 'PRODUCT', 'I1'),
    (3,  23, 'PAYMENT', '결제 완료 화면 다음에 흰 화면만 나와요. 다시 들어가니 보이네요.',                    'PENDING',   6, 'BUG', 'PRODUCT', 'I1'),
    (4,  24, 'ACCOUNT', '탈퇴 신청했는데 내가 쓴 글이 며칠 더 보여요. 언제 지워지나요?',                      'RESOLVED', 24, 'USABILITY', 'INFORMATION', 'I2'),
    (5,  25, 'ACCOUNT', '탈퇴하면 댓글은 어떻게 되는지 안내가 없어서 문의합니다.',                            'RESOLVED', 21, 'USABILITY', 'INFORMATION', 'I2'),
    (6,  26, 'ACCOUNT', '탈퇴 철회가 되는지 어디에도 안 적혀 있어요.',                                        'RESOLVED', 15, 'USABILITY', 'INFORMATION', 'I2'),
    (7,  27, 'ACCOUNT', '탈퇴 신청 후 로그인하면 어떻게 되나요? 화면에 설명이 없어요.',                       'RESOLVED', 12, 'USABILITY', 'INFORMATION', 'I2'),
    (8,  28, 'PLACE',   '여의나루 잔디 핀 위치가 매점 쪽으로 찍혀 있어요.',                                   'RESOLVED', 17, 'BUG', 'PRODUCT', 'I3'),
    (9,  29, 'PLACE',   '성수 골목 장소가 실제 위치랑 100m 정도 차이 나요.',                                   'PENDING',   9, 'BUG', 'PRODUCT', 'I3'),
    (10, 30, 'PLACE',   '장소 위치가 틀렸는데 제보 버튼을 찾기 어려워요.',                                     'PENDING',   4, 'USABILITY', 'PRODUCT', 'I3'),
    (11, 31, 'PAYMENT', '컬렉션 환불은 며칠까지 되는지 구매하고 나서야 알았어요.',                            'RESOLVED', 23, 'USABILITY', 'INFORMATION', 'I4'),
    (12, 32, 'PAYMENT', '열어 본 컬렉션은 환불이 안 된다는 걸 몰랐어요. 구매 전에 알려 주세요.',              'RESOLVED', 14, 'POLICY', 'INFORMATION', 'I4'),
    (13, 33, 'PAYMENT', '환불 기간이 지나서 신청이 안 되는데 기준이 어디 있나요?',                            'PENDING',   7, 'POLICY', 'INFORMATION', 'I4'),
    (14, 34, 'PAYMENT', '구매 전에 환불 규정을 한 번 보여 줬으면 좋겠습니다.',                                'PENDING',   3, 'FEATURE_REQUEST', 'INFORMATION', 'I4'),
    (15, 35, 'OTHER',   '댓글 쓰려고 입력창 누르면 화면이 확대돼서 버튼이 안 보여요.',                        'RESOLVED',  6, 'BUG', 'PRODUCT', 'I5'),
    (16, 36, 'OTHER',   '아이폰에서 입력창을 누르면 화면이 커져요. 핀치로 줄여야 해요.',                      'RESOLVED',  8, 'BUG', 'PRODUCT', 'I5'),
    (17, 37, 'OTHER',   '알림이 너무 많이 와요. 댓글 알림만 끌 수 있었으면 해요.',                            'PENDING',  11, 'FEATURE_REQUEST', 'PRODUCT', 'I6'),
    (18, 38, 'OTHER',   '좋아요 알림은 필요 없는데 따로 끌 방법이 없네요.',                                    'PENDING',   5, 'FEATURE_REQUEST', 'PRODUCT', 'I6'),
    (19, 39, 'CONTENT', '내 글이 숨김 처리됐는데 이유를 알 수 없어요.',                                        'RESOLVED', 13, 'POLICY', 'INFORMATION', NULL),
    (20, 40, 'CONTENT', '신고당했다는 알림이 왔는데 어떤 글인지 안 알려 줘요.',                                'PENDING',   2, 'USABILITY', 'INFORMATION', NULL),
    (21, 41, 'ACCOUNT', '카카오 말고 다른 로그인은 언제 되나요?',                                              'PENDING',  10, 'FEATURE_REQUEST', 'UNKNOWN', NULL),
    (22, 17, 'OTHER',   '정산 날짜가 언제인지 크리에이터 화면에서 바로 보고 싶어요.',                          'PENDING',   8, 'FEATURE_REQUEST', 'PRODUCT', NULL),
    (23, 42, 'PLACE',   '폐업한 가게가 지도에 그대로 있어요.',                                                  'RESOLVED', 20, 'OTHER', 'EXTERNAL', NULL),
    (24, 44, 'CONTENT', '사진이 가끔 안 올라가고 계속 로딩만 돼요.',                                            'PENDING',   1, NULL, NULL, NULL),
    (25, 43, 'PAYMENT', '카드 결제가 두 번 승인됐다는 문자가 왔어요.',                                          'PENDING', 0.5, NULL, NULL, NULL),
    (26, 45, 'OTHER',   '지역 필터에 서울 말고 다른 지역도 나왔으면 좋겠어요.',                                'PENDING',   1, NULL, NULL, NULL);

-- VOC 개선 과제 6건. 열림, 진행 중, 출시
CREATE TEMP TABLE xvoc (code text PRIMARY KEY, title text NOT NULL, status text NOT NULL, created_days integer NOT NULL, released_days integer, id bigint) ON COMMIT DROP;
INSERT INTO xvoc (code, title, status, created_days, released_days) VALUES
    ('I1', '결제 직후 구매한 컬렉션이 목록에 바로 보이게 하기',   'IN_PROGRESS', 20, NULL),
    ('I2', '탈퇴 신청 후 글과 댓글이 지워지는 시점 안내 추가',     'RELEASED',    22, 6),
    ('I3', '지도에서 장소 위치 오류를 바로 제보하는 버튼',         'OPEN',        10, NULL),
    ('I4', '컬렉션 환불 가능 기간과 조건을 구매 전 화면에 표시',   'IN_PROGRESS', 16, NULL),
    ('I5', '댓글 입력창을 눌러도 화면이 확대되지 않게 하기(iOS)', 'RELEASED',     9, 1),
    ('I6', '알림 종류별로 끄고 켜는 설정',                         'OPEN',         8, NULL);

DO $$
DECLARE
    v_now timestamptz := now();
    v_today date;
    v_admin_id bigint;
    v_row record;
    v_c record;
    v_id bigint;
    v_ts timestamptz;
    v_at timestamptz;
    v_authors integer[];
    v_pool integer[];
    v_len integer;
    v_author_n integer;
    v_author_id bigint;
    v_author_at timestamptz;
    v_j integer;
    v_rep_id bigint;
    v_target_id bigint;
    v_comment_id bigint;
    v_report_id bigint;
    v_sanction_at timestamptz;
BEGIN
    v_today := (v_now AT TIME ZONE 'Asia/Seoul')::date;
    SELECT a.id INTO v_admin_id
      FROM admins a
     WHERE a.status = 'ACTIVE' AND a.role IN ('SUPER_ADMIN', 'OPERATOR')
     ORDER BY CASE a.role WHEN 'SUPER_ADMIN' THEN 0 ELSE 1 END, a.id
     LIMIT 1;

    -- 글 작성자: 가입일을 앞당긴 회원 중 정지·탈퇴 대상이 아닌 회원
    SELECT array_agg(n ORDER BY n) INTO v_authors
      FROM xu WHERE n BETWEEN 2 AND 44 AND n NOT IN (7, 8, 9, 11, 12, 13, 14, 30, 31);
    v_len := cardinality(v_authors);

    -- 1. 글 40개
    FOR v_row IN SELECT * FROM xfeed ORDER BY i LOOP
        v_author_n := v_authors[1 + (v_row.i * 7) % v_len];
        SELECT u.id, u.created_at INTO v_author_id, v_author_at FROM users u WHERE u.id = (SELECT id FROM xu WHERE n = v_author_n);
        v_ts := v_now - make_interval(days => (v_row.i * 37) % 44 + 1, mins => (v_row.i * 53) % 600);
        v_ts := GREATEST(v_ts, v_author_at + interval '1 day');
        INSERT INTO feeds (public_id, user_id, content, visibility, created_at, updated_at)
        VALUES (gen_random_uuid(), v_author_id, v_row.content, v_row.visibility, v_ts, v_ts)
        RETURNING id INTO v_id;
        UPDATE xfeed SET id = v_id, user_id = v_author_id, ts = v_ts WHERE i = v_row.i;
        IF v_row.place_code IS NOT NULL THEN
            INSERT INTO feed_places (feed_id, place_id) SELECT v_id, p.id FROM xplace p WHERE p.code = v_row.place_code;
        END IF;
    END LOOP;

    -- 2. 댓글: 글마다 1~3개. 작성자는 글 작성자가 아닌 회원
    SELECT array_agg(n ORDER BY n) INTO v_pool
      FROM xu WHERE n NOT IN (7, 8, 9, 11, 12, 13, 14);
    FOR v_row IN SELECT * FROM xfeed WHERE visibility = 'PUBLIC' ORDER BY i LOOP
        FOR v_j IN 1..(1 + v_row.i % 3) LOOP
            SELECT u.id, u.created_at INTO v_author_id, v_author_at
              FROM users u WHERE u.id = (SELECT id FROM xu WHERE n = v_pool[1 + (v_row.i * 11 + v_j * 5) % cardinality(v_pool)]);
            IF v_author_id = v_row.user_id THEN CONTINUE; END IF;
            v_ts := LEAST(v_now - interval '30 minutes', GREATEST(v_row.ts + make_interval(hours => v_j * 3 + 1), v_author_at + interval '1 hour'));
            INSERT INTO comments (feed_id, user_id, content, created_at, updated_at)
            SELECT v_row.id, v_author_id, c.content, v_ts, v_ts FROM xcomment c
             WHERE c.i = 1 + (v_row.i * 5 + v_j * 7) % 24;
        END LOOP;
    END LOOP;

    -- 3. 좋아요와 저장: 글마다 반응 비율이 다름. 같은 입력이면 같은 결과가 나오도록 해시로 고름
    INSERT INTO feed_likes (feed_id, user_id, created_at)
    SELECT f.id, u.id,
           LEAST(v_now - interval '10 minutes', GREATEST(f.ts + interval '1 hour' + make_interval(mins => h.v % 900), u.created_at + interval '1 hour'))
      FROM xfeed f
      CROSS JOIN xu x
      JOIN users u ON u.id = x.id
      CROSS JOIN LATERAL (SELECT ('x' || substr(md5(f.i::text || '-' || x.n::text), 1, 6))::bit(24)::integer AS v) h
     WHERE f.visibility = 'PUBLIC' AND x.n NOT IN (13, 14) AND u.id <> f.user_id
       AND h.v % 100 < 10 + (f.i * 13) % 35;
    INSERT INTO feed_bookmarks (feed_id, user_id, created_at)
    SELECT f.id, u.id,
           LEAST(v_now - interval '10 minutes', GREATEST(f.ts + interval '2 hours' + make_interval(mins => h.v % 900), u.created_at + interval '1 hour'))
      FROM xfeed f
      CROSS JOIN xu x
      JOIN users u ON u.id = x.id
      CROSS JOIN LATERAL (SELECT ('x' || substr(md5('b' || f.i::text || '-' || x.n::text), 1, 6))::bit(24)::integer AS v) h
     WHERE f.visibility = 'PUBLIC' AND x.n NOT IN (13, 14) AND u.id <> f.user_id
       AND h.v % 100 < 3 + (f.i * 7) % 12;

    -- 4. 팔로우: 크리에이터 4명은 많이, 나머지는 드물게
    INSERT INTO follows (follower_id, followee_id, created_at)
    SELECT ua.id, ub.id,
           LEAST(v_now - interval '1 hour', GREATEST(ua.created_at, ub.created_at) + interval '1 day' + make_interval(days => h.v % 30))
      FROM xu xa
      CROSS JOIN xu xb
      JOIN users ua ON ua.id = xa.id
      JOIN users ub ON ub.id = xb.id
      CROSS JOIN LATERAL (SELECT ('x' || substr(md5('f' || xa.n::text || '-' || xb.n::text), 1, 6))::bit(24)::integer AS v) h
     WHERE xa.n <> xb.n AND xa.n NOT IN (13, 14) AND xb.n NOT IN (13, 14)
       AND ua.status = 'ACTIVE' AND ub.status = 'ACTIVE'
       AND h.v % 100 < CASE WHEN xb.n IN (1, 15, 16, 17) THEN 55 ELSE 6 END
    ON CONFLICT DO NOTHING;

    -- 5. 방문 기록 28일: 데모 방문자는 00000000-0000-4000-8000-… 로 시작해서 삭제 스크립트가 찾음
    INSERT INTO daily_visits (visit_date, visitor_id, user_id, source, first_seen_at)
    SELECT v_today - d.day,
           ('00000000-0000-4000-8000-' || lpad(to_hex(1000 + d.day * 100 + k.k), 12, '0'))::uuid,
           CASE WHEN k.k % 5 < 3 THEN (SELECT x.id FROM (SELECT id, row_number() OVER (ORDER BY n) AS rn FROM xu) x WHERE x.rn = 1 + (d.day * 7 + k.k * 3) % 48) END,
           (ARRAY['instagram', 'google', 'direct', 'kakao', 'naver'])[1 + (k.k + d.day) % 5],
           LEAST(v_now - interval '1 minute',
                 ((v_today - d.day)::timestamp + time '07:30' + make_interval(mins => (k.k * 37) % 840)) AT TIME ZONE 'Asia/Seoul')
      FROM generate_series(0, 27) AS d(day)
      CROSS JOIN LATERAL generate_series(1, 14 + (d.day * 7) % 11 + CASE WHEN extract(isodow FROM v_today - d.day) >= 6 THEN 6 ELSE 0 END) AS k(k);

    -- 6. VOC 개선 과제 → 문의(분류·처리·연결)
    FOR v_row IN SELECT * FROM xvoc ORDER BY code LOOP
        INSERT INTO voc_improvements (title, status, released_at, created_by, created_at, updated_at)
        VALUES (v_row.title, v_row.status,
                CASE WHEN v_row.status = 'RELEASED' THEN v_now - make_interval(days => v_row.released_days) END,
                v_admin_id, v_now - make_interval(days => v_row.created_days),
                COALESCE(v_now - make_interval(days => v_row.released_days), v_now - make_interval(days => v_row.created_days)))
        RETURNING id INTO v_id;
        UPDATE xvoc SET id = v_id WHERE code = v_row.code;
    END LOOP;

    FOR v_row IN SELECT q.*, xu.id AS user_id FROM xinq q JOIN xu ON xu.n = q.user_n ORDER BY q.seq LOOP
        v_ts := v_now - make_interval(secs => (v_row.age_days * 86400)::double precision);
        INSERT INTO user_inquiries (user_id, type, content, status, processed_by, processed_at, created_at,
                                    issue_kind, root_cause, classified_by, classified_at, improvement_id)
        VALUES (v_row.user_id, v_row.type, v_row.content, v_row.status,
                CASE WHEN v_row.status = 'RESOLVED' THEN v_admin_id END,
                CASE WHEN v_row.status = 'RESOLVED' THEN LEAST(v_now - interval '1 minute', v_ts + interval '2 days') END,
                v_ts,
                v_row.kind, v_row.cause,
                CASE WHEN v_row.kind IS NOT NULL THEN v_admin_id END,
                CASE WHEN v_row.kind IS NOT NULL THEN LEAST(v_now - interval '1 minute', v_ts + interval '20 hours') END,
                (SELECT v.id FROM xvoc v WHERE v.code = v_row.imp));
    END LOOP;

    -- 7. 신고 12건과 제재 2건
    -- 대기 5건
    SELECT u.id INTO v_rep_id FROM users u WHERE u.id = (SELECT id FROM xu WHERE n = 33);
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, snapshot, created_at)
    SELECT v_rep_id, 'FEED', f.id, 'SPAM', '광고처럼 보임', 'PENDING', left(f.content, 180), v_now - interval '5 hours'
      FROM xfeed f WHERE f.i = 14;
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, snapshot, created_at)
    SELECT (SELECT id FROM xu WHERE n = 36), 'FEED', f.id, 'ETC', '위치 정보가 틀린 것 같음', 'PENDING', left(f.content, 180), v_now - interval '9 hours'
      FROM xfeed f WHERE f.i = 25;
    SELECT c.id INTO v_comment_id FROM comments c JOIN xfeed f ON f.id = c.feed_id WHERE f.i = 8 ORDER BY c.id LIMIT 1;
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, snapshot, created_at)
    SELECT (SELECT id FROM xu WHERE n = 40), 'COMMENT', c.id, 'ABUSE', '다른 사람을 깎아내리는 말투', 'PENDING', left(c.content, 180), v_now - interval '1 day'
      FROM comments c WHERE c.id = v_comment_id;
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, snapshot, created_at)
    SELECT (SELECT id FROM xu WHERE n = 41), 'USER', u.id, 'IMPERSONATION', '다른 크리에이터 사진을 쓰는 것 같음', 'PENDING', u.username, v_now - interval '2 days'
      FROM users u WHERE u.id = (SELECT id FROM xu WHERE n = 33);
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, snapshot, created_at)
    SELECT (SELECT id FROM xu WHERE n = 38), 'COLLECTION', c.id, 'ETC', '설명과 다른 장소가 들어 있음', 'PENDING', c.title, v_now - interval '3 days'
      FROM xcol x JOIN collections c ON c.id = x.id WHERE x.code = 'D';

    -- 처리 완료: 기각 3건
    v_at := v_now - interval '8 days';
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, resolution_action, resolution_memo, handled_by, handled_at, snapshot, created_at)
    SELECT (SELECT id FROM xu WHERE n = 22), 'FEED', f.id, 'SPAM', '광고 같음', 'RESOLVED', 'DISMISS', NULL, v_admin_id, v_at, left(f.content, 180), v_at - interval '6 hours'
      FROM xfeed f WHERE f.i = 3;
    v_at := v_now - interval '6 days';
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, resolution_action, resolution_memo, handled_by, handled_at, snapshot, created_at)
    SELECT (SELECT id FROM xu WHERE n = 29), 'FEED', f.id, 'ETC', '내용이 불편함', 'RESOLVED', 'DISMISS', NULL, v_admin_id, v_at, left(f.content, 180), v_at - interval '4 hours'
      FROM xfeed f WHERE f.i = 5;
    v_at := v_now - interval '5 days';
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, resolution_action, resolution_memo, handled_by, handled_at, snapshot, created_at)
    SELECT (SELECT id FROM xu WHERE n = 27), 'COLLECTION', c.id, 'COPYRIGHT', '다른 리스트와 같은 구성 같음', 'RESOLVED', 'DISMISS', NULL, v_admin_id, v_at, c.title, v_at - interval '3 hours'
      FROM xcol x JOIN collections c ON c.id = x.id WHERE x.code = 'E';

    -- 처리 완료: 콘텐츠 숨김 2건
    v_at := v_now - interval '7 days';
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, resolution_action, resolution_memo, handled_by, handled_at, snapshot, created_at)
    SELECT (SELECT id FROM xu WHERE n = 35), 'FEED', f.id, 'ABUSE', '다른 가게를 깎아내리는 글', 'RESOLVED', 'HIDE_CONTENT', '특정 가게 비방이라 숨김', v_admin_id, v_at, left(f.content, 180), v_at - interval '5 hours'
      FROM xfeed f WHERE f.i = 31;
    UPDATE feeds f SET hidden_at = v_at, updated_at = v_at FROM xfeed x WHERE x.id = f.id AND x.i = 31;
    SELECT c.id INTO v_comment_id FROM comments c JOIN xfeed f ON f.id = c.feed_id WHERE f.i = 19 ORDER BY c.id LIMIT 1;
    v_at := v_now - interval '4 days';
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, resolution_action, resolution_memo, handled_by, handled_at, snapshot, created_at)
    SELECT (SELECT id FROM xu WHERE n = 32), 'COMMENT', c.id, 'SPAM', '같은 문장을 반복해서 달음', 'RESOLVED', 'HIDE_CONTENT', '반복 도배 댓글이라 숨김', v_admin_id, v_at, left(c.content, 180), v_at - interval '3 hours'
      FROM comments c WHERE c.id = v_comment_id;
    UPDATE comments SET hidden_at = v_at, updated_at = v_at WHERE id = v_comment_id;

    -- 처리 완료: 회원 제재 2건. 제재 기간은 7일 또는 30일만 가능하고 종료 시각은 시작 시각에서 정확히 그만큼 뒤여야 함
    v_sanction_at := v_now - interval '4 days';
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, resolution_action, resolution_memo, handled_by, handled_at, snapshot, created_at)
    SELECT (SELECT id FROM xu WHERE n = 28), 'USER', u.id, 'ABUSE', '댓글로 반복해서 욕을 함', 'RESOLVED', 'SANCTION_USER', '반복 욕설 신고가 맞아 7일 정지', v_admin_id, v_sanction_at, u.username, v_sanction_at - interval '1 day'
      FROM users u WHERE u.id = (SELECT id FROM xu WHERE n = 30)
    RETURNING id INTO v_report_id;
    INSERT INTO user_sanctions (user_id, type, reason, suspended_until, admin_id, source_report_id, created_at)
    SELECT u.id, 'SUSPEND', '반복 욕설 신고로 7일 정지', v_sanction_at + interval '168 hours', v_admin_id, v_report_id, v_sanction_at
      FROM users u WHERE u.id = (SELECT id FROM xu WHERE n = 30);
    UPDATE users u SET status = 'SUSPENDED', suspended_until = v_sanction_at + interval '168 hours'
     WHERE u.id = (SELECT id FROM xu WHERE n = 30);

    v_sanction_at := v_now - interval '10 days';
    INSERT INTO reports (reporter_id, target_type, target_id, reason, detail, status, resolution_action, resolution_memo, handled_by, handled_at, snapshot, created_at)
    SELECT (SELECT id FROM xu WHERE n = 26), 'USER', u.id, 'SPAM', '같은 광고 글을 여러 번 올림', 'RESOLVED', 'SANCTION_USER', '광고 도배가 반복돼 30일 정지', v_admin_id, v_sanction_at, u.username, v_sanction_at - interval '2 days'
      FROM users u WHERE u.id = (SELECT id FROM xu WHERE n = 31)
    RETURNING id INTO v_report_id;
    INSERT INTO user_sanctions (user_id, type, reason, suspended_until, admin_id, source_report_id, created_at)
    SELECT u.id, 'SUSPEND', '광고 도배로 30일 정지', v_sanction_at + interval '720 hours', v_admin_id, v_report_id, v_sanction_at
      FROM users u WHERE u.id = (SELECT id FROM xu WHERE n = 31);
    UPDATE users u SET status = 'SUSPENDED', suspended_until = v_sanction_at + interval '720 hours'
     WHERE u.id = (SELECT id FROM xu WHERE n = 31);

    -- 8. 장소 제보 5건
    INSERT INTO place_submissions (submitter_user_id, name, address, category, description, location, status, submitted_at)
    SELECT x.id, t.name, t.address, t.category, t.descr, ST_SetSRID(ST_MakePoint(t.lng, t.lat), 4326)::geography, 'PENDING', v_now - make_interval(days => t.age)
      FROM (VALUES (36, '망원 시장 순대국', '서울 마포구 망원동', 'RESTAURANT', '시장 안쪽 골목. 점심 시간에 줄이 김.', 126.9049, 37.5558, 2),
                   (37, '합정 LP 바', '서울 마포구 합정동', 'CAFE', '낮에는 커피를 팔고 저녁에는 술을 팖. 자리는 열두 석.', 126.9136, 37.5489, 1)) AS t(n, name, address, category, descr, lng, lat, age)
      JOIN xu x ON x.n = t.n;
    INSERT INTO place_submissions (submitter_user_id, name, address, category, description, location, status, submitted_at, reviewer_admin_id, reviewed_at, place_id)
    SELECT x.id, p.name, p.address, p.category, '제보한 장소. 지도에서 위치를 확인했습니다.', p.location, 'APPROVED',
           v_now - interval '7 days', v_admin_id, v_now - interval '6 days', p.id
      FROM (VALUES (38, 6), (39, 3)) AS t(n, code)
      JOIN xu x ON x.n = t.n
      JOIN xplace xp ON xp.code = t.code
      JOIN places p ON p.id = xp.id;
    INSERT INTO place_submissions (submitter_user_id, name, address, category, description, location, status, submitted_at, reviewer_admin_id, reviewed_at, reject_reason)
    SELECT x.id, '성수 공방 카페', '서울 성동구 성수동', 'CAFE', '공방 옆 이층 카페. 사진 자리가 좋음.',
           ST_SetSRID(ST_MakePoint(127.0561, 37.5447), 4326)::geography, 'REJECTED',
           v_now - interval '5 days', v_admin_id, v_now - interval '4 days',
           '이미 등록된 장소와 위치가 같아요. 기존 장소에 의견을 남겨 주세요.'
      FROM xu x WHERE x.n = 40;

    -- 9. 개수 맞추기: 글 좋아요·저장·댓글 수, 회원 글·팔로우 수 (updated_at 은 바꾸지 않음)
    UPDATE feeds f
       SET like_count = (SELECT count(*) FROM feed_likes l WHERE l.feed_id = f.id),
           bookmark_count = (SELECT count(*) FROM feed_bookmarks b WHERE b.feed_id = f.id),
           comment_count = (SELECT count(*) FROM comments c WHERE c.feed_id = f.id AND c.deleted_at IS NULL)
     WHERE f.user_id IN (SELECT id FROM xu);
    UPDATE users u
       SET feed_count = (SELECT count(*) FROM feeds f WHERE f.user_id = u.id AND f.visibility <> 'PRIVATE' AND f.hidden_at IS NULL AND f.deleted_at IS NULL),
           follower_count = (SELECT count(*) FROM follows f WHERE f.followee_id = u.id),
           following_count = (SELECT count(*) FROM follows f WHERE f.follower_id = u.id)
     WHERE u.id IN (SELECT id FROM xu);

    -- 확인: 이용 정지는 시작에서 정확히 7일 또는 30일 뒤여야 함(어드민 회원 목록이 이 값을 읽다 실패한 적이 있음)
    IF EXISTS (
        SELECT 1 FROM user_sanctions s
         WHERE s.type = 'SUSPEND' AND s.suspended_until - s.created_at NOT IN (interval '168 hours', interval '720 hours')
    ) THEN
        RAISE EXCEPTION '이용 정지 기간이 7일 또는 30일이 아닌 제재가 있습니다.';
    END IF;
END $$;

-- 관리자 화면이 읽는 테이블로 본 결과
SELECT '구매' AS "화면", c.title AS "컬렉션", count(*) AS "건수", sum(cp.amount) AS "매출",
       count(*) FILTER (WHERE cp.status = 'REFUNDED') AS "환불"
  FROM collection_purchases cp JOIN collections c ON c.id = cp.collection_id
 WHERE cp.payment_id IN (SELECT id FROM payments WHERE order_id LIKE 'seed-ops-x%')
 GROUP BY c.title ORDER BY c.title;

SELECT '정산' AS "화면", u.username AS "크리에이터", s.period_year || '-' || lpad(s.period_month::text, 2, '0') AS "월",
       s.status AS "상태", s.net_amount AS "정산액"
  FROM creator_settlements s JOIN users u ON u.id = s.creator_id JOIN user_social_accounts a ON a.user_id = u.id
 WHERE a.provider_id IN ('seed-kakao-15', 'seed-kakao-16', 'seed-kakao-17')
 ORDER BY u.username, 3;

SELECT '지난달 미마감' AS "화면", u.username AS "크리에이터", sum(cp.amount - cp.fee_amount) AS "정산 대상 금액",
       CASE WHEN sum(cp.amount - cp.fee_amount) >= 100000 THEN '마감됨' ELSE '10만원 미만이라 이월' END AS "마감하면"
  FROM collection_purchases cp JOIN users u ON u.id = cp.seller_id
 WHERE cp.status = 'ACTIVE' AND cp.settlement_id IS NULL
   AND cp.created_at + interval '168 hours' <= (date_trunc('month', now() AT TIME ZONE 'Asia/Seoul')) AT TIME ZONE 'Asia/Seoul'
 GROUP BY u.username ORDER BY u.username;

SELECT 'VOC' AS "화면", coalesce(i.issue_kind, '미분류') AS "문제 종류", count(*) AS "문의 수"
  FROM user_inquiries i GROUP BY 2 ORDER BY 3 DESC;

SELECT '개선 과제' AS "화면", v.status AS "상태", count(*) AS "과제 수", sum((SELECT count(*) FROM user_inquiries i WHERE i.improvement_id = v.id)) AS "연결 문의"
  FROM voc_improvements v GROUP BY v.status ORDER BY v.status;

COMMIT;
