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
const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const IMPORT = /(?:import|export)\s[^"']*?from\s*["']([^"']+)["']|import\s*\(\s*["']([^"']+)["']\s*\)|import\s+["']([^"']+)["']/g;

function files(dir: string): string[] {
  return readdirSync(join(root, dir), { withFileTypes: true, recursive: true })
    .filter((entry) => entry.isFile() && /\.(ts|tsx|mts)$/.test(entry.name))
    .map((entry) => join(entry.parentPath, entry.name));
}

/** 파일이 import하는 대상 중 target 폴더(root 기준)에 있는 것. 별칭 @/는 src로 봅니다 */
function importsInto(file: string, target: string): string[] {
  const found: string[] = [];
  for (const match of readFileSync(file, "utf8").matchAll(IMPORT)) {
    const spec = match[1] ?? match[2] ?? match[3];
    const path = spec.startsWith("@/") ? join(root, "src", spec.slice(2)) : spec.startsWith(".") ? resolve(dirname(file), spec) : null;
    if (path && relative(root, path).split(sep)[0] === target) found.push(`${relative(root, file)} → ${spec}`);
  }
  return found;
}

describe("mock ↔ 프론트 코드 독립", () => {
  it("mock은 src를 import하지 않는다 (타입 포함)", () => {
    expect(files("mocks").flatMap((file) => importsInto(file, "src"))).toEqual([]);
  });

  it("src는 mocks를 import하지 않는다", () => {
    expect(files("src").flatMap((file) => importsInto(file, "mocks"))).toEqual([]);
  });
});
