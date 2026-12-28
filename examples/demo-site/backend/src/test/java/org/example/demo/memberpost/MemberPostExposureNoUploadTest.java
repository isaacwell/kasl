package org.example.demo.memberpost;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.exposure.ExposureDeletion;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;

import java.util.Locale;

/**
 * 회원의 이미지 올리기를 쓰지 않는 사이트의 노출 점검: 삭제 안내가 이미지를 말하지 않는다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "kasl.member.upload.enabled=false")
class MemberPostExposureNoUploadTest {

    @Autowired
    private MemberPostExposureSource source;

    @Autowired
    private MessageSource messages;

    @Nested
    @DisplayName("deletion 테스트")
    class DeletionTest {

        @Test
        @DisplayName("삭제 안내는 함께 지워지는 댓글만 알린다")
        void deletion_noUpload_mentionsCommentsOnly() {
            // Given
            ExposureDeletion.OnFindings deletion = (ExposureDeletion.OnFindings) source.deletion();

            // When
            String notice = messages.getMessage(deletion.noticeKey(), null, Locale.KOREAN);

            // Then
            assertThat(notice).isEqualTo("이 글에 달린 댓글도 함께 삭제됩니다.");
        }
    }
}
