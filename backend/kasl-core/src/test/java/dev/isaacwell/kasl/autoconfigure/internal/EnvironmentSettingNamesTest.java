package dev.isaacwell.kasl.autoconfigure.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.legal.LegalProperties;
import dev.isaacwell.kasl.outbound.internal.OutboundProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.core.ResolvableType;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class EnvironmentSettingNamesTest {

    private static final Path SERVER = Path.of("../../infra/server");

    /** 앱 컨테이너에 환경 변수를 주는 파일(DB·백업·알림 컨테이너의 것은 앱이 읽지 않으므로 넣지 않는다). */
    private static final List<String> APP_ENVIRONMENT_FILES = List.of("deploy/quadlet/app.container.in",
            "deploy/quadlet/migrate.container.in", "deploy/app.env.example", "tools/kasl-render", "tools/kasl-cmd",
            "tools/kasl-deploy", "restore");

    private static final Pattern ASSIGNMENT = Pattern.compile(
            "(?m)(?:Environment=|--env \"?|printf '|^(?:# )?)(KASL_[A-Z0-9_]+)=");

    private static EnvironmentSettingNames createNames() {
        EnvironmentSettingNames names = new EnvironmentSettingNames();
        names.add("kasl", ResolvableType.forClass(KaslProperties.class));
        names.add("kasl.legal", ResolvableType.forClass(LegalProperties.class));
        names.add("kasl.outbound", ResolvableType.forClass(OutboundProperties.class));
        return names;
    }

    private static KaslProperties bind(String variable, String value) {
        MutablePropertySources sources = new MutablePropertySources();
        sources.addFirst(new SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, Map.of(variable, value)));
        return new Binder(ConfigurationPropertySources.from(sources)).bindOrCreate("kasl", KaslProperties.class);
    }

    @Nested
    @DisplayName("unknown 테스트")
    class UnknownTest {

        @ParameterizedTest
        @CsvSource({
                "KASL_CACHEPURGE_CLOUDFLARE_ZONEID, true",
                "KASL_CACHE_PURGE_CLOUDFLARE_ZONE_ID, true",
                "KASL_CACHE_PURGE_CLOUDFLARE_ZONEID, false",
                "KASL_CACHEPURGE_CLOUDFLARE_ZONE, false"})
        @DisplayName("Spring이 설정으로 읽는 모양만 아는 이름이다(두 모양을 섞은 것은 Spring도 읽지 않는다)")
        void unknown_variableForms_agreeWithSpringBinding(String variable, boolean read) {
            // Given
            EnvironmentSettingNames names = createNames();

            // When
            boolean bound = "zone1".equals(bind(variable, "zone1").cachePurge()
                    .cloudflare()
                    .zoneId());

            // Then
            assertThat(List.of(bound, names.unknown(List.of(variable))
                    .isEmpty())).containsExactly(read, read);
        }

        @Test
        @DisplayName("목록의 번호와 이름을 사이트가 정하는 맵 아래는 받아들이고, KASL_이 아닌 이름은 보지 않는다")
        void unknown_indexedAndMapNames_areKnown() {
            // Given
            EnvironmentSettingNames names = createNames();
            names.addOpenPrefix("kasl.ai.openai");

            // When
            List<String> unknown = names.unknown(List.of("KASL_OPSALERT_RECIPIENTS_0", "KASL_OPSALERT_RECIPIENTS_X",
                    "KASL_IMAGESLOTS_STAFFPHOTO_ENABLED", "KASL_AI_OPENAI_APIKEY_ADMIN", "KASL_AI_OPENAIS_X", "HOME",
                    "KASLX_FILES_DIR", "KASL_FILES"));

            // Then
            assertThat(unknown).containsExactly("KASL_AI_OPENAIS_X", "KASL_FILES", "KASL_OPSALERT_RECIPIENTS_X");
        }

        @Test
        @DisplayName("배포 템플릿과 서버 도구가 앱에 주는 KASL_ 이름은 모두 아는 이름이다")
        void unknown_deployTemplates_isEmpty() throws IOException {
            // Given
            EnvironmentSettingNames names = createNames();
            // 회원 모듈의 이름은 그 모듈이 안다. 운영자가 필요할 때만 주석을 풀어 쓴다
            names.addOpenPrefix("kasl.member");
            Set<String> variables = new TreeSet<>();
            for (String file : APP_ENVIRONMENT_FILES) {
                Matcher matcher = ASSIGNMENT.matcher(Files.readString(SERVER.resolve(file), StandardCharsets.UTF_8));
                while (matcher.find()) {
                    variables.add(matcher.group(1));
                }
            }

            // When
            List<String> unknown = names.unknown(variables);

            // Then
            assertThat(variables).contains("KASL_FILES_DIR", "KASL_LEGAL_DEPLOYEDBACKUPKEEPDAYS",
                    "KASL_MIGRATE_ALLOWMAINTENANCE", "KASL_INSTANCEID", "KASL_SCHEDULING_ENABLED",
                    "KASL_SECURITY_LOSTMASTERKEYIDS");
            assertThat(unknown).isEmpty();
        }
    }
}
