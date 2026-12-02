export interface ConfirmedAdminPlaceImage {
  mediaId: string;
  url: string;
  contentType: string;
  sizeBytes: number;
}

export interface AdminPlaceUploadEntry {
  file: File;
  subject: string;
  /** 실제로 올린 압축본 (prepareImage). 다시 시도할 때 같은 파일로 확인 · 전송함 */
  upload?: Blob;
  mediaId: string;
  confirmed?: ConfirmedAdminPlaceImage;
}

export type AdminPlaceUploadCache = { current: AdminPlaceUploadEntry | null };

export function findAdminPlaceUpload(cache: AdminPlaceUploadCache, file: File, subject: string) {
  const entry = cache.current;
  return entry?.file === file && entry.subject === subject ? entry : null;
}
