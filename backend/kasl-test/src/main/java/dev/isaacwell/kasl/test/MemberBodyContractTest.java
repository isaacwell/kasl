package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.html.HtmlSanitizer;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 회원이 편집기로 쓰는 본문의 "정화한 것만 저장하고 내보낸다" 계약 테스트({@code docs/recipes/member-writing.md}). 파일 소유자 종류에
 * {@code withMemberBody()}를 붙인 기능마다 상속해, 회원이 글을 쓰고 읽는 실제 API를 알려 준다.
 *
 * <p>
 * 검사하는 것: 스크립트가 든 본문이 정화돼 저장됨, DB에 들어 있는 위험한 본문도 내보낼 때 정화됨, 이 회원이 올리지 않은 이미지와 허용하지 않는 출처의 동영상을 거부함, 바깥 링크의 {@code rel},
 * 본문의 개인정보 노출 경고, 정화 규칙 버전의 기록, 남의 글을 고치지 못함, 글을 쓰기 시작한 회원이 아니면 저장하지 않음, 회원마다의 쓰기 횟수 한도. 로그인을 우회하지 않는다.
 */
public abstract class MemberBodyContractTest {

    private static final String ATTACK = "<p onclick=\"steal()\">안녕<script>steal()</script></p>"
            + "<img src=\"x\" onerror=\"steal()\"><a href=\"javascript:steal()\">누르기</a>"
            + "<iframe src=\"https://evil.example\"></iframe><svg onload=\"steal()\"></svg>";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Value("${kasl.member.writing.member-per-ten-minutes:20}")
    private int writesPerTenMinutes;

    /** 파일 소유자 종류의 이름. */
    protected abstract String ownerType();

    /**
     * 로그인한 회원이 본문이 {@code body}인 글을 쓰는 요청을 보내고 응답을 그대로 돌려준다. 제목처럼 필요한 다른 값은 채운다.
     *
     * @param body
     *            요청의 {@code body} 필드에 넣을 값({@code html}, {@code images}, {@code writerId}). 바꾸지 않고 보낸다
     */
    protected abstract MockHttpServletResponse write(Map<String, Object> body);

    /** {@link #write}가 로그인해 쓰는 회원의 id. */
    protected abstract long writerId();

    /** {@link #editAsOther}가 로그인해 고치는 다른 회원의 id. */
    protected abstract long otherWriterId();

    /**
     * {@link #write}로 그 글을 쓴 회원이 아닌 <b>다른 회원</b>으로 로그인해, 그 글의 본문을 {@code body}로 고치는 요청을 보내고 응답을 그대로 돌려준다. 버전처럼 필요한 다른
     * 값은 맞게 채운다: 글쓴이가 아니라는 것 말고는 거부될 까닭이 없어야 한다.
     */
    protected abstract MockHttpServletResponse editAsOther(long id, Map<String, Object> body);

    /** 가장 최근에 쓴 글의 id. */
    protected abstract long latestId();

    /** 저장된 본문(DB의 값). */
    protected abstract String storedHtml(long id);

    /** 저장된 정화 규칙 버전(DB의 값). */
    protected abstract int storedSanitizerVersion(long id);

    /** 정화를 거치지 않고 본문을 DB에 바로 적는다(백업에서 되돌린 값이나 옛 규칙의 저장본을 흉내 낸다). */
    protected abstract void storeDirectly(long id, String html);

