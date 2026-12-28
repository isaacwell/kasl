package dev.isaacwell.kasl.ai.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.ai.AiTool;
import dev.isaacwell.kasl.ai.AiToolAudience;
import dev.isaacwell.kasl.ai.AiToolRisk;
import dev.isaacwell.kasl.ai.AiTaskPermission;
import dev.isaacwell.kasl.ai.AiToolContext;
import dev.isaacwell.kasl.ai.AiToolSummary;
import dev.isaacwell.kasl.ai.AiTools;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 대화 엔진의 작은 부품: 도구 등록 규칙, 답변 정화. DB와 공급자가 필요 없다. 서명한 대화는 {@link AiConversationStatesTest}가 본다.
 */
class ConversationUnitsTest {

    private static AiTool tool(String name, AiToolAudience audience, AiToolRisk risk) {
        return new AiTool() {

            @Override
            public String name() {
                return name;
            }

            @Override
            public AiToolAudience audience() {
                return audience;
            }

            @Override
            public AiToolRisk risk() {
                return risk;
            }

            @Override
            public String description() {
                return "설명";
            }

            @Override
            public String inputSchema() {
                return "{\"type\":\"object\"}";
            }

            @Override
            public String labelKey() {
                return "k";
            }

            @Override
            public String execute(AiToolContext context, Map<String, Object> arguments) {
                return "";
            }
        };
    }

    @Nested
    @DisplayName("AiToolRegistry 테스트")
    class RegistryTest {

        @Test
        @DisplayName("방문자 AI의 변경 도구는 등록할 수 없다(앱이 시작하지 않는다)")
        void constructor_visitorWriteTool_isRejected() {
            // Given, When, Then
            assertThatThrownBy(() -> new AiToolRegistry(List.of(tool("bad_tool", AiToolAudience.VISITOR,
                    AiToolRisk.WRITE)))).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("조회만");
        }

