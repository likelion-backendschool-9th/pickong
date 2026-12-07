package com.pickong.payment.adapter.out.external.pg;

import com.pickong.payment.application.service.PaymentRecoveryProperties;
import tools.jackson.databind.json.JsonMapper;
import com.pickong.payment.application.port.out.PaymentGatewayPort;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** 시크릿 키가 없으면 승인을 성공으로 처리하지 않는 어댑터를 둡니다. */
@Configuration
@EnableConfigurationProperties({TossPaymentProperties.class, PaymentRecoveryProperties.class})
public class PaymentGatewayConfig {
    @Bean
    public PaymentGatewayPort paymentGatewayPort(TossPaymentProperties properties, JsonMapper json, Environment environment) {
        if (!properties.hasSecretKey()) {
            return new UnconfiguredPaymentGatewayAdapter();
        }
        TossKeyPolicy.requireUsable(properties.secretKey(), environment);
        return new TossPaymentGatewayAdapter(tossClient(properties), json);
    }

    private static RestClient tossClient(TossPaymentProperties properties) {
        String token = Base64.getEncoder().encodeToString((properties.secretKey() + ":").getBytes(StandardCharsets.UTF_8));
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Basic " + token)
                .build();
    }
}
