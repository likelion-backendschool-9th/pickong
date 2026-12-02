import { readdirSync, readFileSync } from "node:fs";
import { dirname, join, relative, resolve, sep } from "node:path";
import { fileURLToPath } from "node:url";
import { describe, expect, it } from "vitest";

/**
 * mock 서버와 프론트 코드는 서로 의존하지 않습니다.
 * mock은 백엔드를 대신하는 별도 서버라 백엔드와 다른 것은 데이터뿐이고, 프론트 코드(src)를 import하지 않습니다(타입 포함).
 * 프론트도 mock 코드를 import하지 않습니다. mock 컨테이너는 mocks 폴더만 연결해서 돌기 때문에,
 * mock이 src를 불러오면 src가 쓰는 패키지(lucide-react 등)를 찾지 못해 서버가 시작하지 못합니다.
 */
const self = fileURLToPath(import.meta.url);
const root = resolve(dirname(self), "..");
/**
 * import · export … from · import() · side-effect import, 그리고 테스트에서 모듈을 불러오는 vi.mock · vi.doMock ·
 * vi.importActual · vi.importMock. ESLint no-restricted-imports는 vi.* 호출을 검사하지 않아 여기서 잡습니다.
 */
const IMPORT =
  /(?:import|export)\s[^"']*?from\s*["']([^"']+)["']|import\s*\(\s*["']([^"']+)["']\s*\)|import\s+["']([^"']+)["']|vi\.(?:mock|doMock|importActual|importMock)\s*(?:<[^>]*>)?\(\s*["']([^"']+)["']/g;

function files(dir: string): string[] {
  return readdirSync(join(root, dir), { withFileTypes: true, recursive: true })
    .filter((entry) => entry.isFile() && /\.(ts|tsx|mts)$/.test(entry.name))
    .map((entry) => join(entry.parentPath, entry.name))
    // 이 파일은 검사용 예시 문자열을 담고 있어 뺍니다
    .filter((file) => file !== self);
}

/** 소스 코드가 불러오는 모듈 경로 */
function specifiers(source: string): string[] {
  return [...source.matchAll(IMPORT)].map((match) => match[1] ?? match[2] ?? match[3] ?? match[4]);
}

/** 파일이 import하는 대상 중 target 폴더(root 기준)에 있는 것. 별칭 @/는 src로 봅니다 */
function importsInto(file: string, target: string): string[] {
  const found: string[] = [];
  for (const spec of specifiers(readFileSync(file, "utf8"))) {
    const path = spec.startsWith("@/") ? join(root, "src", spec.slice(2)) : spec.startsWith(".") ? resolve(dirname(file), spec) : null;
    if (path && relative(root, path).split(sep)[0] === target) found.push(`${relative(root, file)} → ${spec}`);
  }
  return found;
}

describe("mock ↔ 프론트 코드 독립", () => {
  it("vi.mock · vi.doMock · vi.importActual · vi.importMock으로 불러오는 경로도 찾는다", () => {
    const source = [
      'vi.mock("@/shared/lib/image", async (importOriginal) => ({}));',
      "vi.doMock('@/a', () => ({}));",
      'const actual = await vi.importActual<typeof import("@/b")>("@/b");',
      'await vi.importMock("../src/c");',
    ].join("\n");

    // vi.importActual<typeof import("@/b")>("@/b")는 같은 모듈이라 한 번만 잡혀도 됩니다
    expect(specifiers(source)).toEqual(["@/shared/lib/image", "@/a", "@/b", "../src/c"]);
  });

  it("mock은 src를 import하지 않는다 (타입 포함)", () => {
    expect(files("mocks").flatMap((file) => importsInto(file, "src"))).toEqual([]);
  });

  it("src는 mocks를 import하지 않는다", () => {
    expect(files("src").flatMap((file) => importsInto(file, "mocks"))).toEqual([]);
  });
});
