import { ApiError } from "@/shared/api/errors";
import { cropRect, type CropView } from "./crop";

/** 업로드 전 사진의 긴 변 최대 길이(px). 피드 최대 폭 480px × 고해상도 화면 3배 = 1440px이면 충분함 */
export const MAX_IMAGE_EDGE = 1440;

/** 이 크기를 넘으면 품질 · 크기를 낮춰 다시 저장함. 폰 사진은 보통 200~500KB로 들어옴 */
export const TARGET_BYTES = 1024 * 1024;

/** 서버가 받는 최대 크기(백엔드 MediaFile.MAX_SIZE_BYTES와 같음). 끝까지 줄여도 넘으면 올리지 않음 */
export const MAX_UPLOAD_BYTES = 10 * 1024 * 1024;

/** 저장 형식별 품질 단계. WebP가 같은 화질에서 JPEG보다 25~35% 작음 */
const QUALITY_STEPS = {
  "image/webp": [0.8, 0.7, 0.6],
  "image/jpeg": [0.82, 0.72, 0.62],
} as const;

/** 품질을 다 낮춰도 크면 긴 변을 이 비율로 줄여 다시 시도함 (최대 횟수까지) */
const SHRINK_RATIO = 0.8;
const MAX_SHRINKS = 3;

export type OutputType = keyof typeof QUALITY_STEPS;

/**
 * 비율을 유지하며 긴 변이 max를 넘지 않게 줄인 크기. 이미 작으면 그대로(키우지 않음)
 * 순수 함수라 브라우저 없이 테스트함
 */
export function fitWithin(width: number, height: number, max: number = MAX_IMAGE_EDGE): { width: number; height: number } {
  const longest = Math.max(width, height);
  if (longest <= max) return { width, height };
  const scale = max / longest;
  return { width: Math.max(1, Math.round(width * scale)), height: Math.max(1, Math.round(height * scale)) };
}

/** 사진을 올릴 수 없을 때 화면에 보여 줄 이유. errorMessage()가 메시지를 그대로 보여 주게 ApiError를 상속함 */
export class ImagePrepareError extends ApiError {
  constructor(message: string) {
    super(0, "IMAGE_PREPARE_FAILED", message);
  }
}

/** 한 번 저장하기: 긴 변(longEdge) · 형식 · 품질로 저장한 결과. 브라우저가 그 형식을 못 만들면 다른 type의 Blob이 옴 */
export type Encode = (longEdge: number, type: OutputType, quality: number) => Promise<Blob | null>;

/**
 * 목표 크기 안에 들어오게 저장함 (브라우저 없이 테스트할 수 있게 저장 함수를 받음)
 * 1. WebP 최고 품질로 저장 → 브라우저가 WebP를 못 만들면(Safari 일부는 PNG로 돌려줌) JPEG로 바꿔 처음부터
 * 2. 목표(1MB)를 넘으면 품질을 한 단계씩 낮춤
 * 3. 가장 낮은 품질로도 넘으면 긴 변을 0.8배로 줄여 2번부터 다시 (최대 3번)
 * 4. 끝까지 목표를 넘으면 가장 작은 결과를 돌려주고, 그것도 서버 제한(10MB)을 넘으면 ImagePrepareError
 */
export async function encodeWithinTarget(
  encode: Encode,
  longEdge: number,
  target: number = TARGET_BYTES,
  type: OutputType = "image/webp",
): Promise<Blob> {
  let smallest: Blob | null = null;
  let edge = longEdge;
  for (let shrink = 0; shrink <= MAX_SHRINKS; shrink += 1) {
    for (const quality of QUALITY_STEPS[type]) {
      const blob = await encode(edge, type, quality);
      if (!blob) throw new ImagePrepareError("사진을 준비하지 못했어요. 다시 시도해 주세요.");
      if (blob.type !== type) {
        // 이 브라우저는 WebP를 만들 수 없음 → JPEG로 처음 크기부터 다시 (JPEG는 모든 브라우저가 만듦)
        if (type === "image/webp") return encodeWithinTarget(encode, longEdge, target, "image/jpeg");
        throw new ImagePrepareError("사진을 준비하지 못했어요. 다시 시도해 주세요.");
      }
      if (!smallest || blob.size < smallest.size) smallest = blob;
      if (blob.size <= target) return blob;
    }
    edge = Math.max(1, Math.round(edge * SHRINK_RATIO));
  }
  if (!smallest || smallest.size > MAX_UPLOAD_BYTES) {
    throw new ImagePrepareError("사진이 너무 커요. 10MB 이하 사진을 골라 주세요.");
  }
  return smallest;
}

