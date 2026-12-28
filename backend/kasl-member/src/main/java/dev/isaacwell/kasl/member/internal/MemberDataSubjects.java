package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.privacy.DataSubjectGroups;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.privacy.DataSubjectSearch;
import dev.isaacwell.kasl.privacy.SubjectCount;
import dev.isaacwell.kasl.privacy.SubjectExistence;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원 모듈의 정보주체 종류 {@code member}. 닉네임의 일부나 이메일 전체(숫자만이면 번호)로 찾고 이메일은 가려서 보인다. 이메일을 일부로 찾지 않는 것은 가린 부분을 말을 바꿔 가며 알아내지 못하게
 * 하기 위해서다. 묶음 조건은 상태, 가입일 기간, 기준일에 동의 상태였던 동의 항목이다. 탈퇴해 회원 행이 지워지면 연결이 정리된다(보류 중 탈퇴도 보통의 탈퇴다).
 *
 * <p>
 * 기준일이 과거이면 지금 남은 회원 가운데 그날까지 가입한 회원이다. 상태 조건은 지금 상태로 본다(그날의 상태는 다시 만들 수 없다).
 */
public final class MemberDataSubjects implements DataSubjectGroups {

    /** 이름표의 메시지 키. */
    public static final String LABEL_KEY = "kasl.member.data-subject.kind";

    private static final List<String> STATUSES = List.of("APPROVAL_PENDING", "ACTIVE", "SUSPENDED",
            "GUARDIAN_REQUIRED");

    private static final String COLUMNS = "id, nickname AS label, email, created_at AS date, "
            + "'kasl.member.data-subject.status.' || status AS status";

    private final JdbcClient jdbcClient;

    private final DataSubjectSearch search;

    private final MemberConsents consents;

    private MemberDataSubjects(JdbcClient jdbcClient, MemberConsents consents) {
        this.jdbcClient = jdbcClient;
        this.search = DataSubjectSearch.sql(jdbcClient, "SELECT " + COLUMNS + """
                 FROM kasl.member
                 WHERE nickname ILIKE :pattern ESCAPE '\\' OR lower(email) = lower(:exact) OR id = :id
                """, "SELECT " + COLUMNS + " FROM kasl.member WHERE id IN (:ids) ORDER BY id");
        this.consents = consents;
    }

    /**
     * 종류를 만든다.
     *
     * @param jdbcClient
     *            DB
     * @param consents
     *            동의 항목(묶음 조건)
     */
    public static DataSubjectKind kind(JdbcClient jdbcClient, MemberConsents consents) {
        MemberDataSubjects subjects = new MemberDataSubjects(jdbcClient, consents);
        return DataSubjectKind
                .of(MemberFeature.MEMBER_TYPE, LABEL_KEY, subjects.search, SubjectExistence.table(jdbcClient,
                        "kasl.member"), SubjectCount.people(jdbcClient, "SELECT count(*) FROM kasl.member"))
                .withGroups(subjects);
    }

    @Override
    public List<GroupField> fields() {
        List<Option> statuses = STATUSES.stream()
                .map(status -> new Option(status, "kasl.member.data-subject.status." + status))
                .toList();
        List<Option> items = new ArrayList<>();
        // 동의 항목의 이름표는 지금 버전의 글이다(메시지 키가 아니라 글을 그대로 보인다)
        consents.options(KaslLocales.ADMIN_LOCALE)
                .forEach(option -> items.add(new Option(option.item(), option.label())));
        List<GroupField> fields = new ArrayList<>(List.of(GroupField.select("status",
                "kasl.member.data-subject.group.status", statuses),
                GroupField.date("joinedFrom",
                        "kasl.member.data-subject.group.joined-from"),
                GroupField.date("joinedTo", "kasl.member.data-subject.group.joined-to")));
        if (!items.isEmpty()) {
            fields.add(GroupField.select("consent", "kasl.member.data-subject.group.consent", items));
        }
        return fields;
    }

    @Override
    public List<Long> snapshot(GroupCondition condition, LocalDate asOf) {
        LocalDate to = condition.date("joinedTo")
                .filter(day -> day.isBefore(asOf))
                .orElse(asOf);
        Optional<LocalDate> from = condition.date("joinedFrom");
        Timestamp endOfAsOf = Timestamp.from(KstTime.startOfDay(asOf.plusDays(1)));
        return jdbcClient.sql("""
                SELECT m.id FROM kasl.member m
                 WHERE m.created_at < :to
                   AND (CAST(:from AS timestamptz) IS NULL OR m.created_at >= CAST(:from AS timestamptz))
                   AND (CAST(:status AS text) IS NULL OR m.status = CAST(:status AS text))
                   AND (CAST(:consent AS text) IS NULL OR EXISTS (
                        SELECT 1 FROM kasl.member_consent c
                         WHERE c.member_id = m.id AND c.item = CAST(:consent AS text) AND c.agreed_at < :asOfEnd
                           AND (c.withdrawn_at IS NULL OR c.withdrawn_at >= :asOfEnd)))
                 ORDER BY m.id
                """)
                .param("to", Timestamp.from(KstTime.startOfDay(to.plusDays(1))))
                .param("from", from.map(day -> Timestamp.from(KstTime.startOfDay(day)))
                        .orElse(null))
                .param("status", condition.textOrNull("status"))
                .param("consent", condition.textOrNull("consent"))
                .param("asOfEnd", endOfAsOf)
                .query((result, row) -> result.getLong(1))
                .list();
    }
}
