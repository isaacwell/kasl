package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.core.internal.SearchSql;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.forms.FormField;
import dev.isaacwell.kasl.forms.FormFieldType;
import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.forms.internal.PublicForms;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.privacy.DataSubjectCandidate;
import dev.isaacwell.kasl.privacy.DataSubjectGroups;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.privacy.DataSubjectSearch;
import dev.isaacwell.kasl.privacy.SubjectCount;
import dev.isaacwell.kasl.privacy.SubjectExistence;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 코어의 정보주체 종류 {@code form-submission}(폼 제출). 비회원은 사람이 아니라 그 사람의 기록(제출 한 건)으로 이어진다. 폼 이름표와 그 폼의 이메일 항목을 가려서 보인다. 묶음은 폼과
 * 제출 기간으로 고른다. 제출이 파기되면({@code kasl.form_submission} 행이 없으면) 연결이 정리된다.
 *
 * <p>
 * 찾는 칸은 폼마다 칸의 종류로 정한다: 개인정보로 표시한 한 줄 칸(이름 등. 띄어쓰기와 대소문자 무시), 이메일(대소문자 무시), 전화번호(숫자만 비교) 모두 전체가 같을 때만 찾는다. 결과에는 가린 이메일만
 * 보이므로 일부로 찾으면 보이지 않는 칸(이름, 주소)을 한 글자씩 알아낼 수 있다. 본문·제목·고르는 칸에서는 찾지 않는다. 폼 메뉴의 권한이 없는 요구 담당자가 문의 내용이나 가려 보인 이메일을 말을 바꿔
 * 가며 알아내지 못하게 하기 위해서다. 코드에서 없어진 폼의 제출은 번호로만 찾는다.
 */
public final class FormSubmissionSubjects implements DataSubjectSearch, DataSubjectGroups {

    /** 이름표의 메시지 키. */
    public static final String LABEL_KEY = "kasl.privacy.subjects.kind.form-submission";

    private static final String COLUMNS = "s.id, s.form_key, s.field_values::text AS field_values, s.status, "
            + "s.created_at AS date";

    private static final String SEARCH_SQL = "SELECT " + COLUMNS + """
            , s.form_key AS label
              FROM kasl.form_submission s
             WHERE s.id = :id
                OR EXISTS (
                   SELECT 1 FROM jsonb_to_recordset(CAST(:fields AS jsonb)) AS f(form text, name text, type text)
                    WHERE f.form = s.form_key
                      AND CASE f.type
                          WHEN 'TEXT' THEN lower(regexp_replace(s.field_values ->> f.name, '\\s', '', 'g'))
                               = lower(regexp_replace(:exact, '\\s', '', 'g'))
                          WHEN 'EMAIL' THEN lower(s.field_values ->> f.name) = lower(:exact)
                          WHEN 'PHONE' THEN CAST(:digits AS text) <> ''
                               AND regexp_replace(s.field_values ->> f.name, '[^0-9]', '', 'g') = :digits
                          ELSE false END)
            """;

    private final JdbcClient jdbcClient;

    private final SearchSql searchSql;

    private final PublicForms forms;

    private final MessageSource messages;

    private FormSubmissionSubjects(JdbcClient jdbcClient, PublicForms forms, MessageSource messages) {
        this.jdbcClient = jdbcClient;
        this.searchSql = new SearchSql(jdbcClient, SqlFragment.of(SEARCH_SQL),
                Set.of("form_key", "field_values", "status"));
        this.forms = forms;
        this.messages = messages;
    }

    /**
     * 종류를 만든다.
     *
     * @param jdbcClient
     *            DB
     * @param forms
     *            공개 폼
     * @param messages
     *            폼 이름표(관리자 언어)
     */
    public static DataSubjectKind kind(JdbcClient jdbcClient, PublicForms forms, MessageSource messages) {
        FormSubmissionSubjects subjects = new FormSubmissionSubjects(jdbcClient, forms, messages);
        return DataSubjectKind.of(FormSubmissionService.TARGET, LABEL_KEY, subjects, SubjectExistence.table(jdbcClient,
                "kasl.form_submission"),
                SubjectCount.records(jdbcClient, "SELECT count(*) FROM kasl.form_submission"))
                .withGroups(subjects);
    }

