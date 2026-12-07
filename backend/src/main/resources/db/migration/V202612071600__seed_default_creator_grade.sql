-- 일반 크리에이터 기본 등급. fee_rate 0.30은 임시 30%입니다.
-- 같은 이름이 이미 있으면 행을 추가하거나 수수료율을 바꾸지 않습니다.
INSERT INTO creator_grades (name, fee_rate)
SELECT '일반', 0.30
WHERE NOT EXISTS (
    SELECT 1 FROM creator_grades WHERE name = '일반'
);
