package com.pickong.media.application.port.out;

import com.pickong.media.domain.model.MediaFile;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** media_files 저장과 조회 out-port */
public interface MediaPersistencePort {

    /** 새 기록이면 id를 채워서, 있던 기록이면 바뀐 값을 저장해서 돌려줌 */
    MediaFile save(MediaFile media);

    /** 한 회원의 발급 요청을 줄 세움. 트랜잭션이 끝나면 풀림 (동시에 요청해 횟수 제한을 넘지 못하게, #354) */
    void lockUploadsOf(Long userId);

    /** 그 시각 이후에 이 회원이 발급받아 남아 있는 사진 기록 수 (용도와 상태는 가리지 않음) */
    long countIssuedSince(Long userId, OffsetDateTime since);

    /** 잠그지 않고 읽음 (비공개 사진의 서명된 주소를 만들 때) */
    Optional<MediaFile> findById(Long mediaId);

    /** 사진 기록을 지움. 게시물이 이 사진을 쓰고 있으면 FK(V25)가 막음 */
    void delete(MediaFile media);

    /** 확인(confirm) 중에 같은 사진의 확인 요청이 동시에 와도 한 번씩만 처리되게 행을 잠그고 읽음 */
    Optional<MediaFile> findByIdForUpdate(Long mediaId);

    /** 게시물에 연결할 사진들을 잠그고 읽음. 같은 사진으로 동시에 두 게시물을 만들면 뒤 요청이 앞 요청이 끝날 때까지 기다림 */
    List<MediaFile> findAllByIdsForUpdate(Collection<Long> mediaIds);

    Optional<MediaFile> findAdminPlaceImage(long mediaId, long adminId);

    Optional<MediaFile> findAdminPlaceImageForUpdate(long mediaId, long adminId);
}
