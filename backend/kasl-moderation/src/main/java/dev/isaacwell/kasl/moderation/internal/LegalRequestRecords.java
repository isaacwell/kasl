package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.audit.ExportPeriod;
import dev.isaacwell.kasl.audit.PersonalDataExport;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.EventView;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.LegalRequestView;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.TargetView;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 기관 등의 요청과 저작권 게시중단의 처리 기록 내려받기. 근거(공직선거법, 정보통신망법, 시정요구, 개인정보 보호법, 저작권법의 각 조항)를 "근거" 열로 구분한다.
 *
 * <p>
 * 요청한 곳, 문서번호, 받은 날, 대상 글의 위치, 조치와 통보의 날, 이의신청과 결과를 한 줄에 담는다. 권리주장자·재개 요청자의 연락처와 받은 서류는 넣지 않는다(연락처는 화면에서 재인증으로 본다). 담당자
 * 이름과 요청한 곳(후보자 등)이 들어가므로 신고 기록 내려받기와 같은 규칙을 따른다: {@code EXPORT} 권한, 재인증, 사유, 기간(1년까지), UTF-8 BOM, 수식 막기.
 */
public class LegalRequestRecords {

    private static final String KEY = "kasl.legal-request.export.";

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final List<String> COLUMNS = List.of("id", "intakeNo", "basis", "measure", "requester", "documentNo",
            "receivedOn", "dueOn", "createdAt", "createdBy", "targets", "comply", "notifyAuthor", "status",
            "closedAt", "resultReportedOn", "events");

    private final LegalRequests requests;

    private final MessageSource messages;

    private final TypeNames typeNames;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    /**
     * @param requests
     *            기관 등의 요청
     * @param messages
     *            문구 사전(관리자 언어)
     * @param typeNames
     *            대상 글의 종류 이름(주소가 없는 글)
     * @param jdbcClient
     *            DB 연결
     * @param transaction
     *            트랜잭션(읽기만 한다)
     */
    public LegalRequestRecords(LegalRequests requests, MessageSource messages, TypeNames typeNames,
            JdbcClient jdbcClient, TransactionTemplate transaction) {
        this.requests = requests;
        this.messages = messages;
        this.typeNames = typeNames;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
    }

    /**
     * 받은 날이 기간 안인 요청을 CSV로 만든다.
     *
     * @param from
     *            이 날부터 받은 요청. 꼭 있어야 한다
     * @param to
     *            이 날까지 받은 요청. 꼭 있어야 하고 첫날부터 1년을 넘지 않는다 ({@link ExportPeriod})
     * @throws dev.isaacwell.kasl.core.InvalidInputException
     *             기간이 없거나 뒤집혔거나 1년보다 길 때
     */
    public PersonalDataExport export(@Nullable LocalDate from, @Nullable LocalDate to) {
        ExportPeriod period = ExportPeriod.of(from, to);
        StringBuilder csv = new StringBuilder("\uFEFF");
        List<String> subjects = new ArrayList<>();
        transaction.executeWithoutResult(status -> {
            List<String> header = new ArrayList<>();
            for (String column : COLUMNS) {
                header.add(text(KEY + "column." + column));
            }
            ReportRecords.line(csv, header);
            List<Long> ids = jdbcClient.sql("""
                    SELECT id FROM kasl.legal_request WHERE received_on BETWEEN :from AND :to ORDER BY received_on, id
                    """)
                    .param("from", Date.valueOf(period.from()))
                    .param("to", Date.valueOf(period.to()))
                    .query((result, rowNumber) -> result.getLong(1))
                    .list();
            for (long id : ids) {
                LegalRequestView view = requests.get(id);
                subjects.add(view.subjectRef());
                ReportRecords.line(csv, cells(view));
            }
        });
        String name = "legal-requests-" + period.from() + "-" + period.to() + ".csv";
        return new PersonalDataExport(name, new MediaType("text", "csv", StandardCharsets.UTF_8), csv.toString()
                .getBytes(StandardCharsets.UTF_8), List.copyOf(subjects));
    }

    private List<String> cells(LegalRequestView view) {
        List<String> cells = new ArrayList<>();
        cells.add(Long.toString(view.id()));
        cells.add(Long.toString(view.intakeNo()));
        cells.add(text(KEY + "basis." + view.basis()
                .name()));
        cells.add(text(KEY + "measure." + view.measure()
                .name()));
        cells.add(switch (view.basis()) {
            case COPYRIGHT_TAKEDOWN -> text(KEY + "claimant");
            case CANDIDATE -> text(KEY + "candidate");
            default -> view.requester();
        });
        cells.add(orEmpty(view.documentNo()));
        cells.add(view.receivedOn()
                .toString());
        cells.add(view.dueOn() == null
                ? ""
                : view.dueOn()
                        .toString());
        cells.add(dateTime(view.createdAt()));
        cells.add(view.createdByName());
        List<String> targets = new ArrayList<>();
        for (TargetView target : view.targets()) {
            targets.add(target.location() == null
                    ? messages.getMessage(ReportRecords.TARGET, new Object[]{typeNames.name(target.targetType()),
                            Long.toString(target.targetId())}, KaslLocales.ADMIN_LOCALE)
                    : target.location());
        }
        cells.add(String.join(" / ", targets));
        cells.add(yesNo(view.comply()));
        cells.add(yesNo(view.notifyAuthor()));
        cells.add(text(KEY + "status." + view.status()
                .name()));
        cells.add(view.closedAt() == null ? "" : dateTime(view.closedAt()));
        cells.add(view.resultReportedOn() == null
                ? ""
                : view.resultReportedOn()
                        .toString());
        List<String> events = new ArrayList<>();
        for (EventView event : view.events()) {
            events.add(event.occurredOn() + " " + text(KEY + "event." + event.kind()
                    .name()));
        }
        cells.add(String.join(" / ", events));
        return cells;
    }

    private String yesNo(@Nullable Boolean value) {
        return value == null ? "" : text(KEY + (value ? "yes" : "no"));
    }

    private String text(String key) {
        String text = messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE);
        return text == null ? key : text;
    }

    private static String dateTime(Instant instant) {
        return KstTime.toDateTime(instant)
                .format(DATE_TIME);
    }

    private static String orEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }
}
