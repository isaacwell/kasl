package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.audit.ExportPeriod;
import dev.isaacwell.kasl.audit.PersonalDataExport;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.moderation.ReportParticipants;
import dev.isaacwell.kasl.moderation.internal.ReportContacts.Contact;
import dev.isaacwell.kasl.moderation.internal.ReportContacts.ContactKind;
import dev.isaacwell.kasl.moderation.internal.ReportContacts.FormalContact;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportView;
import dev.isaacwell.kasl.moderation.internal.Reports.ReporterKind;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 불법촬영물 등 신고의 신고기록목록 내려받기 (유통방지 고시 제5조 ④: 신고서와 처리결과). 정식 신고와 간편 신고, 기관 요청, 다른 사유로 접수됐다가 처리 중에 불법촬영물등으로 확인한 신고를 "구분" 열로
 * 구분하고, 정식 신고는 서식의 칸(성명, 생년월일, 전화번호, 전자우편, 유통현황, 요청 사유)을 채운다. 처리 중에 확인한 신고는 신고인이 고른 접수 사유와 확인한 일시를 함께 적는다. 신고인 정보를 파기한
 * 신고는 그 칸에 "파기함"을 적는다.
 *
 * <p>
 * 개인정보가 든 파일이라 코어의 내려받기 규칙을 따른다: 개인정보 처리 메뉴({@code reports})의 {@code EXPORT} 권한, 재인증, 사유가 필요하고 담긴 정보주체의 참조와 사유가 감사 로그에
 * 남는다. 기간은 꼭 정하고 한 번에 1년까지다. 엑셀이 한글을 읽도록 UTF-8 BOM을 붙이고, 수식으로 읽힐 수 있는 칸은 앞에 작은따옴표를 붙인다.
 */
public class ReportRecords {

    private static final String KEY = "kasl.report.export.";

    /** 대상 글을 화면과 같은 말로: 종류 이름과 번호. */
    static final String TARGET = KEY + "target";

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final List<String> COLUMNS = List.of("type", "id", "reportedAt", "reporter", "agency",
            "agencyChannel", "name", "birthDate", "phone", "email", "location", "target", "kinds", "reason", "markedAt",
            "detail", "consent",
            "status", "autoBlocked", "reviewRequestedOn", "reviewRepliedOn", "reviewResult", "reviewReason",
            "handledAt", "handledBy",
            "handleNote", "noticeDueOn", "noticeExtendedUntil", "noticeExtensionReason", "notifiedAt");

    /** 한 번에 읽는 신고 수 */
    static final int BATCH_SIZE = 500;

    private final Reports reports;

    private final ReportContacts contacts;

    private final MessageSource messages;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    private final @Nullable ReportParticipants participants;

    /**
     * @param reports
     *            신고
     * @param contacts
     *            신고인의 연락처
     * @param messages
     *            문구 사전(관리자 언어)
     * @param jdbcClient
     *            DB 연결
     * @param transaction
     *            트랜잭션(읽기만 한다)
     * @param participants
     *            회원 모듈의 연결(신고한 회원의 정보주체 참조). 없으면 {@code null}
     */
    public ReportRecords(Reports reports, ReportContacts contacts, MessageSource messages, JdbcClient jdbcClient,
            TransactionTemplate transaction, @Nullable ReportParticipants participants) {
        this.reports = reports;
        this.contacts = contacts;
        this.messages = messages;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
        this.participants = participants;
    }

