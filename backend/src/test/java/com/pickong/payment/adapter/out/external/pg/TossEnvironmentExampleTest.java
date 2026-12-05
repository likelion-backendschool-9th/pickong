package com.pickong.payment.adapter.out.external.pg;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class TossEnvironmentExampleTest {
    @Test
    void examplesNameTheVariablesAndDoNotAssignAKey() throws Exception {
        String backend = Files.readString(Path.of(".env.example"));
        assertThat(assignment(backend, "TOSS_SECRET_KEY")).isEmpty();
        assertThat(assignment(backend, "TOSS_WEBHOOK_SECURITY_KEY")).isEmpty();
        assertThat(backend).doesNotContain("live_sk").doesNotContain("live_ck");

        String frontend = Files.readString(Path.of("..", "frontend", ".env.local.example"));
        assertThat(assignment(frontend, "NEXT_PUBLIC_TOSS_CLIENT_KEY")).isEmpty();
        assertThat(frontend).doesNotContain("live_ck").doesNotContain("TOSS_SECRET_KEY");
    }

    private static String assignment(String file, String name) {
        for (String line : file.split("\\R")) {
            if (line.startsWith(name + "=")) {
                return line.substring(name.length() + 1).trim();
            }
        }
        throw new AssertionError(name);
    }
}
