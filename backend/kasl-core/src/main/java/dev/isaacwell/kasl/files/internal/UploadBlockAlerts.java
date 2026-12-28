package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.OpsAlerts;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 업로드 차단의 운영 알림을 묶어 보낸다.
 *
 * <p>
 * 검사기의 탐지와 서버 백신이 막은 업로드는 차단 감사 기록({@code file.upload.blocked})과 같은 트랜잭션에서 {@code kasl.file_upload_block_alert}에 한 행을
 * 넣고({@link #recordScanner}, {@link #recordHost}), 예약 작업이 5분마다 {@link #sendPending()}으로 쌓인 행을 지우면서 읽어 받는 사람마다 메일 한 통(
 * {@code ops.malware-upload})으로 알린다. 깨끗한 파일까지 막는 서버 백신이나 잇단 업로드에서도 받는 사람마다 5분에 한 통을 넘지 않는다. 간격은 설정이 아니라 고정이다.
 *
 * <p>
 * 행과 메일에는 시각, 탐지한 곳, 탐지 이름(검사기)이나 원인·임시 파일 이름(서버 백신)만 둔다. 파일 이름·내용·해시·크기와 올린 사람은 넣지 않는다: 건마다의 기록은 감사 로그에 있다. 받는 사람이 없는
 * 사이트에는 행을 넣지 않는다. 보내다 실패하면 트랜잭션이 되돌려져 행이 남고 다음 실행에서 다시 보낸다(메일 서버로 보내는 재시도는 발송 대기가 한다).
 */
public class UploadBlockAlerts {

    /** 감사 로그와 이 테이블의 {@code detected_by}: 악성프로그램 검사기가 탐지했다. */
    public static final String DETECTED_BY_SCANNER = "scanner";

    /** 감사 로그와 이 테이블의 {@code detected_by}: 서버의 실시간 백신이 받은 파일을 막았다. */
    public static final String DETECTED_BY_HOST = "host-antivirus";

    /** 운영 알림의 종류. 메일 종류는 {@code ops.malware-upload}다. */
    public static final String ALERT_KIND = "malware-upload";

    /** 메일에 하나씩 적는 차단의 수(최근 것부터). 나머지는 건수만 적는다. */
    static final int LISTED = 20;

    /** 한 번에 이만큼 이상 서버 백신이 막았으면 깨끗한 파일까지 막고 있을 수 있다고 안내한다. */
    static final int HOST_MANY = 10;

    /** 시각은 서버 백신의 기록과 맞춰 볼 수 있게 초까지 한국 시간으로 적는다. */
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(KstTime.ZONE);

    private static final String SYSTEM_ACTOR = "upload-block-alert";

    private static final String MAIL = "kasl.mail.ops.malware-upload.digest.";

    private final JdbcClient jdbcClient;

    private final OpsAlerts opsAlerts;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB
     * @param opsAlerts
     *            운영 알림 메일
     * @param auditLog
     *            감사 로그(묶어 보낸 기록)
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public UploadBlockAlerts(JdbcClient jdbcClient, OpsAlerts opsAlerts, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.opsAlerts = opsAlerts;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 검사기가 탐지한 업로드를 알림 대기열에 넣는다. 차단 감사 기록과 같은 트랜잭션에서 부른다. 받는 사람이 없으면 넣지 않는다.
     *
     * @param occurredAt
     *            차단한 시각
     * @param signature
     *            탐지 이름
     */
    public void recordScanner(Instant occurredAt, String signature) {
        insert(occurredAt, DETECTED_BY_SCANNER, null, signature, null);
    }

    /**
     * 서버의 백신이 막은 업로드를 알림 대기열에 넣는다. 차단 감사 기록과 같은 트랜잭션에서 부른다. 받는 사람이 없으면 넣지 않는다.
     *
     * @param occurredAt
     *            차단한 시각
     * @param cause
     *            원인({@code removed}, {@code unreadable}, {@code modified}, {@code received-unreadable})
     * @param tempName
     *            임시 파일 이름. 웹 서버가 받아 둔 파일이면 {@code null}
     */
    public void recordHost(Instant occurredAt, String cause, @Nullable String tempName) {
        insert(occurredAt, DETECTED_BY_HOST, cause, null, tempName);
    }

    private void insert(Instant occurredAt, String detectedBy, @Nullable String cause,
            @Nullable String signature, @Nullable String tempName) {
        if (opsAlerts.recipientCount() == 0) {
            return;
        }
        jdbcClient
                .sql("""
                        INSERT INTO kasl.file_upload_block_alert (occurred_at, detected_by, cause, signature, temp_name)
                        VALUES (:occurredAt, :detectedBy, :cause, :signature, :tempName)
                        """)
                .param("occurredAt", Timestamp.from(occurredAt))
                .param("detectedBy", detectedBy)
                .param("cause", cause)
                .param("signature", signature)
                .param("tempName", tempName)
                .update();
    }

    /**
     * 쌓인 차단을 지우면서 읽어 받는 사람마다 메일 한 통으로 알리고, 보낸 것을 감사 로그({@code file.upload.blocked-alert})에 적는다. 쌓인 것이 없으면 아무것도 하지 않는다.
     * 받는 사람이 없어졌으면 지우기만 한다. 한 트랜잭션이라 도중에 실패하면 행이 남는다.
     *
     * @return 이번에 알린 차단의 수(받는 사람이 없어 지우기만 했으면 0)
     */
    public int sendPending() {
        Integer sent = transaction.execute(status -> {
            List<Block> blocks = jdbcClient.sql("""
                    DELETE FROM kasl.file_upload_block_alert
                    RETURNING id, occurred_at, detected_by, cause, signature, temp_name
                    """)
                    .query((row, rowNumber) -> new Block(row.getLong("id"), row.getTimestamp("occurred_at")
                            .toInstant(), Objects.requireNonNull(row.getString("detected_by")), row.getString("cause"),
                            row.getString("signature"), row.getString("temp_name")))
                    .list();
            if (blocks.isEmpty() || opsAlerts.recipientCount() == 0) {
                return 0;
            }
            List<Block> newestFirst = blocks.stream()
                    .sorted(Comparator.comparing(Block::occurredAt)
                            .thenComparingLong(Block::id)
                            .reversed())
                    .toList();
            int recipients = opsAlerts.send(ALERT_KIND, mail(newestFirst));
            long scanner = count(blocks, DETECTED_BY_SCANNER);
            auditLog.record(AuditEntry.builder(FileAuditAction.UPLOAD_BLOCKED_ALERT)
                    .actor(AuditActor.system(SYSTEM_ACTOR))
                    .detail("count", blocks.size())
                    .detail("scanner", scanner)
                    .detail("host", blocks.size() - scanner)
                    .detail("recipients", recipients)
                    .detail("sent_at", clock.instant()
                            .toString())
                    .build());
            return blocks.size();
        });
        return sent == null ? 0 : sent;
    }

    private static MailTemplate mail(List<Block> newestFirst) {
        Instant earliest = newestFirst.getLast()
                .occurredAt();
        Instant latest = newestFirst.getFirst()
                .occurredAt();
        long scanner = count(newestFirst, DETECTED_BY_SCANNER);
        long host = newestFirst.size() - scanner;
        MailTemplate.Builder mail = MailTemplate.builder(MAIL + "subject", String.valueOf(newestFirst.size()))
                .paragraph(MAIL + "body", String.valueOf(newestFirst.size()))
                .fact(MAIL + "period", format(earliest) + " ~ " + format(latest))
                .fact(MAIL + "scanner", String.valueOf(scanner))
                .fact(MAIL + "host", String.valueOf(host));
        for (String cause : List.of("removed", "unreadable", "modified", "received-unreadable")) {
            long byCause = newestFirst.stream()
                    .filter(block -> cause.equals(block.cause()))
                    .count();
            if (byCause > 0) {
                mail.fact(MAIL + "host." + cause, String.valueOf(byCause));
            }
        }
        mail.paragraph(MAIL + "list", String.valueOf(Math.min(LISTED, newestFirst.size())));
        for (Block block : newestFirst.subList(0, Math.min(LISTED, newestFirst.size()))) {
            if (DETECTED_BY_SCANNER.equals(block.detectedBy())) {
                mail.paragraph(MAIL + "item.scanner", format(block.occurredAt()), orDash(block.signature()));
            } else {
                mail.paragraph(MAIL + "item.host." + block.cause(), format(block.occurredAt()),
                        orDash(block.tempName()));
            }
        }
        if (newestFirst.size() > LISTED) {
            mail.paragraph(MAIL + "more", String.valueOf(newestFirst.size() - LISTED));
        }
        if (host > 0) {
            mail.paragraph(MAIL + "host-guide");
        }
        if (host >= HOST_MANY) {
            mail.paragraph(MAIL + "host-many", String.valueOf(host));
        }
        return mail.paragraph(MAIL + "audit")
                .paragraph("kasl.mail.ops.common.no-content")
                .build();
    }

    private static long count(List<Block> blocks, String detectedBy) {
        return blocks.stream()
                .filter(block -> detectedBy.equals(block.detectedBy()))
                .count();
    }

    private static String format(Instant at) {
        return TIME.format(at);
    }

    private static String orDash(@Nullable String value) {
        return value == null || value.isEmpty() ? "-" : value;
    }

    private record Block(long id, Instant occurredAt, String detectedBy, @Nullable String cause,
            @Nullable String signature, @Nullable String tempName) {
    }
}
