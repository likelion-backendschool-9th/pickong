-- 상가(상권)정보 CSV 적재 준비 (#455). load.sh가 이 파일 → CSV(\copy) → apply.sql 순서로 한 세션에서 실행합니다.
-- 임시 테이블은 세션이 끝나면 사라집니다. 같은 세션에서 다시 실행할 수 있게 먼저 지웁니다.
DROP TABLE IF EXISTS pg_temp.store_rows, pg_temp.store_category_codes;

-- CSV 39개 열을 순서대로 글자 그대로 받습니다. 형식 검사와 변환은 apply.sql에서 합니다.
CREATE TEMP TABLE store_rows (
    biz_id        TEXT,  -- 상가업소번호
    name          TEXT,  -- 상호명
    branch        TEXT,  -- 지점명
    large_code    TEXT,  -- 상권업종대분류코드
    large_name    TEXT,  -- 상권업종대분류명
    mid_code      TEXT,  -- 상권업종중분류코드
    mid_name      TEXT,  -- 상권업종중분류명
    small_code    TEXT,  -- 상권업종소분류코드
    small_name    TEXT,  -- 상권업종소분류명
    ksic_code     TEXT,  -- 표준산업분류코드
    ksic_name     TEXT,  -- 표준산업분류명
    sido_code     TEXT,  -- 시도코드
    sido_name     TEXT,  -- 시도명
    sigungu_code  TEXT,  -- 시군구코드
    sigungu_name  TEXT,  -- 시군구명
    adong_code    TEXT,  -- 행정동코드
    adong_name    TEXT,  -- 행정동명
    ldong_code    TEXT,  -- 법정동코드
    ldong_name    TEXT,  -- 법정동명
    jibun_code    TEXT,  -- 지번코드
    land_code     TEXT,  -- 대지구분코드
    land_name     TEXT,  -- 대지구분명
    jibun_main    TEXT,  -- 지번본번지
    jibun_sub     TEXT,  -- 지번부번지
    jibun_address TEXT,  -- 지번주소
    road_code     TEXT,  -- 도로명코드
    road_name     TEXT,  -- 도로명
    bldg_main     TEXT,  -- 건물본번지
    bldg_sub      TEXT,  -- 건물부번지
    bldg_no       TEXT,  -- 건물관리번호
    bldg_name     TEXT,  -- 건물명
    road_address  TEXT,  -- 도로명주소
    old_zip       TEXT,  -- 구우편번호
    new_zip       TEXT,  -- 신우편번호
    dong_info     TEXT,  -- 동정보
    floor_info    TEXT,  -- 층정보
    ho_info       TEXT,  -- 호정보
    lng           TEXT,  -- 경도
    lat           TEXT   -- 위도
);

-- 상권업종소분류코드 → places.category. 저장소 루트 place_category_mapping.md 3~6장과 같아야 합니다
-- (StorePlaceLoadScriptTest가 확인). 여기 없는 코드(7장의 제외 코드, 음식 · 소매 밖의 업종)는 넣지 않습니다.
CREATE TEMP TABLE store_category_codes (
    code     TEXT PRIMARY KEY,
    category TEXT NOT NULL
);

INSERT INTO store_category_codes (code, category) VALUES
    -- CAFE
    ('I21001', 'CAFE'),  -- 기타 간이 / 빵/도넛
    ('I21008', 'CAFE'),  -- 기타 간이 / 아이스크림/빙수
    ('I21201', 'CAFE'),  -- 비알코올 / 카페
    -- RESTAURANT
    ('I20101', 'RESTAURANT'),  -- 한식 / 백반/한정식
    ('I20102', 'RESTAURANT'),  -- 한식 / 국/탕/찌개류
    ('I20103', 'RESTAURANT'),  -- 한식 / 족발/보쌈
    ('I20104', 'RESTAURANT'),  -- 한식 / 전/부침개
    ('I20105', 'RESTAURANT'),  -- 한식 / 국수/칼국수
    ('I20106', 'RESTAURANT'),  -- 한식 / 냉면/밀면
    ('I20107', 'RESTAURANT'),  -- 한식 / 돼지고기 구이/찜
    ('I20108', 'RESTAURANT'),  -- 한식 / 소고기 구이/찜
    ('I20109', 'RESTAURANT'),  -- 한식 / 곱창 전골/구이
    ('I20110', 'RESTAURANT'),  -- 한식 / 닭/오리고기 구이/찜
    ('I20111', 'RESTAURANT'),  -- 한식 / 횟집
    ('I20112', 'RESTAURANT'),  -- 한식 / 해산물 구이/찜
    ('I20113', 'RESTAURANT'),  -- 한식 / 복 요리 전문
    ('I20199', 'RESTAURANT'),  -- 한식 / 기타 한식 음식점
    ('I20201', 'RESTAURANT'),  -- 중식 / 중국집
    ('I20202', 'RESTAURANT'),  -- 중식 / 마라탕/훠궈
    ('I20301', 'RESTAURANT'),  -- 일식 / 일식 회/초밥
    ('I20302', 'RESTAURANT'),  -- 일식 / 일식 카레/돈가스/덮밥
    ('I20303', 'RESTAURANT'),  -- 일식 / 일식 면 요리
    ('I20399', 'RESTAURANT'),  -- 일식 / 기타 일식 음식점
    ('I20401', 'RESTAURANT'),  -- 서양식 / 경양식
    ('I20402', 'RESTAURANT'),  -- 서양식 / 파스타/스테이크
    ('I20403', 'RESTAURANT'),  -- 서양식 / 패밀리레스토랑
    ('I20499', 'RESTAURANT'),  -- 서양식 / 기타 서양식 음식점
    ('I20501', 'RESTAURANT'),  -- 동남아시아 / 베트남식 전문
    ('I20599', 'RESTAURANT'),  -- 동남아시아 / 기타 동남아식 전문
    ('I20601', 'RESTAURANT'),  -- 기타 외국 / 분류 안된 외국식 음식점
    ('I20702', 'RESTAURANT'),  -- 구내식당·뷔페 / 뷔페
    ('I21003', 'RESTAURANT'),  -- 기타 간이 / 피자
    ('I21004', 'RESTAURANT'),  -- 기타 간이 / 버거
    ('I21005', 'RESTAURANT'),  -- 기타 간이 / 토스트/샌드위치/샐러드
    ('I21006', 'RESTAURANT'),  -- 기타 간이 / 치킨
    ('I21007', 'RESTAURANT'),  -- 기타 간이 / 김밥/만두/분식
    ('I21099', 'RESTAURANT'),  -- 기타 간이 / 그 외 기타 간이 음식점
    ('I21103', 'RESTAURANT'),  -- 주점 / 생맥주 전문
    ('I21104', 'RESTAURANT'),  -- 주점 / 요리 주점
    -- SHOP
    ('G20201', 'SHOP'),  -- 자동차 부품 소매 / 타이어 소매업
    ('G20202', 'SHOP'),  -- 자동차 부품 소매 / 자동차 부품 소매업
    ('G20301', 'SHOP'),  -- 모터사이클 소매 / 모터사이클 및 부품 소매업
    ('G20404', 'SHOP'),  -- 종합 소매 / 슈퍼마켓
    ('G20405', 'SHOP'),  -- 종합 소매 / 편의점
    ('G20499', 'SHOP'),  -- 종합 소매 / 그 외 기타 종합 소매업
    ('G20501', 'SHOP'),  -- 식료품 소매 / 곡물/곡분 소매업
    ('G20502', 'SHOP'),  -- 식료품 소매 / 가축 사료 소매업
    ('G20503', 'SHOP'),  -- 식료품 소매 / 정육점
    ('G20504', 'SHOP'),  -- 식료품 소매 / 건어물/젓갈 소매업
    ('G20505', 'SHOP'),  -- 식료품 소매 / 수산물 소매업
    ('G20506', 'SHOP'),  -- 식료품 소매 / 채소/과일 소매업
    ('G20507', 'SHOP'),  -- 식료품 소매 / 아이스크림 할인점
    ('G20508', 'SHOP'),  -- 식료품 소매 / 건강보조식품 소매업
    ('G20509', 'SHOP'),  -- 식료품 소매 / 반찬/식료품 소매업
    ('G20601', 'SHOP'),  -- 음료 소매 / 얼음 소매업
    ('G20602', 'SHOP'),  -- 음료 소매 / 주류 소매업
    ('G20603', 'SHOP'),  -- 음료 소매 / 생수/음료 소매업
    ('G20604', 'SHOP'),  -- 음료 소매 / 우유 소매업
    ('G20701', 'SHOP'),  -- 담배 소매 / 담배/전자담배 소매업
    ('G20801', 'SHOP'),  -- 가전·통신 소매 / 컴퓨터/소프트웨어 소매업
    ('G20802', 'SHOP'),  -- 가전·통신 소매 / 핸드폰 소매업
    ('G20803', 'SHOP'),  -- 가전·통신 소매 / 가전제품 소매업
    ('G20901', 'SHOP'),  -- 섬유·의복·신발 소매 / 남성 의류 소매업
    ('G20902', 'SHOP'),  -- 섬유·의복·신발 소매 / 여성 의류 소매업
    ('G20903', 'SHOP'),  -- 섬유·의복·신발 소매 / 유아용 의류 소매업
    ('G20904', 'SHOP'),  -- 섬유·의복·신발 소매 / 한복 소매업
    ('G20905', 'SHOP'),  -- 섬유·의복·신발 소매 / 기타 의류 소매업
    ('G20906', 'SHOP'),  -- 섬유·의복·신발 소매 / 침구류/커튼 소매업
    ('G20907', 'SHOP'),  -- 섬유·의복·신발 소매 / 액세서리/잡화 소매업
    ('G20908', 'SHOP'),  -- 섬유·의복·신발 소매 / 가발 소매업
    ('G20909', 'SHOP'),  -- 섬유·의복·신발 소매 / 실/섬유제품 소매업
    ('G20910', 'SHOP'),  -- 섬유·의복·신발 소매 / 신발 소매업
    ('G20911', 'SHOP'),  -- 섬유·의복·신발 소매 / 가방 소매업
    ('G21001', 'SHOP'),  -- 철물·건설자재 소매 / 철물/공구 소매업
    ('G21002', 'SHOP'),  -- 철물·건설자재 소매 / 벽지/장판/마루 소매업
    ('G21003', 'SHOP'),  -- 철물·건설자재 소매 / 건설/건축자재 소매업
    ('G21099', 'SHOP'),  -- 철물·건설자재 소매 / 기타 건설/건축자재 소매업
    ('G21101', 'SHOP'),  -- 가구 소매 / 가구 소매업
    ('G21201', 'SHOP'),  -- 기타 생활용품 소매 / 전기용품/조명장치 소매업
    ('G21202', 'SHOP'),  -- 기타 생활용품 소매 / 주방/가정용품 소매업
    ('G21203', 'SHOP'),  -- 기타 생활용품 소매 / 악기 소매업
    ('G21301', 'SHOP'),  -- 오락용품 소매 / 서점
    ('G21302', 'SHOP'),  -- 오락용품 소매 / 문구/회화용품 소매업
    ('G21303', 'SHOP'),  -- 오락용품 소매 / 음반/비디오물 소매업
    ('G21304', 'SHOP'),  -- 오락용품 소매 / 운동용품 소매업
    ('G21305', 'SHOP'),  -- 오락용품 소매 / 자전거 소매업
    ('G21306', 'SHOP'),  -- 오락용품 소매 / 장난감 소매업
    ('G21501', 'SHOP'),  -- 의약·화장품 소매 / 약국
    ('G21502', 'SHOP'),  -- 의약·화장품 소매 / 의료기기 소매업
    ('G21503', 'SHOP'),  -- 의약·화장품 소매 / 화장품 소매업
    ('G21601', 'SHOP'),  -- 안경·정밀기기 소매 / 사무기기 소매업
    ('G21602', 'SHOP'),  -- 안경·정밀기기 소매 / 안경렌즈 소매업
    ('G21603', 'SHOP'),  -- 안경·정밀기기 소매 / 사진기/기타 광학기기 소매업
    ('G21701', 'SHOP'),  -- 시계·귀금속 소매 / 시계/귀금속 소매업
    ('G21802', 'SHOP'),  -- 장식품 소매 / 기념품점
    ('G21901', 'SHOP'),  -- 식물 소매 / 꽃집
    ('G22001', 'SHOP'),  -- 애완동물·용품 소매 / 애완동물/애완용품 소매업
    ('G22199', 'SHOP'),  -- 기타 상품 소매 / 그 외 기타 상품 전문 소매업
    ('G22201', 'SHOP'),  -- 중고 상품 소매 / 중고 상품 소매업
    -- EXHIBITION
    ('G21801', 'EXHIBITION')   -- 장식품 소매 / 예술품 소매업
;
