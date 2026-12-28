package dev.isaacwell.kasl.access;

import dev.isaacwell.kasl.access.internal.AccessAuditAction;
import dev.isaacwell.kasl.access.internal.AccessSettings;
import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * IP 접근 제어 테스트가 함께 쓰는 준비와 뒷정리. DB는 superuser 연결로 읽는다.
 */
final class AccessTestSupport {

    /** 테스트에서 국내로 보는 목록(문서용 대역). */
    static final String KR_LIST = """
            # 국내(KR) IP 대역. 시험용
            198.51.100.0/24
            2001:db8:aaaa::/48
            """;

    private AccessTestSupport() {
    }

    static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /**
     * DB를 비우고 규칙 캐시, "국내만" 설정, 국내 IP 목록을 처음 상태로 돌린다. 이 영역의 상태는 메모리에도 있어서(규칙 캐시, 읽은 목록) 다른 테스트에 남지 않게 테스트 앞뒤에서 부른다.
     */
    static void cleanUp(IpAccess ipAccess, KrIpRanges krIpRanges, Settings settings) {
        // 설정 저장소의 캐시가 함께 비워지게 저장소를 거쳐 되돌린 뒤 표를 비운다.
        settings.reset(AccessSettings.ADMIN_DOMESTIC_ONLY, null, SettingChange.because("테스트 정리"));
        KaslPostgres.shared()
                .database()
                .truncateAll();
        try {
            Files.deleteIfExists(krListFile(krIpRanges));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        krIpRanges.clear();
        ipAccess.refresh();
    }

    /** 국내 IP 목록 파일을 쓰고 앱이 바로 읽게 한다. */
    static void createKrList(KrIpRanges krIpRanges, String content) {
        Path file = krListFile(krIpRanges);
        try {
            Files.createDirectories(Objects.requireNonNull(file.getParent()));
            Files.writeString(file, content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        krIpRanges.clear();
        krIpRanges.refresh();
    }

    static Path krListFile(KrIpRanges krIpRanges) {
        return Objects.requireNonNull(krIpRanges.file(), "테스트 설정에 국내 IP 목록 파일의 경로가 없습니다");
    }

    static int auditCount(AccessAuditAction action) {
        return db().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action.code())
                .query(Integer.class)
                .single();
    }

    static List<@Nullable String> auditDetails(AccessAuditAction action, String key) {
        return db().sql("SELECT detail->>:key FROM kasl_audit.audit_log WHERE action = :action ORDER BY id")
                .param("key", key)
                .param("action", action.code())
                .query(String.class)
                .list();
    }

    static List<@Nullable String> ruleRanges(IpRuleKind kind) {
        return db().sql("SELECT cidr FROM kasl.ip_access_rule WHERE kind = :kind ORDER BY id")
                .param("kind", kind.name())
                .query(String.class)
                .list();
    }
}