/**
 * 업로드할 사진 준비: canvas에 다시 그려 압축함
 * - 다시 그리면 EXIF(촬영 위치 GPS, 기기 정보)가 모두 빠짐. 원본 파일을 그대로 올리면 다른 사람이 사진 위치를 알 수 있음
 * - 긴 변 1440px, WebP(안 되면 JPEG), 1MB 목표 (encodeWithinTarget)
 * - 브라우저가 읽지 못하는 형식(예: Chrome의 HEIC)은 ImagePrepareError
 * 브라우저 전용 (createImageBitmap, canvas)
 */
export async function prepareImage(source: Blob): Promise<Blob> {
  const bitmap = await readBitmap(source);
  const canvas = document.createElement("canvas");
  const context = canvas.getContext("2d");
  if (!context) {
    bitmap.close();
    throw new ImagePrepareError("사진을 준비하지 못했어요. 다시 시도해 주세요.");
  }

  const encode: Encode = (longEdge, type, quality) => {
    const { width, height } = fitWithin(bitmap.width, bitmap.height, longEdge);
    canvas.width = width;
    canvas.height = height;
    // PNG의 투명한 부분이 검게 나오지 않게 흰 바탕을 먼저 깖
    context.fillStyle = "#ffffff";
    context.fillRect(0, 0, width, height);
    context.drawImage(bitmap, 0, 0, width, height);
    return new Promise((resolve) => canvas.toBlob(resolve, type, quality));
  };

  try {
    return await encodeWithinTarget(encode, MAX_IMAGE_EDGE);
  } finally {
    bitmap.close();
  }
}

/** 사진 읽기. from-image: 회전 정보(EXIF Orientation)를 먼저 적용해 그려서, 정보를 지워도 사진이 눕지 않게 함 */
async function readBitmap(source: Blob): Promise<ImageBitmap> {
  try {
    return await createImageBitmap(source, { imageOrientation: "from-image" });
  } catch {
    throw new ImagePrepareError("이 사진 형식은 올릴 수 없어요. JPG · PNG · WEBP 사진을 골라 주세요.");
  }
}

/** 자른 사진의 중간 저장 품질. 올릴 때 prepareImage가 한 번 더 압축하므로 화질이 거의 줄지 않게 높게 둠 */
const CROP_QUALITY = 0.92;

/**
 * 사진 자르기: 틀(가로/세로 = aspect)에서 고른 영역(view, shared/lib/crop)만 새 사진으로 만듦
 * - 결과는 긴 변 1440px 이하 JPEG 파일이라 기존 업로드(prepareImage → uploadPhoto)를 그대로 거침
 * - 다시 그리므로 EXIF(촬영 위치 등)도 빠짐
 * 브라우저 전용 (createImageBitmap, canvas)
 */
export async function cropImage(source: Blob, view: CropView, aspect = 1): Promise<File> {
  const bitmap = await readBitmap(source);
  try {
    const rect = cropRect({ width: bitmap.width, height: bitmap.height }, aspect, view);
    const { width, height } = fitWithin(Math.round(rect.width), Math.round(rect.height));
    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext("2d");
    if (!context) throw new ImagePrepareError("사진을 준비하지 못했어요. 다시 시도해 주세요.");
    context.fillStyle = "#ffffff";
    context.fillRect(0, 0, width, height);
    context.drawImage(bitmap, rect.x, rect.y, rect.width, rect.height, 0, 0, width, height);
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, "image/jpeg", CROP_QUALITY));
    if (!blob) throw new ImagePrepareError("사진을 준비하지 못했어요. 다시 시도해 주세요.");
    return new File([blob], "photo.jpg", { type: blob.type });
  } finally {
    bitmap.close();
  }
}
