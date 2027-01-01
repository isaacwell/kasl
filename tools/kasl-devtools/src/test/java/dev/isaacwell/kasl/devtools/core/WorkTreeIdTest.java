package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 경로에 따라 달라지는지, 심볼릭 링크를 푸는지는 kasl-repo-tools의 {@code CheckoutIdTest}가 본다. */
class WorkTreeIdTest {

    @Test
    @DisplayName("이름 조각은 경로 글자의 SHA-256 앞 8글자다(바뀌면 개발용 데이터의 이름이 달라진다)")
    void hash_knownPath_isSha256Prefix() {
        // When
        String id = WorkTreeId.hash("/home/u/kasl");

        // Then
        // printf %s /home/u/kasl | sha256sum
        assertThat(id).isEqualTo("0faeead2");
    }
}
