package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 파일 영역 테스트가 DB를 직접 들여다볼 때 쓰는 조회. superuser 연결을 쓴다.
 */
final class FileTestSupport {

    private FileTestSupport() {
    }

    static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    static void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    static int auditCount(FileAuditAction action) {
        return db().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action.code())
                .query(Integer.class)
                .single();
    }

    /** 그 작업 종류의 감사 기록에서 detail의 한 값을 시간순으로. */
    static List<@Nullable String> auditDetails(FileAuditAction action, String detailKey) {
        return db().sql("SELECT detail->>:key FROM kasl_audit.audit_log WHERE action = :action ORDER BY id")
                .param("key", detailKey)
                .param("action", action.code())
                .query(String.class)
                .list();
    }

    static int fileCount() {
        return db().sql("SELECT count(*) FROM kasl.file")
                .query(Integer.class)
                .single();
    }

    static int purgeJobCount() {
        return db().sql("SELECT count(*) FROM kasl.file_purge_job")
                .query(Integer.class)
                .single();
    }

    /** 삭제·퍼지 대기열에 남은 할 일의 시도 횟수를 id 순으로. */
    static List<Integer> purgeJobs() {
        return db().sql("SELECT attempts FROM kasl.file_purge_job ORDER BY id")
                .query((result, rowNumber) -> result.getInt(1))
                .list();
    }

    /** 그 종류의 발송 대기 메일 수. */
    static int outboxCount(String kind) {
        return db().sql("SELECT count(*) FROM kasl.mail_outbox WHERE kind = :kind")
                .param("kind", kind)
                .query(Integer.class)
                .single();
    }

    /** 그 종류의 발송 대기 메일 본문(일반 텍스트)을 넣은 순서로. */
    static List<String> outboxBodies(String kind) {
        return db().sql("SELECT body FROM kasl.mail_outbox WHERE kind = :kind ORDER BY id")
                .param("kind", kind)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }
}
