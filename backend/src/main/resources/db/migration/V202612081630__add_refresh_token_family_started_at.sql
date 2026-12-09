-- 로그인 세션(family) 최대 수명(#553): family가 시작된 시각(첫 로그인)을 토큰마다 저장하고 로테이션 때 이어받습니다.
-- 만료 후 7일이 지난 행은 정리 작업이 지워서 MIN(created_at)으로는 시작 시각을 알 수 없기 때문입니다.
-- 기본값 now()는 직접 INSERT하는 경우를 위한 것이고, 애플리케이션은 항상 값을 넣습니다.
ALTER TABLE refresh_tokens ADD COLUMN family_started_at TIMESTAMPTZ NOT NULL DEFAULT now();

-- 기존 행은 남아 있는 같은 family 토큰 중 가장 이른 발급 시각으로 채웁니다.
-- (정리 작업이 이미 지운 앞부분이 있으면 실제보다 늦게 잡혀, 그 세션은 조금 더 오래 유지됩니다)
UPDATE refresh_tokens t
SET family_started_at = f.started_at
FROM (SELECT family, MIN(created_at) AS started_at FROM refresh_tokens GROUP BY family) f
WHERE t.family = f.family;
