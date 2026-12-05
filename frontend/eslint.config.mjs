import { defineConfig, globalIgnores } from "eslint/config";
import nextVitals from "eslint-config-next/core-web-vitals";
import nextTs from "eslint-config-next/typescript";

/**
 * 계층 import 규칙 (frontend_blueprint.md 5장).
 * eslint-plugin-boundaries 도입 전까지 no-restricted-imports로 핵심 규칙만 강제합니다.
 */
const sliceInternals = {
  group: ["@/entities/*/*", "@/features/*/*", "@/widgets/*/*"],
  message: "슬라이스 내부 경로 대신 공개 API(index.ts)로 import하세요. 예: @/entities/place",
};
/** STOMP 클라이언트는 shared/realtime 안에서만 (지도 SDK 경계와 같은 규칙, frontend_blueprint 8.8) */
const stompOnlyInRealtime = {
  name: "@stomp/stompjs",
  message: "STOMP 클라이언트는 shared/realtime 안에서만 씁니다. 대화는 @/entities/conversation의 훅을 쓰세요.",
};
/** Firebase SDK는 shared/push 안에서만 (지도 SDK · STOMP와 같은 경계, frontend_blueprint 8.11) */
const firebaseOnlyInPush = {
  group: ["firebase", "firebase/*"],
  message: "Firebase SDK는 shared/push 안에서만 씁니다. 푸시 등록은 @/features/push-device를 쓰세요.",
};
const sharedUiBarrel = {
  name: "@/shared/ui",
  message: "shared/ui는 파일 경로로 import하세요. 예: @/shared/ui/Button",
};
const layer = (patterns, message) => ({ group: patterns, message });

const eslintConfig = defineConfig([
  ...nextVitals,
  ...nextTs,
  {
    files: ["src/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-imports": ["error", { paths: [sharedUiBarrel, stompOnlyInRealtime], patterns: [sliceInternals, firebaseOnlyInPush] }],
    },
  },
  {
    files: ["src/shared/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-imports": [
        "error",
        {
          paths: [stompOnlyInRealtime],
          patterns: [layer(["@/entities*", "@/features*", "@/widgets*", "@/app*"], "shared는 상위 계층을 import할 수 없어요."), firebaseOnlyInPush],
        },
      ],
    },
  },
  {
    files: ["src/shared/realtime/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-imports": [
        "error",
        { patterns: [layer(["@/entities*", "@/features*", "@/widgets*", "@/app*"], "shared는 상위 계층을 import할 수 없어요."), firebaseOnlyInPush] },
      ],
    },
  },
  {
    files: ["src/shared/push/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-imports": [
        "error",
        { paths: [stompOnlyInRealtime], patterns: [layer(["@/entities*", "@/features*", "@/widgets*", "@/app*"], "shared는 상위 계층을 import할 수 없어요.")] },
      ],
    },
  },
  {
    files: ["src/entities/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-imports": [
        "error",
        {
          paths: [sharedUiBarrel, stompOnlyInRealtime],
          patterns: [sliceInternals, firebaseOnlyInPush, layer(["@/features*", "@/widgets*", "@/app*"], "entities는 features·widgets·app을 import할 수 없어요.")],
        },
      ],
    },
  },
  {
    files: ["src/features/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-imports": [
        "error",
        {
          paths: [sharedUiBarrel, stompOnlyInRealtime],
          patterns: [sliceInternals, firebaseOnlyInPush, layer(["@/features*", "@/widgets*", "@/app*"], "feature끼리 import하지 말고 위 계층(widgets·app)에서 조합하세요.")],
        },
      ],
    },
  },
  {
    files: ["src/widgets/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-imports": [
        "error",
        { paths: [sharedUiBarrel, stompOnlyInRealtime], patterns: [sliceInternals, firebaseOnlyInPush, layer(["@/widgets*", "@/app*"], "widgets는 다른 widget·app을 import할 수 없어요.")] },
      ],
    },
  },
  {
    // mock 서버는 앱 번들 밖의 개발 도구라 요청 본문 타입을 느슨하게 둡니다.
    // mock은 백엔드를 대신하는 별도 서버라 프론트 코드(src)를 import하지 않습니다(타입 포함). 양방향 확인은 mocks/independence.test.ts
    files: ["mocks/**/*.ts"],
    rules: {
      "@typescript-eslint/no-explicit-any": "off",
      "no-restricted-imports": [
        "error",
        {
          patterns: [
            {
              regex: "^@/|(^|/)src/",
              message: "mock은 백엔드처럼 프론트 코드(src)에 의존하지 않습니다. 필요한 규칙 · 타입은 mocks 안에 둡니다.",
            },
          ],
        },
      ],
    },
  },
  globalIgnores([".next/**", "out/**", "build/**", "next-env.d.ts"]),
]);

export default eslintConfig;
