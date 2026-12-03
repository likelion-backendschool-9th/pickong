package com.pickong.notification.adapter.out.external.fcm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.SendResponse;
import com.pickong.notification.application.dto.PushMessage;
import com.pickong.notification.application.dto.PushTarget;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** FCM 응답에 따라 지울 기기를 고르는지 */
class FcmPushSenderTest {

    private static final PushMessage MESSAGE = new PushMessage("찜콩", "본문", "FOLLOW", "/users/jimin", null);

    private final FirebaseMessaging messaging = mock(FirebaseMessaging.class);
    private final FcmPushSender sender = new FcmPushSender(messaging, "https://pickong.app/");

    @Test
    @DisplayName("UNREGISTERED · SENDER_ID_MISMATCH인 기기만 지울 기기로 돌려주고, 다른 실패는 지우지 않음")
    void gone() throws Exception {
        // 응답 목을 먼저 만들어 둠 (when(...) 안에서 다른 목을 만들면 스텁이 끝나지 않음)
        List<SendResponse> results = List.of(ok(), failed(MessagingErrorCode.UNREGISTERED),
                failed(MessagingErrorCode.INVALID_ARGUMENT), failed(MessagingErrorCode.SENDER_ID_MISMATCH),
                failed(MessagingErrorCode.UNAVAILABLE));
        BatchResponse response = mock(BatchResponse.class);
        when(response.getResponses()).thenReturn(results);
        when(messaging.sendEach(anyList())).thenReturn(response);

        List<Long> gone = sender.send(List.of(target(1), target(2), target(3), target(4), target(5)), MESSAGE);

        assertThat(gone).containsExactly(2L, 4L);
    }

    @Test
    @DisplayName("요청 전체가 실패하면 아무 기기도 지우지 않음")
    void wholeFailure() throws Exception {
        FirebaseMessagingException error = mock(FirebaseMessagingException.class);
        when(messaging.sendEach(anyList())).thenThrow(error);

        assertThat(sender.send(List.of(target(1)), MESSAGE)).isEmpty();
    }

    @Test
    @DisplayName("키는 JSON 원문이나 base64 모두 받음")
    void credentialsFormat() {
        String json = "{\"type\":\"service_account\"}";
        assertThat(FcmConfig.json(json)).isEqualTo(json.getBytes(StandardCharsets.UTF_8));
        assertThat(FcmConfig.json(Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8))))
                .isEqualTo(json.getBytes(StandardCharsets.UTF_8));
    }

    private static PushTarget target(long id) {
        return new PushTarget(id, 9L, "token-" + id);
    }

    private static SendResponse ok() {
        SendResponse r = mock(SendResponse.class);
        when(r.isSuccessful()).thenReturn(true);
        return r;
    }

    private static SendResponse failed(MessagingErrorCode code) {
        FirebaseMessagingException e = mock(FirebaseMessagingException.class);
        when(e.getMessagingErrorCode()).thenReturn(code);
        SendResponse r = mock(SendResponse.class);
        when(r.isSuccessful()).thenReturn(false);
        when(r.getException()).thenReturn(e);
        return r;
    }
}
