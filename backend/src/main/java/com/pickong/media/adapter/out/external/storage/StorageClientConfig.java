package com.pickong.media.adapter.out.external.storage;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * S3 호환 저장소와 통신하는 클라이언트 두 개를 만듦
 * S3Client: HEAD 조회, 삭제처럼 서버가 직접 저장소를 부를 때 씀
 * S3Presigner: 브라우저에 내려줄 Presigned URL을 만들 때 씀 (저장소를 부르지 않고 서명만 계산함)
 * 만들 때 저장소에 접속하지 않아서 키가 없는 로컬이나 테스트에서도 앱이 시작함
 */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class StorageClientConfig {

    @Bean
    S3Client storageClient(StorageProperties properties) {
        return S3Client.builder()
                .endpointOverride(properties.endpointUri())
                .region(Region.of(properties.region()))
                .credentialsProvider(credentials(properties))
                .serviceConfiguration(pathStyle())
                // 최신 SDK가 기본으로 붙이는 체크섬 헤더를 S3 호환 저장소가 지원하지 않는 경우가 있어 필요할 때만 쓰게 함
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build();
    }

    @Bean
    S3Presigner storagePresigner(StorageProperties properties) {
        return S3Presigner.builder()
                .endpointOverride(properties.endpointUri())
                .region(Region.of(properties.region()))
                .credentialsProvider(credentials(properties))
                .serviceConfiguration(pathStyle())
                .build();
    }

    private static StaticCredentialsProvider credentials(StorageProperties properties) {
        return StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.accessKeyId(), properties.secretAccessKey()));
    }

    // 주소를 S3 API 주소/버킷/파일 모양으로 만듦 (Supabase는 이 방식만 받음)
    private static S3Configuration pathStyle() {
        return S3Configuration.builder().pathStyleAccessEnabled(true).build();
    }
}
