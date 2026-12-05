package com.pickong.media.application.service;

import com.pickong.admin.application.port.in.AdminPlaceWriteAccessUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.media.application.dto.UploadTicket;
import com.pickong.media.application.dto.UploadedMedia;
import com.pickong.media.application.port.in.AdminMediaUploadUseCase;
import com.pickong.media.application.port.in.AdminPlaceMediaAccessUseCase;
import com.pickong.media.application.port.out.MediaPersistencePort;
import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.application.port.out.ObjectStoragePort.StoredObject;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.model.ImageFileSignature;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import java.net.URI;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AdminMediaUploadService implements AdminMediaUploadUseCase, AdminPlaceMediaAccessUseCase {

    private final MediaPersistencePort mediaFiles;
    private final ObjectStoragePort storage;
    private final AdminPlaceWriteAccessUseCase access;
    private final TransactionTemplate transactions;

    public AdminMediaUploadService(MediaPersistencePort mediaFiles, ObjectStoragePort storage,
            AdminPlaceWriteAccessUseCase access, PlatformTransactionManager transactionManager) {
        this.mediaFiles = mediaFiles;
        this.storage = storage;
        this.access = access;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Override
    @Transactional
    public UploadTicket issue(long adminId, String contentType, long sizeBytes) {
        requireWriteAccess(adminId);
        MediaFile pending = MediaFile.issueAdminPlaceImage(adminId, contentType, sizeBytes);
        requireStorage();
        MediaFile saved = mediaFiles.save(pending);
        var signed = storageCall(() -> storage.createUploadUrl(
                saved.getPurpose(), saved.getStorageKey(), saved.getMimeType(), sizeBytes));
        return new UploadTicket(saved.getId(), signed.url(), signed.headers());
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public UploadedMedia confirm(long adminId, long mediaId) {
        requireWriteAccess(adminId);
        MediaFile pending = owned(mediaFiles.findAdminPlaceImage(mediaId, adminId).orElseThrow(AdminMediaUploadService::notFound),
                adminId);
        if (pending.isConfirmed() || pending.isFailed()) {
            return confirmed(pending);
        }
        requireStorage();
        boolean valid = verifyObject(pending);
        String url = valid ? storageCall(() -> storage.publicUrl(pending.getPurpose(), pending.getStorageKey())) : null;
        if (valid && !validPublicUrl(url)) {
            throw new BusinessException(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        }

        // Storage I/O is finished. Serialize only the state transition, and preserve any concurrent winner.
        MediaFile finished = transactions.execute(status -> {
            MediaFile current = lockOwned(adminId, mediaId);
            if (current.isConfirmed() || current.isFailed()) {
                return current;
            }
            if (valid) {
                current.markUploaded(url);
            } else {
                current.markFailed();
            }
            return mediaFiles.save(current);
        });
        if (!valid && finished.isFailed()) {
            throw new BusinessException(MediaErrorCode.MEDIA_FILE_MISMATCH);
        }
        return confirmed(finished);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UploadedMedia lockConfirmedImage(long adminId, long mediaId) {
        requireWriteAccess(adminId);
        return confirmed(lockOwned(adminId, mediaId));
    }

    private MediaFile lockOwned(long adminId, long mediaId) {
        return owned(mediaFiles.findAdminPlaceImageForUpdate(mediaId, adminId)
                .orElseThrow(AdminMediaUploadService::notFound), adminId);
    }

    private static MediaFile owned(MediaFile media, long adminId) {
        media.ensureAdminPlaceImageOwnedBy(adminId);
        return media;
    }

    private boolean verifyObject(MediaFile media) {
        String key = media.getStorageKey();
        StoredObject object = storageCall(() -> storage.findObject(media.getPurpose(), key)).orElseThrow(AdminMediaUploadService::notUploaded);
        long size = object.contentLength();
        if (size < 1 || size > MediaFile.MAX_SIZE_BYTES || !media.matches(size, object.contentType())) {
            return false;
        }
        if (object.etag() == null || object.etag().isBlank() || object.etag().startsWith("W/")) {
            throw new BusinessException(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        }
        byte[] head = read(media.getPurpose(), key, object.etag(), 0, (int) Math.min(size, ImageFileSignature.HEADER_BYTES));
        if (!ImageFileSignature.hasExpectedHeader(media.getMimeType(), head, size)) {
            return false;
        }
        if ("image/webp".equals(media.getMimeType())) {
            return true;
        }
        int tailSize = (int) Math.min(size, ImageFileSignature.TRAILER_BYTES);
        return ImageFileSignature.hasExpectedTrailer(media.getMimeType(), read(media.getPurpose(), key, object.etag(), size - tailSize, tailSize));
    }

    private byte[] read(MediaPurpose purpose, String key, String etag, long offset, int length) {
        return storageCall(() -> storage.readRange(purpose, key, etag, offset, length))
                .orElseThrow(AdminMediaUploadService::notUploaded);
    }

    private static UploadedMedia confirmed(MediaFile media) {
        if (media.isFailed()) {
            throw new BusinessException(MediaErrorCode.MEDIA_UPLOAD_FAILED);
        }
        if (!media.isConfirmed()) {
            throw notUploaded();
        }
        if (!validPublicUrl(media.getUrl()) || media.getSizeBytes() == null || media.getMimeType() == null) {
            throw notFound();
        }
        return UploadedMedia.from(media);
    }

    private static boolean validPublicUrl(String value) {
        if (value == null) {
            return false;
        }
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private void requireWriteAccess(long adminId) {
        if (!access.canCreatePlace(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }

    private void requireStorage() {
        if (!storage.isConfigured(MediaPurpose.ADMIN_PLACE_IMAGE)) {
            throw new BusinessException(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        }
    }

    private static <T> T storageCall(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (RuntimeException exception) {
            // Storage SDK errors may include request details and must not reach the client.
            throw new BusinessException(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        }
    }

    private static BusinessException notFound() {
        return new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND);
    }

    private static BusinessException notUploaded() {
        return new BusinessException(MediaErrorCode.MEDIA_NOT_UPLOADED);
    }
}
