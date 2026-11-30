export interface ConfirmedAdminPlaceImage {
  mediaId: string;
  url: string;
  contentType: string;
  sizeBytes: number;
}

export interface AdminPlaceUploadEntry {
  file: File;
  subject: string;
  mediaId: string;
  confirmed?: ConfirmedAdminPlaceImage;
}

export type AdminPlaceUploadCache = { current: AdminPlaceUploadEntry | null };

export function findAdminPlaceUpload(cache: AdminPlaceUploadCache, file: File, subject: string) {
  const entry = cache.current;
  return entry?.file === file && entry.subject === subject ? entry : null;
}
