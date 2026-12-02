/**
 * next/image 최적화를 건너뛸 사진인지 (#231)
 * - 기기에서 고른 사진(blob: · data:)은 서버가 받을 수 없어서
 * - 우리 API가 권한을 확인하고 서명된 주소로 302하는 사진(/api/…, 채팅 사진 · 게시물 대표 사진)은 최적화 서버가 쿠키 없이 가져와 401이 나서
 * - 저장소 서명 주소(S3 서명 쿼리 X-Amz-Signature가 붙은 주소)는 30분마다 주소가 바뀌어서, 최적화하면 같은 사진을 Next 서버가 계속 다시 줄임.
 *   업로드할 때 이미 1440px · WebP로 줄였으니(#221) 그대로 보여 줌.
 *   저장소 종류(Supabase Storage → AWS S3)와 상관없이 서명 방식이 같아서 호스트 대신 서명 쿼리로 판단함
 */
export function skipsImageOptimization(src: string): boolean {
  if (src.startsWith("blob:") || src.startsWith("data:") || src.startsWith("/api/")) return true;
  try {
    return new URL(src).searchParams.has("X-Amz-Signature");
  } catch {
    return false;
  }
}
