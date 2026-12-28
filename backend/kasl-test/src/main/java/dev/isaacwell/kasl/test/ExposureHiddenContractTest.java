package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.exposure.ExposureSource;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 개인정보 노출 점검에서 숨긴 글의 자리에 숨긴 사실만 남기는지 보는 계약 테스트({@code docs/recipes/modules.md}). 이용자가 쓴 글을 운영자가 스스로 가렸으면 가린 사실을 그 자리에
 * 알려야 하고(정보통신망법 제44조의3 ②, 제44조의2 ② 후단), 그 자리에 제목·내용·글쓴이가 남으면 가린 뜻이 없다. 점검에 글을 내주는 종류({@code ExposureSource})마다 기능 테스트가
 * 상속해, 글을 만드는 방법과 다른 사람이 읽는 실제 API 경로를 알려 준다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class ClubPostExposureHiddenTest extends ExposureHiddenContractTest {
 *     // targetType(), write(), readByOthers(id), placeMark()
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것(알린 경로마다): 숨긴 뒤에도 200이고, 숨긴 사실의 표시가 있고, 제목·내용·글쓴이가 없음. 숨김을 해제하면 내용이 돌아오고 표시가 없음. 운영자만 쓰는 종류처럼 자리를 남길 의무가 없으면
 * {@link #noPlaceReason()}으로 이유를 밝히고, 그때는 내용이 새지 않는지만 본다. 매번 빈 DB에서 시작하고 로그인을 우회하지 않는다.
 *
 * <p>
 * 한계: 기계가 잡는 것은 여기에 알린 경로뿐이다. 글을 내보내는 경로를 더하면(검색, 최근 글 등) 그 경로도 여기에 알린다.
 */
public abstract class ExposureHiddenContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private List<ExposureSource> sources;

    @Autowired
    private PlatformTransactionManager transactionManager;

    /**
     * 다른 사람에게 보이는 상태로 쓴 글.
     *
     * @param id
     *            글의 id
     * @param hiddenTexts
     *            숨긴 뒤 다른 사람에게 보이면 안 되는 글자: 제목, 본문의 글자, 글쓴이의 이름. 응답의 다른 곳에 우연히 나오지 않을 글자로 쓴다
     */
    public record Written(long id, List<String> hiddenTexts) {

        /** 목록을 바뀌지 않게 복사한다. */
        public Written {
            hiddenTexts = List.copyOf(hiddenTexts);
        }
    }

    /** 점검에 글을 내주는 종류({@code ExposureSource.type()}). */
    protected abstract String targetType();

    /** 이 기능의 실제 API로 글을 쓴다. */
    protected abstract Written write();

    /**
     * 글쓴이가 아닌 사람이 그 글을 읽는 모든 경로의 응답: 경로 이름(실패 메시지에 나온다) → 응답. 상세와 목록을 함께 넣는다.
     */
    protected abstract Map<String, MockHttpServletResponse> readByOthers(long id);

    /** 숨긴 사실을 알리는 표시: 숨긴 글의 응답에만 있는 글자(예: {@code "measure":"HIDDEN"}). */
    protected abstract String placeMark();

    /**
     * 숨긴 글의 자리를 남기지 않는 이유(예: "운영자만 쓰는 글이라 이용자의 글을 가리는 것이 아니다"). 회원이나 방문자가 쓰는 종류는 고치지 않는다: {@code null}이면 자리를 남겨야 한다.
     */
    protected @Nullable String noPlaceReason() {
        return null;
    }

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        // 회원 가입과 비회원의 글은 처리방침을 시행한 뒤에 받는다
        admins.enforceRequiredDocuments();
    }

    @Test
    @DisplayName("개인정보 노출로 숨긴 글의 자리에는 숨긴 사실만 남고 제목, 내용, 글쓴이가 보이지 않는다")
    void hide_readByOthers_leavesOnlyPlace() {
        // Given
        Written written = write();
        assertReadable(written);

        // When
        inTransaction(() -> source().hide(written.id()));

        // Then
        readByOthers(written.id()).forEach((path, response) -> {
            String body = bodyOf(response);
            for (String text : written.hiddenTexts()) {
                assertThat(body.contains(text)).as("%s: 숨긴 글의 \"%s\"가 다른 사람에게 보이는지", path, text)
                        .isFalse();
            }
            if (noPlaceReason() == null) {
                assertThat(response.getStatus()).as("%s: 숨긴 글의 상태 코드. 없는 글(404)이라고 하지 않고 숨긴 사실을 알리세요", path)
                        .isEqualTo(200);
                assertThat(body).as("%s: 숨긴 사실의 표시", path)
                        .contains(placeMark());
            }
        });
    }

    @Test
    @DisplayName("숨김을 해제하면 다른 사람에게 내용이 다시 보이고 숨긴 사실의 표시가 사라진다")
    void unhide_readByOthers_showsContentAgain() {
        // Given
        Written written = write();

        // When
        inTransaction(() -> {
            String before = source().hide(written.id());
            source().unhide(written.id(), before);
        });

        // Then
        assertReadable(written);
    }

    /** 숨기지 않은 글은 알린 경로에서 읽힌다: 숨긴 뒤에 글자가 없는 것이 처음부터 없어서가 아니다. */
    private void assertReadable(Written written) {
        Map<String, MockHttpServletResponse> responses = readByOthers(written.id());
        assertThat(responses).as("다른 사람이 글을 읽는 경로")
                .isNotEmpty();
        assertThat(written.hiddenTexts()).as("숨긴 뒤 보이면 안 되는 글자")
                .isNotEmpty();
        StringBuilder all = new StringBuilder();
        responses.forEach((path, response) -> {
            String body = bodyOf(response);
            assertThat(response.getStatus()).as("%s: 숨기지 않은 글의 상태 코드", path)
                    .isEqualTo(200);
            assertThat(written.hiddenTexts()
                    .stream()
                    .anyMatch(body::contains)).as("%s: 숨기지 않은 글이 보이는지", path)
                    .isTrue();
            assertThat(body).as("%s: 숨기지 않은 글에 숨긴 사실의 표시가 없는지", path)
                    .doesNotContain(placeMark());
            all.append(body);
        });
        assertThat(all.toString()).as("숨기지 않은 글의 제목, 내용, 글쓴이")
                .contains(written.hiddenTexts());
    }

    private void inTransaction(Runnable work) {
        // 코어는 노출 점검의 처리와 같은 트랜잭션에서 부른다
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> work.run());
    }

    private ExposureSource source() {
        return sources.stream()
                .filter(source -> source.type()
                        .equals(targetType()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("개인정보 노출 점검에 등록되지 않은 종류입니다: " + targetType()));
    }

    private static String bodyOf(MockHttpServletResponse response) {
        return new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
    }
}
