package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 로그인 유지의 기기 이름: User-Agent에서 브라우저와 운영체제의 이름만 고른다.
 */
class MemberKeepLoginsTest {

    @Nested
    @DisplayName("deviceLabel 테스트")
    class DeviceLabelTest {

        @Test
        @DisplayName("윈도의 크롬은 'Chrome · Windows'다")
        void deviceLabel_chromeOnWindows_namesBrowserAndOs() {
            // Given
            String agent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/131.0.0.0 Safari/537.36";

            // When
            String label = MemberKeepLogins.deviceLabel(agent);

            // Then
            assertThat(label).isEqualTo("Chrome · Windows");
        }

        @Test
        @DisplayName("엣지는 크롬 표시가 함께 있어도 엣지로 읽는다")
        void deviceLabel_edge_isNotChrome() {
            // Given
            String agent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0";

            // When
            String label = MemberKeepLogins.deviceLabel(agent);

            // Then
            assertThat(label).isEqualTo("Edge · macOS");
        }

        @Test
        @DisplayName("아이폰의 사파리는 맥 표시가 함께 있어도 iOS로 읽는다")
        void deviceLabel_safariOnIphone_isIos() {
            // Given
            String agent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 "
                    + "(KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1";

            // When
            String label = MemberKeepLogins.deviceLabel(agent);

            // Then
            assertThat(label).isEqualTo("Safari · iOS");
        }

        @Test
        @DisplayName("안드로이드의 삼성 인터넷을 가려낸다")
        void deviceLabel_samsungInternet_isNamed() {
            // Given
            String agent = "Mozilla/5.0 (Linux; Android 14; SM-S921N) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "SamsungBrowser/26.0 Chrome/122.0.0.0 Mobile Safari/537.36";

            // When
            String label = MemberKeepLogins.deviceLabel(agent);

            // Then
            assertThat(label).isEqualTo("Samsung Internet · Android");
        }

        @Test
        @DisplayName("모르는 값이나 빈 값이면 이름이 없다(원문을 남기지 않는다)")
        void deviceLabel_unknownAgent_isNull() {
            // Given
            String agent = "curl/8.10.1";

            // When
            String label = MemberKeepLogins.deviceLabel(agent);

            // Then
            assertThat(label).isNull();
        }
    }
}