    @Override
    public PageResponse<DataSubjectCandidate> search(String query, PageRequestParams page) {
        return searchSql.page(Map.of("fields", Json.write(searchedFields()), "exact", query, "digits", query
                .replaceAll("[^0-9]", ""), "id", DataSubjectSearch.idOf(query)), page,
                (result,
                        row) -> candidate(result));
    }

    /** 찾는 칸: 개인정보로 표시한 한 줄 칸과 이메일·전화번호 칸. */
    private List<Map<String, String>> searchedFields() {
        return forms.all()
                .stream()
                .flatMap(form -> form.fields()
                        .stream()
                        .filter(FormSubmissionSubjects::isSearched)
                        .map(field -> Map.of("form", form.key(), "name", field.name(), "type", field.type()
                                .name())))
                .toList();
    }

    private static boolean isSearched(FormField field) {
        return switch (field.type()) {
            case EMAIL, PHONE -> true;
            case TEXT -> field.personalData();
            default -> false;
        };
    }

    @Override
    public List<DataSubjectCandidate> describe(Collection<Long> ids) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.form_submission s WHERE s.id IN (:ids) ORDER BY s.id")
                .param("ids", List.copyOf(ids))
                .query((result, row) -> candidate(result))
                .list();
    }

    @Override
    public List<GroupField> fields() {
        return List.of(GroupField.select("form", "kasl.privacy.subjects.group.form-submission.form", forms.all()
                .stream()
                .map(form -> new Option(form.key(), form.labelKey()))
                .toList()), GroupField.date("submittedFrom", "kasl.privacy.subjects.group.form-submission.from"),
                GroupField.date("submittedTo", "kasl.privacy.subjects.group.form-submission.to"));
    }

    @Override
    public List<Long> snapshot(GroupCondition condition, LocalDate asOf) {
        // 기준일이 과거이면 지금 남은 제출 가운데 그날까지 들어온 것
        LocalDate to = condition.date("submittedTo")
                .filter(day -> day.isBefore(asOf))
                .orElse(asOf);
        Optional<LocalDate> from = condition.date("submittedFrom");
        return jdbcClient.sql("""
                SELECT id FROM kasl.form_submission
                 WHERE created_at < :to
                   AND (CAST(:from AS timestamptz) IS NULL OR created_at >= CAST(:from AS timestamptz))
                   AND (CAST(:form AS text) IS NULL OR form_key = CAST(:form AS text))
                 ORDER BY id
                """)
                .param("to", Timestamp.from(KstTime.startOfDay(to.plusDays(1))))
                .param("from", from.map(day -> Timestamp.from(KstTime.startOfDay(day)))
                        .orElse(null))
                .param("form", condition.textOrNull("form"))
                .query((result, row) -> result.getLong(1))
                .list();
    }

    private DataSubjectCandidate candidate(ResultSet result) throws SQLException {
        String key = result.getString("form_key");
        Optional<PublicForm> form = forms.find(key);
        String email = form.flatMap(found -> found.fields()
                .stream()
                .filter(field -> field.type() == FormFieldType.EMAIL)
                .map(FormField::name)
                .findFirst())
                .map(name -> value(result, name))
                .orElse(null);
        return new DataSubjectCandidate(result.getLong("id"),
                form.map(found -> messages.getMessage(found.labelKey(), null,
                        found.labelKey(), KaslLocales.ADMIN_LOCALE))
                        .orElse(key),
                DataSubjectCandidate.maskEmail(email), SearchSql.date(result),
                "kasl.privacy.subjects.status.form-submission." + result.getString("status"), key);
    }

    private static @Nullable String value(ResultSet result, String name) {
        try {
            String json = result.getString("field_values");
            if (json == null) {
                return null;
            }
            Map<String, Object> values = Json.readObject(json);
            Object value = values.get(name);
            return value == null ? null : String.valueOf(value);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