    /**
     * 불법촬영물 등 신고의 기록을 CSV로 만든다.
     *
     * @param from
     *            이 날(한국 시간)부터 접수한 신고. 꼭 있어야 한다
     * @param to
     *            이 날(한국 시간)까지 접수한 신고. 꼭 있어야 하고, 첫날부터 1년을 넘지 않는다 ({@link ExportPeriod})
     * @throws dev.isaacwell.kasl.core.InvalidInputException
     *             기간이 없거나 뒤집혔거나 1년보다 길 때
     */
    public PersonalDataExport export(@Nullable LocalDate from, @Nullable LocalDate to) {
        ExportPeriod period = ExportPeriod.of(from, to);
        Export built = transaction.execute(status -> build(period));
        if (built == null) {
            throw new IllegalStateException("신고 기록을 읽지 못했습니다");
        }
        String name = "illegal-filming-reports-" + period.from() + "-" + period.to() + ".csv";
        return new PersonalDataExport(name, new MediaType("text", "csv", StandardCharsets.UTF_8), built.content()
                .getBytes(StandardCharsets.UTF_8),
                built.subjectRefs());
    }

    private Export build(ExportPeriod period) {
        StringBuilder csv = new StringBuilder("\uFEFF");
        List<String> header = new ArrayList<>();
        for (String column : COLUMNS) {
            header.add(text(KEY + "column." + column));
        }
        line(csv, header);
        Set<String> subjects = new LinkedHashSet<>();
        long after = 0;
        while (true) {
            // 신고와 연락처를 BATCH_SIZE건씩 묶어 읽는다: 줄마다 따로 조회하지 않는다
            List<Row> rows = ids(period, after);
            if (rows.isEmpty()) {
                break;
            }
            List<Long> ids = rows.stream()
                    .map(Row::id)
                    .toList();
            Map<Long, Contact> found = contacts.findAll(ids);
            for (ReportView report : reports.findAll(ids)) {
                Optional<Contact> contact = Optional.ofNullable(found.get(report.id()))
                        .filter(each -> each.kind() == ContactKind.ILLEGAL_FILMING_FORMAL);
                subjects.add(report.subjectRef());
                line(csv, cells(report, contact));
            }
            for (Row row : rows) {
                Long memberId = row.memberId();
                if (memberId != null && participants != null) {
                    subjects.add(participants.subjectRef(memberId));
                }
            }
            after = rows.getLast()
                    .id();
            if (rows.size() < BATCH_SIZE) {
                break;
            }
        }
        return new Export(csv.toString(), List.copyOf(subjects));
    }

    /** 기간에 접수한 불법촬영물 등 신고(처리 중에 표시한 신고 포함)의 번호를 {@code after} 뒤에서부터 {@link #BATCH_SIZE}건 */
    private List<Row> ids(ExportPeriod period, long after) {
        return jdbcClient.sql("""
                SELECT id, reporter_member_id FROM kasl.report
                 WHERE illegal AND created_at >= :from AND created_at < :to AND id > :after
                 ORDER BY id
                 LIMIT :limit
                """)
                .param("from", Timestamp.from(KstTime.startOfDay(period.from())))
                .param("to", Timestamp.from(KstTime.startOfDay(period.to()
                        .plusDays(1))))
                .param("after", after)
                .param("limit", BATCH_SIZE)
                .query((result, rowNumber) -> {
                    long memberId = result.getLong(2);
                    return new Row(result.getLong(1), result.wasNull() ? null : memberId);
                })
                .list();
    }

