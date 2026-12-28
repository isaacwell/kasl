package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.files.ImageDescription;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.internal.ImageCopies;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 신고와 다른 글에서 복사한 이미지의 서버 사본: 신고가 걸린 글의 이미지로는 사본을 만들지 않고, 불법촬영물등으로 확인해 지우면 같은 이미지(사본)도 함께 격리하며, 그 밖의 삭제는 같은 이미지가 있는 글을
 * 보이기만 한다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationKeptRemovalTest.Targets.class})
class ModerationImageCopyTest {

    private static final String ADMIN = "/api/admin/reports";

    /** 신고 대상의 파일은 최고관리자만 본다({@code FileOwnerType.superAdminOnly}). */
    private static final AdminPrincipal SUPER_ADMIN = new AdminPrincipal(91, "root", "최고관리자", 1, "최고관리자", true,
            Set.of(), null);

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ModerationKeptRemovalTest.FilePosts posts;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private ImageCopies copies;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts.reset();
        clock.reset();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /** 공개 글 하나를 만들고 관리자가 올린 본문 이미지를 붙인다. */
    private Owner createPostWithImage() {
        Owner owner = Owner.of(ModerationKeptRemovalTest.FilePosts.TYPE, posts.create());
        StoredFile file = testFiles.uploadImage("행사.jpg", TestImages.jpeg(1600, 900), ImageSlots.CONTENT, null, 5L);
        files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC);
        files.link(owner, StoredFiles.BODY_ROLE, List.of(file.id()));
        files.describe(owner, StoredFiles.BODY_ROLE, file.id(), ImageDescription.described("행사장 전경"));
        return owner;
    }

    private static String imageOf(StoredFileOperations files, Owner owner) {
        return files.links(owner, StoredFiles.BODY_ROLE)
                .getFirst()
                .file()
                .id();
    }

    private ImageCopies.@Nullable CopiedImage copy(String fileId) {
        return copies.copy(SUPER_ADMIN, List.of(new ImageCopies.Request(fileId, null, null)))
                .getFirst()
                .copy();
    }

    /** 사본을 다른 공개 글에 붙인다. 사본의 id를 돌려준다. */
    private String copyIntoOtherPost(Owner source, Owner other) {
        ImageCopies.CopiedImage copied = Objects.requireNonNull(copy(imageOf(files, source)), "사본");
        files.setOwnerVisibility(other, OwnerVisibility.PUBLIC);
        files.link(other, StoredFiles.BODY_ROLE, List.of(copied.file()
                .id()));
        files.describe(other, StoredFiles.BODY_ROLE, copied.file()
                .id(), ImageDescription.described("행사장 전경"));
        return copied.file()
                .id();
    }

    private long createReport(Owner owner, String reason) {
        String kinds = "ILLEGAL_FILMING".equals(reason) ? "[\"NONCONSENSUAL_FILMING\"]" : "null";
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress("203.0.113.7")
                .postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\"" + owner.type() + "\",\"targetId\":" + owner
                        .id() + ",\"reason\":\"" + reason + "\",\"illegalKinds\":" + kinds + "}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private void remove(long reportId) {
        AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
        long version = admin.json(admin.get(ADMIN + "/" + reportId))
                .get("version")
                .asLong();
        MockHttpServletResponse response = admin.postJson(ADMIN + "/" + reportId + "/handle",
                "{\"action\":\"REMOVE\",\"note\":\"시험 처리\",\"version\":" + version + "}");
        assertThat(response.getStatus()).as("신고 처리 응답")
                .isEqualTo(200);
    }

    private static String quarantineReason(String fileId) {
        return superuser().sql("SELECT coalesce(quarantine_reason, '-') FROM kasl.file WHERE public_id = :id")
                .param("id", fileId)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("copy 테스트")
    class CopyTest {

        @Test
        @DisplayName("처리 중인 신고가 있는 글의 이미지로는 사본을 만들지 않는다")
        void copy_pendingReport_rejected() {
            // Given
            Owner owner = createPostWithImage();
            createReport(owner, "SPAM");

            // When, Then
            assertThat(copy(imageOf(files, owner))).isNull();
        }

        @Test
        @DisplayName("신고가 없는 글의 이미지는 사본을 만든다(확장점이 막지 않는다)")
        void copy_noReport_copied() {
            Owner owner = createPostWithImage();

            assertThat(copy(imageOf(files, owner))).isNotNull();
        }
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("불법촬영물등 신고로 지우면 다른 글의 같은 이미지(사본)도 격리하고 감사에 남긴다")
        void handle_illegalFilmingRemove_quarantinesCopies() {
            // Given
            Owner source = createPostWithImage();
            Owner other = Owner.of(ModerationKeptRemovalTest.FilePosts.TYPE, posts.create());
            String copyId = copyIntoOtherPost(source, other);
            long reportId = createReport(source, "ILLEGAL_FILMING");

            // When
            remove(reportId);

            // Then
            assertThat(quarantineReason(copyId)).isEqualTo("ILLEGAL_COPY");
            assertThat(files.publicImages(other, StoredFiles.BODY_ROLE)).isEmpty();
            assertThat(superuser().sql("""
                    SELECT detail ->> 'report_id' FROM kasl_audit.audit_log WHERE action = 'file.quarantine.same-image'
                    """)
                    .query(String.class)
                    .list()).containsExactly(Long.toString(reportId));
        }

        @Test
        @DisplayName("불법촬영물등이 아닌 신고로 지우면 사본은 그대로 두고, 처리 전에 같은 이미지가 있는 글을 보인다")
        void handle_otherReasonRemove_leavesCopiesAndListsThem() {
            // Given
            Owner source = createPostWithImage();
            Owner other = Owner.of(ModerationKeptRemovalTest.FilePosts.TYPE, posts.create());
            String copyId = copyIntoOtherPost(source, other);
            long reportId = createReport(source, "SPAM");
            AdminBrowser viewer = admins.loginWith("reports:VIEW");

            // When
            JsonNode same = viewer.json(viewer.get(ADMIN + "/" + reportId + "/same-images"));
            remove(reportId);

            // Then
            assertThat(same.get("illegalFilming")
                    .asBoolean()).isFalse();
            assertThat(same.get("places")
                    .size()).isEqualTo(1);
            assertThat(same.get("places")
                    .get(0)
                    .get("ownerId")
                    .asLong()).isEqualTo(other.id());
            assertThat(quarantineReason(copyId)).isEqualTo("-");
            assertThat(files.publicImages(other, StoredFiles.BODY_ROLE)).hasSize(1);
        }
    }
}
