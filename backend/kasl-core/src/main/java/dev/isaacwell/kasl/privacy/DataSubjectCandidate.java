package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.internal.SearchSql;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 정보주체 찾기의 결과 하나. 찾는 사람이 대상을 알아보고 고르는 데 필요한 것만 담는다. 이메일은 {@link #maskEmail(String)}으로 가린 값만 넣는다.
 *
 * @param id
 *            그 종류의 기록 id(회원 번호, 폼 제출 번호 등)
 * @param label
 *            알아볼 이름(닉네임, 폼 이름 등)
 * @param secondary
 *            가린 이메일 같은 보조 정보. 없으면 {@code null}
 * @param date
 *            가입·제출·작성한 날(한국 날짜). 없으면 {@code null}
 * @param statusKey
 *            상태의 메시지 키(회원의 "활성" 등). 없으면 {@code null}. 화면에는 관리자 언어의 글로 바뀌어 나간다
 * @param parent
 *            기록이 속한 묶음의 키(폼 제출이면 폼의 키). 관리 화면이 그 기록의 상세 주소({@code /forms/<폼>/<번호>})를 만들 때 쓴다. 없으면 {@code null}
 */
public record DataSubjectCandidate(long id, String label, @Nullable String secondary, @Nullable LocalDate date,
        @Nullable String statusKey, @Nullable String parent) {

    /**
     * 묶음이 없는 기록.
     */
    public DataSubjectCandidate(long id, String label, @Nullable String secondary, @Nullable LocalDate date,
            @Nullable String statusKey) {
        this(id, label, secondary, date, statusKey, null);
    }

    /**
     * 이메일을 가린다: 앞 두 글자({@code @} 앞이 세 글자 이하면 한 글자)만 남기고 {@code ***}로 바꾼다({@code ab***@example.com}). {@code @} 앞이 짧으면 두
     * 글자만 보여도 주소를 거의 다 알 수 있어 덜 보인다. {@code @}가 없으면 주소가 아니므로 {@code ***}만 준다.
     */
    public static @Nullable String maskEmail(@Nullable String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        int at = email.indexOf('@');
        if (at < 0) {
            return "***";
        }
        String local = email.substring(0, at);
        int length = local.codePointCount(0, local.length());
        int shown = Math.min(length, length <= 3 ? 1 : 2);
        return local.substring(0, local.offsetByCodePoints(0, shown)) + "***" + email.substring(at);
    }

    /**
     * SQL 결과 한 행을 읽는다({@link DataSubjectSearch#sql}의 열: {@code id}, {@code label}, {@code secondary}, {@code email}(가려서
     * {@code secondary}로), {@code date}, {@code status}. {@code id}와 {@code label} 말고는 없어도 된다).
     */
    public static DataSubjectCandidate read(ResultSet result) throws SQLException {
        String label = result.getString("label");
        String secondary = SearchSql.text(result, "secondary");
        if (secondary == null) {
            secondary = DataSubjectCandidate.maskEmail(SearchSql.text(result, "email"));
        }
        return new DataSubjectCandidate(result.getLong("id"), label == null ? "" : label, secondary, SearchSql
                .date(result), SearchSql.text(result, "status"));
    }
}
