import { ApiError } from "@/shared/api/errors";

/** 업로드 전 사진의 긴 변 최대 길이(px). 피드 화면 폭(최대 480px)의 고해상도 표시에 충분하고 용량을 크게 줄임 */
export const MAX_IMAGE_EDGE = 2048;

/** 서버가 받는 최대 크기(백엔드 MediaFile.MAX_SIZE_BYTES와 같음) */
export const MAX_UPLOAD_BYTES = 10 * 1024 * 1024;

/** JPEG 다시 저장 품질. 0.85면 눈으로 차이가 거의 없고 용량은 원본보다 크게 줄어듦 */
const JPEG_QUALITY = 0.85;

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

/**
 * 업로드할 사진 준비: canvas에 다시 그려 JPEG로 저장함
 * - 다시 그리면 EXIF(촬영 위치 GPS, 기기 정보)가 모두 빠짐. 원본 파일을 그대로 올리면 다른 사람이 사진 위치를 알 수 있음
 * - 긴 변을 MAX_IMAGE_EDGE로 줄여 10MB 제한 안에 들어오게 함
 * - 브라우저가 읽지 못하는 형식(예: Chrome의 HEIC)은 ImagePrepareError
 * 브라우저 전용 (createImageBitmap, canvas)
 */
export async function prepareImage(source: Blob): Promise<Blob> {
  let bitmap: ImageBitmap;
  try {
    // from-image: 사진의 회전 정보(EXIF Orientation)를 먼저 적용해 그려서, 정보를 지워도 사진이 눕지 않게 함
    bitmap = await createImageBitmap(source, { imageOrientation: "from-image" });
  } catch {
    throw new ImagePrepareError("이 사진 형식은 올릴 수 없어요. JPG · PNG · WEBP 사진을 골라 주세요.");
  }
  const { width, height } = fitWithin(bitmap.width, bitmap.height);
  const canvas = document.createElement("canvas");
  canvas.width = width;
  canvas.height = height;
  const context = canvas.getContext("2d");
  if (!context) {
    bitmap.close();
    throw new ImagePrepareError("사진을 준비하지 못했어요. 다시 시도해 주세요.");
  }
  // PNG의 투명한 부분이 JPEG에서 검게 나오지 않게 흰 바탕을 먼저 깖
  context.fillStyle = "#ffffff";
  context.fillRect(0, 0, width, height);
  context.drawImage(bitmap, 0, 0, width, height);
  bitmap.close();

  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, "image/jpeg", JPEG_QUALITY));
  if (!blob) throw new ImagePrepareError("사진을 준비하지 못했어요. 다시 시도해 주세요.");
  if (blob.size > MAX_UPLOAD_BYTES) throw new ImagePrepareError("사진이 너무 커요. 10MB 이하 사진을 골라 주세요.");
  return blob;
}