    /** 글을 읽는 사람이 API로 받는, 화면에 그릴 본문 HTML. */
    protected abstract String readHtml(long id);

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        admins.enforceRequiredDocuments();
    }

    private Map<String, Object> body(String html) {
        return Map.of("html", html, "images", List.of(), "writerId", writerId());
    }

    private long create(String html) {
        assertThat(write(body(html)).getStatus()).as("글쓰기 응답")
                .isBetween(200, 299);
        return latestId();
    }

    private String code(MockHttpServletResponse response) {
        return response.getStatus() + " " + admins.newBrowser()
                .json(response)
                .path("code")
                .asString();
    }

    private static void assertHarmless(String html) {
        assertThat(html).doesNotContainIgnoringCase("<script")
                .doesNotContainIgnoringCase("steal")
                .doesNotContainIgnoringCase("javascript:")
                .doesNotContainIgnoringCase("<iframe")
                .doesNotContainIgnoringCase("<svg");
    }

    @Test
    @DisplayName("스크립트가 든 본문은 정화해 저장하고 정화 규칙 버전을 함께 적는다")
    void write_scriptInBody_storesSanitizedHtmlAndVersion() {
        // When
        long id = create(ATTACK);

        // Then
        assertHarmless(storedHtml(id));
        assertThat(HtmlAllowlist.violations(storedHtml(id))).isEmpty();
        assertThat(storedSanitizerVersion(id)).isEqualTo(HtmlSanitizer.VERSION);
    }

    @Test
    @DisplayName("DB에 든 본문이 위험해도 내보낼 때 다시 정화한다")
    void read_dangerousStoredHtml_isSanitizedAgain() {
        // Given
        long id = create("<p>글</p>");
        storeDirectly(id, ATTACK);

        // When
        String html = readHtml(id);

        // Then
        assertHarmless(html);
        assertThat(html).contains("안녕");
    }

    @Test
    @DisplayName("이 회원이 올리지 않은 이미지를 본문에 넣으면 400이다")
    void write_imageOfNobody_isBadRequest() {
        // Given
        String fileId = "0123456789abcdefghijkl";

        // When
        MockHttpServletResponse response = write(Map.of("html", "<img data-kasl-file=\"" + fileId + "\">", "images",
                List.of(Map.of("fileId", fileId, "altState", "DECORATIVE")), "writerId", writerId()));

        // Then
        assertThat(response.getStatus()).isEqualTo(400);
    }

    @Test
    @DisplayName("허용하지 않는 출처의 동영상을 본문에 넣으면 400이다")
    void write_videoOfUnknownProvider_isBadRequest() {
        // When
        MockHttpServletResponse response = write(body("<div data-kasl-video=\"evilvideo\" data-video-id=\"abc123\""
                + " data-title=\"제목\" data-sound=\"speech\" data-captions=\"true\""
                + " data-description=\"none-needed\"></div>"));

        // Then
        assertThat(response.getStatus()).isEqualTo(400);
    }

    @Test
    @DisplayName("바깥 링크에는 rel=\"ugc nofollow noopener\"를 붙여 내보낸다")
    void read_externalLink_hasUgcRel() {
        // Given
        long id = create("<p><a href=\"https://ad.example/\">광고</a></p>");

        // When
        String html = readHtml(id);

        // Then
        assertThat(html).contains("rel=\"ugc nofollow noopener\"");
    }

    @Test
    @DisplayName("본문의 표에 주민등록번호로 보이는 값이 있으면 저장하지 않고 개인정보 노출 경고(422)를 돌려준다")
    void write_personalDataInTable_isExposureWarning() {
        // Given
        String table = "<table><tbody><tr><th><p>이름</p></th><th><p>번호</p></th></tr>"
                + "<tr><td><p>홍길동</p></td><td><p>900101-<strong>1234560</strong></p></td></tr></tbody></table>";

        // When
        MockHttpServletResponse response = write(body(table));

        // Then
        assertThat(code(response)).isEqualTo("422 exposure-warning");
    }

    @Test
    @DisplayName("다른 회원은 남의 글을 고칠 수 없고(403이나 404) 저장본은 그대로다")
    void edit_postOfOtherMember_isRefused() {
        // Given
        long id = create("<p>처음 쓴 글</p>");

        // When
        MockHttpServletResponse response = editAsOther(id, Map.of("html", "<p>남이 고친 글</p>", "images", List.of(),
                "writerId", otherWriterId()));

        // Then
        assertThat(response.getStatus()).as("남의 글을 고치는 요청의 상태 코드")
                .isIn(403, 404);
        assertThat(storedHtml(id)).isEqualTo("<p>처음 쓴 글</p>");
    }

    @Test
    @DisplayName("글을 쓰기 시작한 회원과 지금 로그인한 회원이 다르면 저장하지 않고 409 writer-changed다")
    void write_writerChanged_isConflict() {
        // Given: 다른 탭에서 다른 회원이 로그인했다
        Map<String, Object> body = Map.of("html", "<p>글</p>", "images", List.of(), "writerId", Long.MAX_VALUE);

        // When
        MockHttpServletResponse response = write(body);

        // Then
        assertThat(code(response)).isEqualTo("409 writer-changed");
    }

    @Test
    @DisplayName("글을 쓰기 시작한 회원의 id가 없는 본문은 저장하지 않고 400이다")
    void write_withoutWriterId_isBadRequest() {
        // When: 비교할 값이 없다고 비교를 건너뛰면 다른 회원의 이름으로 저장된다
        MockHttpServletResponse response = write(Map.of("html", "<p>글</p>", "images", List.of()));

        // Then
        JsonNode problem = admins.newBrowser()
                .json(response);
        assertThat(response.getStatus() + " " + problem.at("/errors/0/field")
                .asString()).isEqualTo("400 body.writerId");
    }

    @Test
    @DisplayName("회원 한 명이 한도까지 쓰고, 한도를 넘은 쓰기는 429다")
    void write_overMemberLimit_isTooManyRequests() {
        // Given: 한 번의 쓰기를 두 번 세면 한도의 절반에서 막힌다
        for (int count = 0; count < writesPerTenMinutes; count++) {
            create("<p>글</p>");
        }

        // When
        MockHttpServletResponse response = write(body("<p>글</p>"));

        // Then
        assertThat(response.getStatus()).isEqualTo(429);
    }
}
