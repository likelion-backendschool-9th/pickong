import { describe, expect, it } from "vitest";
import { encodeWithinTarget, fitWithin, ImagePrepareError, MAX_IMAGE_EDGE, type Encode, type OutputType } from "./image";

describe("fitWithin", () => {
  it("긴 변이 최대보다 작거나 같으면 그대로 둔다 (키우지 않음)", () => {
    expect(fitWithin(800, 600)).toEqual({ width: 800, height: 600 });
    expect(fitWithin(MAX_IMAGE_EDGE, 100)).toEqual({ width: MAX_IMAGE_EDGE, height: 100 });
  });

  it("가로 사진은 가로를 최대(1440)로 맞추고 비율을 유지한다", () => {
    expect(fitWithin(4032, 3024)).toEqual({ width: 1440, height: 1080 });
  });

  it("세로 사진은 세로를 최대로 맞춘다", () => {
    expect(fitWithin(3024, 4032)).toEqual({ width: 1080, height: 1440 });
  });

  it("아주 긴 사진도 짧은 변이 0이 되지 않는다", () => {
    expect(fitWithin(100000, 10, 2048).height).toBeGreaterThanOrEqual(1);
  });
});

/**
 * 가짜 저장 함수: 크기(byte) = 긴 변 × 품질 × factor. 호출 기록을 남김
 * webp가 false면 Safari처럼 WebP 요청에 PNG를 돌려줌
 */
function fakeEncoder(factor: number, { webp = true } = {}) {
  const calls: { edge: number; type: OutputType; quality: number }[] = [];
  const encode: Encode = async (edge, type, quality) => {
    calls.push({ edge, type, quality });
    const outType = type === "image/webp" && !webp ? "image/png" : type;
    // encodeWithinTarget은 결과의 size · type만 읽음. 실제 바이트를 만들면 "10MB 초과" 경우에 1GB 넘는 배열을 여러 번 만들어
    // 전체 테스트 실행에서 시간 초과가 났음 → 크기만 가진 가짜 Blob을 돌려줌
    return { size: Math.round(edge * quality * factor), type: outType } as Blob;
  };
  return { encode, calls };
}

describe("encodeWithinTarget", () => {
  it("처음부터 목표 안이면 WebP 최고 품질 한 번으로 끝낸다", async () => {
    const { encode, calls } = fakeEncoder(100);

    const blob = await encodeWithinTarget(encode, 1440, 200_000);

    expect(blob.type).toBe("image/webp");
    expect(calls).toEqual([{ edge: 1440, type: "image/webp", quality: 0.8 }]);
  });

  it("목표를 넘으면 품질을 0.8 → 0.7 → 0.6 순서로 낮춘다", async () => {
    // 1440 × 0.7 × 1000 = 1,008,000 > 1,000,000, × 0.6 = 864,000 → 0.6에서 통과
    const { encode, calls } = fakeEncoder(1000);

    const blob = await encodeWithinTarget(encode, 1440, 1_000_000);

    expect(calls.map((c) => c.quality)).toEqual([0.8, 0.7, 0.6]);
    expect(blob.size).toBeLessThanOrEqual(1_000_000);
  });

  it("가장 낮은 품질로도 넘으면 긴 변을 0.8배로 줄여 다시 시도한다", async () => {
    const { encode, calls } = fakeEncoder(1500);

    await encodeWithinTarget(encode, 1440, 1_000_000);

    expect(calls.slice(0, 4).map((c) => [c.edge, c.quality])).toEqual([
      [1440, 0.8],
      [1440, 0.7],
      [1440, 0.6],
      [1152, 0.8],
    ]);
  });

  it("브라우저가 WebP를 못 만들면 JPEG로 처음 크기부터 다시 한다 (끝없이 반복하지 않음)", async () => {
    const { encode, calls } = fakeEncoder(100, { webp: false });

    const blob = await encodeWithinTarget(encode, 1440, 200_000);

    expect(blob.type).toBe("image/jpeg");
    expect(calls).toEqual([
      { edge: 1440, type: "image/webp", quality: 0.8 },
      { edge: 1440, type: "image/jpeg", quality: 0.82 },
    ]);
  });

  it("끝까지 목표를 못 맞추면 가장 작은 결과를 쓰고, 그것도 10MB를 넘으면 올리지 않는다", async () => {
    const huge = fakeEncoder(1_000_000);
    await expect(encodeWithinTarget(huge.encode, 1440, 1)).rejects.toBeInstanceOf(ImagePrepareError);

    const large = fakeEncoder(3000);
    const blob = await encodeWithinTarget(large.encode, 1440, 1);
    expect(blob.size).toBe(Math.min(...large.calls.map((c) => Math.round(c.edge * c.quality * 3000))));
  });
});
