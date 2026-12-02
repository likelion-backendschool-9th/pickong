/**
 * 게시할 사진들을 순서대로 올리고 사진 id(mediaId)를 사진 순서대로 돌려줌
 * - uploaded: 이미 올린 사진(key → mediaId). 일부만 실패해서 다시 시도할 때 성공한 사진은 다시 올리지 않음
 *   (업로드 주소는 한 번만 쓸 수 있고, 같은 사진을 두 번 올리면 저장소에 쓰지 않는 파일이 남음)
 * - 한 장이라도 실패하면 그 오류를 그대로 던지고, 그때까지 성공한 사진은 uploaded에 남아 있음
 * - 한 장씩 올림: 진행 상태(몇 장째)를 정확히 보여 주고 휴대폰 회선에서 동시 업로드로 모두 느려지지 않게
 */
export async function uploadPhotosInOrder<T extends { key: string }>(
  photos: T[],
  uploaded: Map<string, number>,
  uploadOne: (photo: T) => Promise<number>,
  onProgress: (done: number, total: number) => void,
): Promise<number[]> {
  const total = photos.length;
  let done = photos.filter((photo) => uploaded.has(photo.key)).length;
  onProgress(done, total);
  for (const photo of photos) {
    if (uploaded.has(photo.key)) continue;
    const mediaId = await uploadOne(photo);
    uploaded.set(photo.key, mediaId);
    done += 1;
    onProgress(done, total);
  }
  return photos.map((photo) => uploaded.get(photo.key) as number);
}
