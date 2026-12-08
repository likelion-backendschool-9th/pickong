package com.pickong;

import java.nio.file.Files;
import java.nio.file.Path;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.utility.DockerImageName;

/**
 * 테스트 DB 이미지. 운영 · 로컬(compose)과 같은 {@code deploy/db/Dockerfile}(PostGIS 16-3.5 + pgvector)을 빌드해 씁니다.
 * <p>
 * DB 컨테이너를 띄우는 테스트는 이미지 이름을 직접 쓰지 않고 {@link #NAME}을 씁니다.
 * 처음 쓸 때 한 번 빌드하고, 이미지를 지우지 않아 다음 실행부터는 Docker 캐시로 바로 끝납니다.
 */
public final class PostgisImage {

    /** Gradle 테스트의 작업 폴더는 {@code backend/}입니다. */
    private static final Path DOCKERFILE = Path.of("..", "deploy", "db", "Dockerfile").toAbsolutePath().normalize();

    public static final DockerImageName NAME = DockerImageName.parse(build()).asCompatibleSubstituteFor("postgres");

    private PostgisImage() {
    }

    private static String build() {
        if (!Files.isRegularFile(DOCKERFILE)) {
            throw new IllegalStateException("DB 이미지 Dockerfile이 없습니다: " + DOCKERFILE + " (backend/ 폴더에서 테스트를 실행하세요)");
        }
        return new ImageFromDockerfile("pickong-db:test", false).withDockerfile(DOCKERFILE).get();
    }
}
