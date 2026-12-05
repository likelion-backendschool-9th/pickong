package com.pickong.monitoring.adapter.out.external;

import com.pickong.monitoring.application.port.out.AlertPort;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Discord 웹훅 알림. 주소는 비밀값이라 로그에 남기지 않고, 비어 있으면 알림을 끔 */
@Component
public class DiscordAlertAdapter implements AlertPort {

    private static final Logger log = LoggerFactory.getLogger(DiscordAlertAdapter.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final JsonMapper json;
    private final String webhookUrl;

    public DiscordAlertAdapter(JsonMapper json, @Value("${pickong.monitoring.discord-webhook-url:}") String webhookUrl) {
        this.json = json;
        this.webhookUrl = webhookUrl.strip();
    }

    @Override
    public boolean isConfigured() {
        return webhookUrl.startsWith("https://");
    }

    @Override
    public boolean send(String message) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(webhookUrl))
                    .timeout(TIMEOUT)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("content", message))))
                    .build();
            int status = client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status / 100 != 2) {
                log.warn("Discord 알림 실패: HTTP {}", status);
            }
            return status / 100 == 2;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            // 예외 메시지에 주소가 섞일 수 있어 종류만 남김
            log.warn("Discord 알림 실패: {}", e.getClass().getSimpleName());
            return false;
        }
    }
}
