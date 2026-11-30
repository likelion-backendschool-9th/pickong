package com.pickong.media.application.port.in;

import com.pickong.media.application.dto.UploadedMedia;

public interface AdminPlaceMediaAccessUseCase {
    /** Locks the confirmed image until the caller's place transaction finishes. */
    UploadedMedia lockConfirmedImage(long adminId, long mediaId);
}
