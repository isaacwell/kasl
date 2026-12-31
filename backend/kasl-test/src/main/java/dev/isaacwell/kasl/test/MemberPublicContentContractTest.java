package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.isaacwell.kasl.exposure.ExposureSource;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberContentHandler;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 비회원에게 공개하는 회원 글의 "숨긴 글은 이미지까지 차단된다" 계약 테스트({@code docs/recipes/member-writing.md} "비회원에게 공개하는 회원 글").
 *
 * <p>
 * 공개한 이미지는 로그인 없이 누구나 여는 주소로 제공되고 캐시에 저장된다. 글을 숨기는 경로 하나가 {@code StoredFiles.setOwnerVisibility}를 호출하지 않으면 글은 보이지 않는데
 * 이미지 주소는 계속 열리고, 화면만 확인해서는 알 수 없다. 그래서 글을 숨기는 모든 이유를 이 테스트가 실제로 적용해 본다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class, properties = "kasl.member.upload.enabled=true")
 * class StoryPublicContentTest extends MemberPublicContentContractTest {
 *     // ownerType(), write(), readByVisitor(id), placeMarks(), deleteByAuthor(id)
 * }
 * </pre>
 *
 * <p>
 * 확인하는 것
 * <ul>
 * <li>공개된 글의 이미지 주소가 비회원에게 열린다.
 * <li>임시조치, 개인정보 노출 숨김, "보호자 동의 필요" 표시, 신고에 따른 삭제, 작성자의 삭제(처리 중인 신고가 있어 남겨 둔 글 포함), 글까지 삭제하는 탈퇴 뒤에 이미지 주소가 열리지 않고 캐시
 * 삭제를 요청한다. 공개 화면과 API에 제목, 내용, 작성자가 없다.
 * <li>임시조치와 노출 숨김은 숨긴 사실을 알리는 자리를 남긴다.
 * <li>해제하면 글과 이미지가 다시 열린다. 숨긴 이유가 둘이면 하나를 해제해도 열리지 않는다.
 * <li>글을 남기는 탈퇴 뒤에는 글과 이미지가 계속 열리고 작성자의 이름만 없다.
 * </ul>
 *
 * <p>
 * {@link SiteStartupTest}는 {@code FileOwnerType.withMemberBody}로 등록했고 같은 이름의 신고 대상이
 * {@code ContentVisibility.publicContent()}인 종류마다 이 테스트의 하위 클래스가 있는지 확인한다. 본문 없이 이미지만 받는 공개 종류는 그 기준에 해당하지 않으므로 직접
 * 상속한다. 회원 모듈({@code kasl-member})이 있는 앱에서 실행한다. 로그인을 우회하지 않는다.
 *
 * <p>
 * 한계: 내용이 나가는 경로는 {@link #readByVisitor}에 알린 것만 확인한다. 검색이나 최근 글처럼 경로를 추가하면 여기에도 추가한다.
 */
public abstract class MemberPublicContentContractTest {

    private static final String REPORT = "/api/public/reports";

    private static final String REPORT_ADMIN = "/api/admin/reports";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private StoredFiles files;

    @Autowired
    private MediaUrls mediaUrls;

    @Autowired
    private RecordingCachePurger purger;

    @Autowired
    private List<ExposureSource> exposureSources;

    @Autowired
    private List<MemberContentHandler> memberContents;

    @Autowired
    private PlatformTransactionManager transactionManager;

    /**
     * 비회원에게 공개된 글.
     *
     * @param id
     *            글의 id
     * @param authorId
     *            작성한 회원의 id
     * @param authorName
     *            공개 화면에 표시되는 작성자의 이름. 응답의 다른 곳에 우연히 나오지 않는 이름을 사용한다. 작성자를 표시하지 않는 기능이면 빈 문자열
     * @param contents
     *            숨긴 뒤 나가면 안 되는 글자: 제목, 본문의 글자, 이미지의 대체 텍스트. 응답의 다른 곳에 우연히 나오지 않는 글자를 사용한다
     */
    public record PublicPost(long id, long authorId, String authorName, List<String> contents) {

        /** 목록을 변경되지 않게 복사한다. */
        public PublicPost {
            contents = List.copyOf(contents);
        }
    }

    /** 파일 소유자 종류의 이름({@code FileOwnerType.type()}). 신고 대상의 종류와 같다. */
    protected abstract String ownerType();

    /** 새 회원이 이 기능의 실제 API로 <b>이미지가 있는</b> 글을 등록한다. 본문과 본문 밖(대표 이미지 등)에 모두 이미지를 받는 기능이면 둘 다 넣는다. */
    protected abstract PublicPost write();

    /** 로그인하지 않은 방문자가 글을 읽는 모든 경로의 응답: 경로 이름(실패 메시지에 나온다) → 응답. 상세 API, 목록 API, 화면의 첫 HTML, 피드가 있으면 피드를 넣는다. */
    protected abstract Map<String, MockHttpServletResponse> readByVisitor(long id);

    /** 숨긴 사실을 알리는 표시. 임시조치하거나 노출로 숨긴 글의 응답 가운데 하나 이상에 이 가운데 하나가 있어야 한다(예: {@code "measure":"BLOCKED"}). */
    protected abstract List<String> placeMarks();

    /** 작성자가 이 기능의 실제 API로 자신의 글을 삭제한 응답. */
    protected abstract MockHttpServletResponse deleteByAuthor(long id);

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        purger.clear();
        admins.enforceRequiredDocuments();
    }

    // ---- 도우미 ----

    /** 글에 연결된 이미지의 공개 주소. */
    private List<String> imageUrls(long id) {
        List<String> urls = files.links(Owner.of(ownerType(), id))
                .stream()
                .map(FileLink::file)
                .filter(file -> file.kind() == FileKind.IMAGE)
                .map(file -> mediaUrls.url(file.storageKey()))
                .distinct()
                .toList();
        assertThat(urls).as("write()가 등록한 글의 이미지. 이미지가 없으면 이 테스트가 확인하는 것이 없습니다")
                .isNotEmpty();
        return urls;
    }

    private int status(String url) {
        return admins.newBrowser()
                .get(url)
                .getStatus();
    }

    private void assertOpen(PublicPost post, List<String> urls, String when) {
        assertThat(urls).as("%s: 이미지 주소가 비회원에게 열려야 합니다", when)
                .allSatisfy(url -> assertThat(status(url)).isEqualTo(200));
        StringBuilder all = new StringBuilder();
        readByVisitor(post.id()).forEach((path, response) -> {
            assertThat(response.getStatus()).as("%s: %s의 상태 코드", when, path)
                    .isEqualTo(200);
            all.append(ContractSupport.text(response));
        });
        assertThat(all.toString()).as("%s: 공개된 글의 내용", when)
                .contains(post.contents());
    }

    private void assertClosed(PublicPost post, List<String> urls, String when) {
        assertThat(urls)
                .as("%s: 이미지 주소가 열리지 않아야 합니다. 글을 숨기는 경로에서 StoredFiles.setOwnerVisibility(…, PRIVATE)를 호출하세요", when)
                .allSatisfy(url -> assertThat(status(url)).isEqualTo(404));
        readByVisitor(post.id()).forEach((path, response) -> {
            String text = ContractSupport.text(response);
            for (String content : post.contents()) {
                assertThat(text.contains(content)).as("%s: %s에 숨긴 글의 \"%s\"가 나가는지", when, path, content)
                        .isFalse();
            }
            assertThat(!post.authorName()
                    .isEmpty() && text.contains(post.authorName())).as("%s: %s에 숨긴 글의 작성자가 나가는지", when, path)
                    .isFalse();
            assertThat(urls.stream()
                    .anyMatch(text::contains)).as("%s: %s에 숨긴 글의 이미지 주소가 나가는지", when, path)
                    .isFalse();
        });
    }

    /** 공개했던 이미지는 캐시에도 있다: 비공개로 변경하는 것과 함께 캐시 삭제를 요청해야 한다. */
    private void assertPurged(List<String> urls, String when) {
        assertThat(purger.urls()).as("%s: 캐시 삭제를 요청한 주소", when)
                .containsAll(urls);
    }

    private void assertPlace(long id, String when) {
        assertThat(readByVisitor(id).values()).as("%s: 숨긴 사실의 표시 %s", when, placeMarks())
                .anySatisfy(response -> {
                    assertThat(response.getStatus()).isEqualTo(200);
                    assertThat(placeMarks()).anySatisfy(mark -> assertThat(ContractSupport.text(response)).contains(
                            mark));
                });
    }

    private void inTransaction(Runnable work) {
        // 코어와 회원 모듈은 각자의 처리와 같은 트랜잭션에서 호출한다
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> work.run());
    }

    private long report(long id) {
        AdminBrowser visitor = admins.newBrowser();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("targetType", ownerType());
        body.put("targetId", id);
        body.put("reason", "SPAM");
        body.put("detail", "계약 테스트의 신고");
        ContractSupport.expect(visitor, visitor.postJson(REPORT, ContractSupport.json(body)), 201);
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("SELECT max(id) FROM kasl.report WHERE target_type = :type AND target_id = :id")
                .param("type", ownerType())
                .param("id", id)
                .query(Long.class)
                .single();
    }

    private void handle(long reportId, String action) {
        AdminBrowser handler = admins.loginWith("reports:VIEW", "reports:UPDATE");
        long version = ContractSupport.expect(handler, handler.get(REPORT_ADMIN + "/" + reportId), 200)
                .get("version")
                .asLong();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("action", action);
        body.put("note", "계약 테스트의 처리");
        body.put("version", version);
        if (action.equals("TEMPORARY_BLOCK")) {
            body.put("days", 7);
        }
        ContractSupport.expect(handler, handler.postJson(REPORT_ADMIN + "/" + reportId + "/handle", ContractSupport
                .json(body)), 200);
    }

    private ExposureSource exposureSource() {
        Optional<ExposureSource> source = exposureSources.stream()
                .filter(candidate -> candidate.type()
                        .equals(ownerType()))
                .findFirst();
        assumeTrue(source.isPresent(), "ExposureSource로 등록하지 않은 종류입니다. 코어의 콘텐츠 종류이면 코어가 숨기고 파일도 비공개로 변경합니다");
        return source.orElseThrow();
    }

    // ---- 계약 ----

    @Test
    @DisplayName("공개된 글은 내용과 이미지가 로그인하지 않은 방문자에게 열린다")
    void write_readByVisitor_opensContentAndImages() {
        // When
        PublicPost post = write();

        // Then
        assertOpen(post, imageUrls(post.id()), "등록한 뒤");
    }

    @Test
    @DisplayName("임시조치하면 숨긴 사실만 남고 이미지 주소가 차단되며, 해제하면 다시 열린다")
    void block_thenRestore_closesAndReopens() {
        // Given
        PublicPost post = write();
        List<String> urls = imageUrls(post.id());
        long reportId = report(post.id());

        // When
        handle(reportId, "TEMPORARY_BLOCK");

        // Then
        assertClosed(post, urls, "임시조치한 뒤");
        assertPurged(urls, "임시조치한 뒤");
        assertPlace(post.id(), "임시조치한 뒤");

        // When
        handle(reportId, "RESTORE");

        // Then
        assertOpen(post, urls, "임시조치를 해제한 뒤");
    }

    @Test
    @DisplayName("신고에 따라 삭제하면 내용이 나가지 않고 이미지 주소가 차단된다")
    void remove_readByVisitor_closes() {
        // Given
        PublicPost post = write();
        List<String> urls = imageUrls(post.id());

        // When
        handle(report(post.id()), "REMOVE");

        // Then
        assertClosed(post, urls, "신고에 따라 삭제한 뒤");
        assertPurged(urls, "신고에 따라 삭제한 뒤");
    }

    @Test
    @DisplayName("개인정보 노출로 숨기면 숨긴 사실만 남고 이미지 주소가 차단되며, 해제하면 다시 열린다")
    void hideForExposure_thenUnhide_closesAndReopens() {
        // Given
        ExposureSource source = exposureSource();
        PublicPost post = write();
        List<String> urls = imageUrls(post.id());
        AtomicReference<@Nullable String> before = new AtomicReference<>();

        // When
        inTransaction(() -> before.set(source.hide(post.id())));

        // Then
        assertClosed(post, urls, "개인정보 노출로 숨긴 뒤");
        assertPurged(urls, "개인정보 노출로 숨긴 뒤");
        assertPlace(post.id(), "개인정보 노출로 숨긴 뒤");

        // When
        inTransaction(() -> source.unhide(post.id(), before.get()));

        // Then
        assertOpen(post, urls, "노출 숨김을 해제한 뒤");
    }

    @Test
    @DisplayName("임시조치와 노출 숨김이 겹친 글은 하나를 해제해도 이미지 주소가 열리지 않는다")
    void unhide_whileBlocked_staysClosed() {
        // Given
        ExposureSource source = exposureSource();
        PublicPost post = write();
        List<String> urls = imageUrls(post.id());
        AtomicReference<@Nullable String> before = new AtomicReference<>();
        inTransaction(() -> before.set(source.hide(post.id())));
        handle(report(post.id()), "TEMPORARY_BLOCK");

        // When
        inTransaction(() -> source.unhide(post.id(), before.get()));

        // Then
        assertClosed(post, urls, "임시조치 중에 노출 숨김만 해제한 뒤");
    }

    @Test
    @DisplayName("작성자가 \"보호자 동의 필요\" 회원이 되면 글과 이미지 주소가 차단되고, 되돌리면 다시 열린다")
    void hideAuthorContent_thenShow_closesAndReopens() {
        // Given
        PublicPost post = write();
        List<String> urls = imageUrls(post.id());

        // When
        inTransaction(() -> memberContents.forEach(content -> content.hideAuthorContent(post.authorId())));

        // Then
        assertClosed(post, urls, "보호자 동의 필요로 표시한 뒤");
        assertPurged(urls, "보호자 동의 필요로 표시한 뒤");

        // When
        inTransaction(() -> memberContents.forEach(content -> content.showAuthorContent(post.authorId())));

        // Then
        assertOpen(post, urls, "보호자 동의 필요를 되돌린 뒤");
    }

    @Test
    @DisplayName("작성자가 삭제하면 내용이 나가지 않고 이미지 주소가 차단된다")
    void delete_byAuthor_closes() {
        // Given
        PublicPost post = write();
        List<String> urls = imageUrls(post.id());

        // When
        MockHttpServletResponse response = deleteByAuthor(post.id());

        // Then
        assertThat(response.getStatus()).as("작성자의 삭제 응답")
                .isBetween(200, 299);
        assertClosed(post, urls, "작성자가 삭제한 뒤");
        assertPurged(urls, "작성자가 삭제한 뒤");
    }

    @Test
    @DisplayName("처리 중인 신고가 있어 내용을 남겨 둔 글도 작성자가 삭제하면 바로 이미지 주소가 차단된다")
    void delete_underReport_closesAtOnce() {
        // Given
        PublicPost post = write();
        List<String> urls = imageUrls(post.id());
        report(post.id());

        // When
        MockHttpServletResponse response = deleteByAuthor(post.id());

        // Then
        assertThat(response.getStatus()).as("작성자의 삭제 응답")
                .isBetween(200, 299);
        assertClosed(post, urls, "신고 처리 중에 작성자가 삭제한 뒤");
        assertPurged(urls, "신고 처리 중에 작성자가 삭제한 뒤");
    }

    @Test
    @DisplayName("글을 남기고 탈퇴하면 글과 이미지는 계속 열리고 작성자의 이름만 나가지 않는다")
    void detach_keep_removesOnlyAuthor() {
        // Given
        PublicPost post = write();
        List<String> urls = imageUrls(post.id());

        // When
        inTransaction(() -> memberContents.forEach(content -> content.detach(post.authorId(),
                MemberContentChoice.KEEP)));

        // Then
        assertOpen(post, urls, "글을 남기고 탈퇴한 뒤");
        readByVisitor(post.id()).forEach((path, response) -> assertThat(!post.authorName()
                .isEmpty() && ContractSupport.text(response)
                        .contains(post.authorName()))
                .as("글을 남기고 탈퇴한 뒤: %s에 작성자가 나가는지", path)
                .isFalse());
    }

    @Test
    @DisplayName("글까지 삭제하며 탈퇴하면 야간 정리를 기다리지 않고 글과 이미지 주소가 차단된다")
    void detach_delete_closesAtOnce() {
        // Given
        PublicPost post = write();
        List<String> urls = imageUrls(post.id());

        // When
        inTransaction(() -> memberContents.forEach(content -> content.detach(post.authorId(),
                MemberContentChoice.DELETE)));

        // Then
        assertClosed(post, urls, "글까지 삭제하며 탈퇴한 뒤");
        assertPurged(urls, "글까지 삭제하며 탈퇴한 뒤");
    }
}