    private List<String> cells(ReportView report, Optional<Contact> contact) {
        String type = report.illegalMarkedAt() != null
                ? "MARKED"
                : report.reporter() == ReporterKind.AGENCY
                        ? "AGENCY"
                        : report.reporter() == ReporterKind.PERSONAL
                                ? "PERSONAL"
                                : report.reporter() == ReporterKind.OPERATOR
                                        ? "OPERATOR"
                                        : report.formal() ? "FORMAL" : "SIMPLE";
        FormalContact value = contact.map(Contact::value)
                .orElse(null);
        // 정식 신고인데 연락처가 없거나 풀 수 없으면 파기한 것이다.
        String purged = report.formal() && value == null ? text(KEY + "purged") : "";
        List<String> cells = new ArrayList<>();
        cells.add(text(KEY + "type." + type));
        cells.add(Long.toString(report.id()));
        cells.add(dateTime(report.createdAt()));
        cells.add(text(KEY + "reporter." + report.reporter()
                .name()));
        cells.add(switch (orEmpty(report.agencyName())) {
            case LegalRequests.COPYRIGHT_CLAIMANT -> text(KEY + "copyright-claimant");
            case LegalRequests.ELECTION_CANDIDATE -> text(KEY + "election-candidate");
            default -> orEmpty(report.agencyName());
        });
        cells.add(report.agencyChannel() == null
                ? ""
                : text(KEY + "channel." + report.agencyChannel()
                        .name()));
        cells.add(value == null ? purged : value.name());
        cells.add(value == null
                ? purged
                : value.birthDate() == null
                        ? ""
                        : value.birthDate()
                                .toString());
        cells.add(value == null ? purged : value.phone());
        cells.add(value == null ? purged : value.email());
        cells.add(report.location() == null ? "" : report.location());
        cells.add(text(TARGET, report.targetTypeName(), Long.toString(report.targetId())));
        List<String> kinds = new ArrayList<>();
        for (IllegalFilmingKind kind : report.illegalKinds()) {
            kinds.add(text("kasl.report.illegal-kind." + kind.name()));
        }
        cells.add(String.join(" / ", kinds));
        cells.add(text("kasl.report.export.reason." + report.reason()
                .name()));
        cells.add(report.illegalMarkedAt() == null ? "" : dateTime(report.illegalMarkedAt()));
        cells.add(orEmpty(report.detail()));
        cells.add(contact.map(found -> text(KEY + "consent", dateTime(found.consentedAt()), found.consentVersion()))
                .orElse(purged));
        cells.add(text(KEY + "status." + report.status()
                .name()));
        cells.add(text(KEY + (report.autoBlocked() ? "yes" : "no")));
        Reports.ReportReview review = report.review();
        cells.add(review == null
                ? ""
                : review.requestedOn()
                        .toString());
        cells.add(review == null || review.repliedOn() == null
                ? ""
                : review.repliedOn()
                        .toString());
        cells.add(review == null
                ? ""
                : review.result() == null
                        ? text(KEY + "review.pending")
                        : text(KEY + "review."
                                + review.result()
                                        .name()));
        cells.add(review == null ? "" : orEmpty(review.reason()));
        cells.add(report.handledAt() == null ? "" : dateTime(report.handledAt()));
        cells.add(orEmpty(report.handledByName()));
        cells.add(orEmpty(report.handleNote()));
        Reports.ReportNotice notice = report.notice();
        cells.add(notice == null
                ? ""
                : notice.dueOn()
                        .toString());
        cells.add(notice == null || notice.extendedUntil() == null
                ? ""
                : notice.extendedUntil()
                        .toString());
        cells.add(notice == null ? "" : orEmpty(notice.extensionReason()));
        cells.add(notice == null || notice.notifiedAt() == null ? "" : dateTime(notice.notifiedAt()));
        return cells;
    }

    private String text(String key, Object... arguments) {
        String text = messages.getMessage(key, arguments, key, KaslLocales.ADMIN_LOCALE);
        return text == null ? key : text;
    }

    private static String dateTime(Instant instant) {
        return KstTime.toDateTime(instant)
                .format(DATE_TIME);
    }

    private static String orEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }

    static void line(StringBuilder csv, List<String> cells) {
        List<String> quoted = new ArrayList<>();
        for (String cell : cells) {
            quoted.add(quote(cell));
        }
        csv.append(String.join(",", quoted))
                .append("\r\n");
    }

    /** 칸 하나를 큰따옴표로 감싼다. 수식으로 읽힐 수 있는 칸(=, +, -, @, 탭, CR, LF로 시작)은 앞에 작은따옴표를 붙인다. */
    static String quote(String cell) {
        String safe = !cell.isEmpty() && "=+-@\t\r\n".indexOf(cell.charAt(0)) >= 0 ? "'" + cell : cell;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private record Row(long id, @Nullable Long memberId) {
    }

    private record Export(String content, List<String> subjectRefs) {
    }
}