        @Test
        @DisplayName("같은 이름의 도구가 둘이거나 이름이 틀리면 거부한다")
        void constructor_duplicateOrBadName_isRejected() {
            // Given, When, Then
            assertThatThrownBy(() -> new AiToolRegistry(List.of(tool("a_tool", AiToolAudience.ADMIN,
                    AiToolRisk.READ), tool("a_tool", AiToolAudience.VISITOR, AiToolRisk.READ)))).isInstanceOf(
                            IllegalStateException.class);
            assertThatThrownBy(() -> new AiToolRegistry(List.of(tool("Bad-Name", AiToolAudience.ADMIN,
                    AiToolRisk.READ)))).isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("방문자 도구는 관리자 대화에서, 관리자 도구는 방문자 대화에서 찾아지지 않는다")
        void find_otherAudience_returnsNull() {
            // Given
            AiToolRegistry registry = new AiToolRegistry(List.of(tool("admin_tool", AiToolAudience.ADMIN,
                    AiToolRisk.READ), tool("visitor_tool", AiToolAudience.VISITOR, AiToolRisk.READ)));

            // When, Then
            assertThat(List.of(String.valueOf(registry.find("admin_tool", AiToolAudience.VISITOR)), String.valueOf(
                    registry.find("visitor_tool", AiToolAudience.ADMIN)),
                    registry.forVisitor()
                            .stream()
                            .map(AiTool::name)
                            .toList()
                            .toString()))
                    .containsExactly("null", "null", "[visitor_tool]");
        }

        @Test
        @DisplayName("도구에는 편집 화면의 권한(AiTaskPermission.editing)을 쓸 수 없다(앱이 시작하지 않는다)")
        void registry_toolWithEditingPermission_isRejected() {
            // Given
            AiTool tool = AiTools.read("edit_bound", AiToolAudience.ADMIN, "설명", "{\"type\":\"object\"}", "key",
                    AiTaskPermission.editing(), (context, arguments) -> "결과");

            // When, Then
            assertThatThrownBy(() -> new AiToolRegistry(List.of(tool))).isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("람다 도우미로 만든 변경 도구는 변경 위험 수준이다")
        void write_helper_createsWriteTool() {
            // Given, When
            AiTool tool = AiTools.write("w_tool", "설명", "{\"type\":\"object\"}", "k", AiTaskPermission.anyAdmin(),
                    (context, arguments) -> new AiToolSummary("k", List.of()), (context,
                            arguments) -> "ok");

            // Then
            assertThat(List.of(tool.risk()
                    .name(),
                    tool.audience()
                            .name()))
                    .containsExactly("WRITE", "ADMIN");
        }
    }

    @Nested
    @DisplayName("ReplySanitizer 테스트")
    class SanitizerTest {

        @Test
        @DisplayName("제어 문자를 지우고, 방문자 답에서는 허용하지 않은 주소와 www 주소를 바꾼다")
        void forVisitor_removesControlsAndDisallowedLinks() {
            // Given
            String text = "안녕\u0000하세요 https://a.example/x, www.b.example 와 HTTPS://OK.example/y";

            // When
            String plain = ReplySanitizer.plain(text);
            String visitor = ReplySanitizer.forVisitor(text, List.of("https://ok.example/"), "(삭제)");

            // Then
            assertThat(List.of(plain.contains("\u0000") + "", visitor)).containsExactly("false",
                    "안녕하세요 (삭제), (삭제) 와 HTTPS://OK.example/y");
        }

        @Test
        @DisplayName("허용한 호스트로 시작하기만 하는 다른 호스트의 주소는 지운다(접두어가 아니라 호스트 단위로 비교한다)")
        void forVisitor_lookalikeHost_removesLink() {
            // Given
            String text = "가 https://example.org.evil.example/a 나 https://example.org@evil.example/b "
                    + "다 https://example.org:8443/c 라 https://example.org/d";

            // When
            String visitor = ReplySanitizer.forVisitor(text, List.of("https://example.org"), "(삭제)");

            // Then
            assertThat(visitor).isEqualTo("가 (삭제) 나 (삭제) 다 (삭제) 라 https://example.org/d");
        }

        @Test
        @DisplayName("경로 접두어는 경로 토막 단위로 비교한다: /docs를 허용해도 /docs-evil은 지운다")
        void forVisitor_pathPrefix_matchesWholeSegments() {
            // Given
            String text = "가 https://example.org/docs/a 나 https://example.org/docs-evil 다 https://example.org/docs "
                    + "라 http://example.org/docs/a";

            // When
            String visitor = ReplySanitizer.forVisitor(text, List.of("https://example.org/docs"), "(삭제)");

            // Then
            assertThat(visitor).isEqualTo("가 https://example.org/docs/a 나 (삭제) 다 https://example.org/docs 라 (삭제)");
        }

        @Test
        @DisplayName("경로를 거슬러 올라가는 표기(.., %2e%2e)로 접두어 밖을 가리키는 주소는 지운다")
        void forVisitor_pathTraversal_removesLink() {
            // Given
            String text = "가 https://example.org/docs/../admin 나 https://example.org/docs/%2e%2e/admin";

            // When
            String visitor = ReplySanitizer.forVisitor(text, List.of("https://example.org/docs/"), "(삭제)");

            // Then
            assertThat(visitor).isEqualTo("가 (삭제) 나 (삭제)");
        }

        @ParameterizedTest
        @ValueSource(strings = {"example.org", "//example.org/", "ftp://example.org/", "https://", "https:///docs",
                "https://user@example.org/", "https://example.org/?q=1", "https://example.org/#top",
                "https://example.org/a/../b", "https://exa mple.org/", ""})
        @DisplayName("허용 주소의 설정이 스킴과 호스트를 갖춘 모양이 아니면 예외다(앱이 시작하지 않는다)")
        void linkPolicy_malformedSetting_throws(String value) {
            // Given
            List<String> configured = List.of("https://example.org/", value);

            // When, Then
            assertThatThrownBy(() -> ReplySanitizer.linkPolicy(configured)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("allowed-link-prefixes");
        }

        @Test
        @DisplayName("허용 주소를 설정하지 않으면 모든 주소를 지운다")
        void linkPolicy_notConfigured_allowsNothing() {
            // Given
            ReplySanitizer.LinkPolicy policy = ReplySanitizer.linkPolicy(null);

            // When
            boolean allowed = policy.allows("https://example.org/");

            // Then
            assertThat(allowed).isFalse();
        }
    }
}
