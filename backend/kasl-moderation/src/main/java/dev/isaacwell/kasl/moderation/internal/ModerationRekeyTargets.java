package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.security.SealedColumn;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 마스터 키를 변경할 때 다시 잠글 신고 모듈의 자료: 신고인의 연락처와 기관 요청의 권리주장자·재개 요청자 연락처.
 */
public final class ModerationRekeyTargets {

    /** 연락처를 잠그는 키의 용도. */
    static final String SEAL_PURPOSE = "kasl.report.seal";

    /** 신고인의 연락처를 두는 열. */
    static final String REPORT_CONTACT_COLUMN = "kasl.report_contact.sealed";

    /** 기관 요청의 연락처를 두는 열. */
    static final String LEGAL_REQUEST_CONTACT_COLUMN = "kasl.legal_request_contact.sealed";

    private ModerationRekeyTargets() {
    }

    /**
     * 연락처를 잠그는 것. {@link ReportContacts}와 {@link LegalRequests}가 같은 용도를 쓴다.
     */
    public static Sealer sealer(ServerKeys keys) {
        return new Sealer(keys, SEAL_PURPOSE, REPORT_CONTACT_COLUMN, LEGAL_REQUEST_CONTACT_COLUMN);
    }

    /**
     * 다시 잠글 대상을 만든다.
     *
     * @param sealer
     *            연락처를 잠그는 것({@link #sealer})
     */
    public static List<RekeyTarget> of(Sealer sealer, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager) {
        return List.of(
                SealedColumn.of(sealer, "kasl.report.rekey.report-contact")
                        .column("kasl.report_contact", "sealed")
                        .key("report_id")
                        .context(row -> ReportContacts.context(number(row, "report_id")))
                        .build(jdbcClient, transactionManager),
                SealedColumn.of(sealer, "kasl.report.rekey.legal-request-contact")
                        .column("kasl.legal_request_contact", "sealed")
                        .key("request_id", "kind")
                        .context(row -> LegalRequests.contactContext(number(row, "request_id"),
                                LegalRequests.ContactKind.valueOf(String.valueOf(row.get("kind")))))
                        .build(jdbcClient, transactionManager));
    }

    private static long number(Map<String, Object> row, String column) {
        return Long.parseLong(String.valueOf(row.get(column)));
    }
}
