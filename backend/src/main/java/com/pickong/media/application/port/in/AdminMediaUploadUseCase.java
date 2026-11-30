package com.pickong.media.application.port.in;

import com.pickong.media.application.dto.UploadTicket;
import com.pickong.media.application.dto.UploadedMedia;

public interface AdminMediaUploadUseCase {
    UploadTicket issue(long adminId, String contentType, long sizeBytes);

    UploadedMedia confirm(long adminId, long mediaId);
}
