package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.privacy.DataSubjectCandidate;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 정보주체의 종류({@code DataSubjectKind})가 기록을 맞게 찾고, 세고, 파기를 알리는지 보는 계약 테스트({@code docs/recipes/README.md} "정보주체의 종류로
 * 등록하기"). 앱은 시작할 때 SQL이 도는지만 본다. 조건이 틀린 것은 실제 기록이 있어야 드러난다: 파기 확인이 틀리면 밤 작업이 제공 기록과 정보주체 요구에 이어진 연결을 지우고 되돌릴 수 없으며, 세기가
 * 틀리면 개인정보를 보관하는 사람의 수를 적게 센다. 종류마다 기능 테스트가 상속해 기록을 만들고 파기하는 실제 방법을 알려 준다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class CounselDataSubjectKindTest extends DataSubjectKindContractTest {
 *     // kindType(), create(), erase(id)
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것:
 * <ol>
 * <li>알려 준 말과 번호로 그 기록을 찾는다. 다시 보이기도 같은 기록을 돌려준다.
 * <li>가린 값과 보이지 않는 값은 결과에 없고, 그 값의 일부로는 찾지 못한다(말을 바꿔 가며 알아낼 수 없다).
 * <li>남아 있는 기록을 파기됐다고 하지 않고, 없는 번호는 파기됐다고 한다.
 * <li>기록을 만들면 수가 하나 늘어난다.
 * <li>파기하면 파기됐다고 알리고, 찾기와 다시 보이기에서 빠지고, 수가 줄어든다.
 * </ol>
 * 매번 빈 DB에서 시작하고 로그인을 우회하지 않는다.
 */
public abstract class DataSubjectKindContractTest {

    private static final PageRequestParams PAGE = new PageRequestParams(1, 100);

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private List<DataSubjectKind> kinds;

    /**
     * 만든 기록 하나.
     *
     * @param id
     *            기록의 id
     * @param foundBy
     *            관리자가 이 기록을 찾을 수 있어야 하는 말: 이름의 일부, 이메일 전체처럼
     * @param hidden
     *            결과에 그대로 보이면 안 되는 값: 이메일, 전화번호, 상담 내용처럼 가리거나 싣지 않는 값(3자 이상). 없으면 빈 목록
     */
    public record Created(long id, List<String> foundBy, List<String> hidden) {

        /** 목록을 바뀌지 않게 복사한다. */
        public Created {
            foundBy = List.copyOf(foundBy);
            hidden = List.copyOf(hidden);
        }
    }

    /** 종류의 이름({@code DataSubjectKind.type()}). */
    protected abstract String kindType();

    /** 이 기능의 실제 API로 기록을 하나 만든다. */
    protected abstract Created create();

    /** 그 기록의 개인정보를 이 기능의 실제 방법(본인 삭제, 관리자의 파기, 보관 기간이 지난 뒤의 작업)으로 파기한다. */
    protected abstract void erase(long id);

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        // 회원 가입과 공개 폼, 비회원의 글은 처리방침을 시행한 뒤에 받는다
        admins.enforceRequiredDocuments();
    }

    @Test
    @DisplayName("알려 준 말과 번호로 기록을 찾고, 다시 보이기도 같은 기록을 돌려준다")
    void search_knownWords_findsRecord() {
        // Given
        Created created = create();
        assertThat(created.foundBy()).as("기록을 찾을 수 있어야 하는 말")
                .isNotEmpty();

        // When
        List<DataSubjectCandidate> described = kind().search()
                .describe(List.of(created.id()));

        // Then
        assertThat(described).as("다시 보이기의 결과")
                .extracting(DataSubjectCandidate::id)
                .containsExactly(created.id());
        for (String word : created.foundBy()) {
            assertThat(find(word)).as("\"%s\"(으)로 찾은 기록", word)
                    .containsAll(described);
        }
        assertThat(find(String.valueOf(created.id()))).as("번호로 찾은 기록")
                .containsAll(described);
    }

    @Test
    @DisplayName("가린 값과 보이지 않는 값은 결과에 없고, 그 값의 일부로는 찾지 못한다")
    void search_partOfHiddenValue_findsNothing() {
        // Given
        Created created = create();
        String shown = kind().search()
                .describe(List.of(created.id()))
                .toString();

        // When, Then
        for (String value : created.hidden()) {
            assertThat(value.length()).as("일부로 찾아 볼 값의 길이: %s", value)
                    .isGreaterThanOrEqualTo(3);
            assertThat(shown).as("찾은 결과에 보이는 글. 이메일은 email 열로 읽어야 가려집니다")
                    .doesNotContain(value);
            for (String part : List.of(value.substring(0, value.length() - 1), value.substring(1))) {
                assertThat(find(part)).as("가린 값의 일부 \"%s\"(으)로 찾은 기록. :exact로 전체가 같을 때만 찾으세요", part)
                        .extracting(DataSubjectCandidate::id)
                        .doesNotContain(created.id());
            }
        }
    }

    @Test
    @DisplayName("남아 있는 기록을 파기됐다고 하지 않고, 없는 번호는 파기됐다고 한다")
    void existence_storedRecord_isNotMissing() {
        // Given
        long id = create().id();
        long unknown = id + 1_000_000;

        // When, Then
        assertThat(kind().existence()
                .missing(List.of(id, unknown))).as("파기됐다고 답한 번호")
                .containsExactly(unknown);
    }

    @Test
    @DisplayName("기록을 만들면 지금 보관하는 수가 하나 늘어난다")
    void count_newRecord_increasesByOne() {
        // Given
        long before = kind().count()
                .current();

        // When
        create();

        // Then
        assertThat(kind().count()
                .current()).as("지금 보관하는 수")
                .isEqualTo(before + 1);
    }

    @Test
    @DisplayName("파기하면 파기됐다고 알리고, 찾기와 다시 보이기와 수에서 빠진다")
    void erase_record_disappearsEverywhere() {
        // Given
        long before = kind().count()
                .current();
        Created created = create();

        // When
        erase(created.id());

        // Then
        assertThat(kind().existence()
                .missing(List.of(created.id()))).as("파기됐다고 답한 번호")
                .containsExactly(created.id());
        assertThat(kind().search()
                .describe(List.of(created.id()))).as("파기한 기록의 다시 보이기")
                .isEmpty();
        for (String word : created.foundBy()) {
            assertThat(find(word)).as("파기한 뒤 \"%s\"(으)로 찾은 기록", word)
                    .extracting(DataSubjectCandidate::id)
                    .doesNotContain(created.id());
        }
        assertThat(find(String.valueOf(created.id()))).as("파기한 뒤 번호로 찾은 기록")
                .extracting(DataSubjectCandidate::id)
                .doesNotContain(created.id());
        assertThat(kind().count()
                .current()).as("파기한 뒤 지금 보관하는 수")
                .isEqualTo(before);
    }

    private List<DataSubjectCandidate> find(String word) {
        return kind().search()
                .search(word, PAGE)
                .items();
    }

    private DataSubjectKind kind() {
        return kinds.stream()
                .filter(kind -> kind.type()
                        .equals(kindType()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("등록되지 않은 정보주체의 종류입니다: " + kindType()));
    }
}
