package dev.isaacwell.kasl.moderation;

import dev.isaacwell.kasl.test.TestHoldSnapshots;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetainedSnapshot;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 보류 중 신고 삭제: 영장·법원 명령, 법령상 보존 의무의 보류가 걸린 글도 신고로 지우면 평소대로 지운다(막아 두거나 파일을 격리하지 않는다). 보류를 걸 때 뜬 사본은 보류 상세에 그대로 남고, 불법촬영물등
 * 신고로 지운 글의 사본(과 같은 내용의 파일을 담은 다른 사본)에는 열람 제한 표시가 켜진다. 같은 이미지의 함께 격리는 보류와 상관없이 그대로다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationKeptRemovalTest.Targets.class})
class ModerationKeptRemovalTest {

    private static final String ADMIN = "/api/admin/reports";

    private static final String HOLDS = "/api/admin/retention-holds";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private FilePosts posts;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private StoredFiles files;

    @Autowired
    private RetentionHoldOperations holds;

    @Autowired
    private FileVault vault;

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

    /** 파일이 붙은 글. */
    private record Posted(long id, StoredFile file) {
    }

    /** 글 하나를 만들고 문서 파일 하나를 연결한다. */
    private Posted createPostWithFile() {
        long id = posts.create();
        return new Posted(id, testFiles.uploadAndLink(Owner.of(FilePosts.TYPE, id), "attachment"));
    }

    /** 공개 글 하나를 만들고 관리자가 올린 본문 이미지를 붙인다(같은 바이트라 글마다 SHA-256이 같다). */
    private Posted createPostWithImage() {
        long id = posts.create();
        Owner owner = Owner.of(FilePosts.TYPE, id);
        StoredFile file = testFiles.uploadImage("행사.jpg", TestImages.jpeg(1600, 900), ImageSlots.CONTENT, null, 5L);
        files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC);
        files.link(owner, StoredFiles.BODY_ROLE, List.of(file.id()));
        return new Posted(id, testFiles.reload(file));
    }

    /** 비회원이 그 주소에서 글을 신고한다. 신고의 id를 돌려준다. */
    private long createReport(long postId, String reason, String ip) {
        String kinds = "ILLEGAL_FILMING".equals(reason) ? "[\"NONCONSENSUAL_FILMING\"]" : "null";
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress(ip)
                .postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\"" + FilePosts.TYPE + "\",\"targetId\":" + postId
                        + ",\"reason\":\"" + reason + "\",\"illegalKinds\":" + kinds + "}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    /** 최고관리자가 재인증 뒤 그 글에 보류를 건다. 보류의 id를 돌려준다. */
    private long createHold(long postId, String basis) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson(HOLDS, "{\"targetType\":\"" + FilePosts.TYPE
                + "\",\"targetId\":" + postId + ",\"basis\":\"" + basis
                + "\",\"reason\":\"수사기관의 보전 요청\",\"reference\":\"시험-2026-0301\",\"expiresOn\":\"" + KstTime.today(
                        clock)
                        .plusDays(30)
                + "\"" + RetentionHoldRequests.requiredFields(basis) + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    /** 신고 처리 관리자가 신고를 "삭제"로 처리한다. {@code extra}는 요청 본문에 더할 칸이다. */
    private void remove(long reportId, String extra) {
        AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
        long version = admin.json(admin.get(ADMIN + "/" + reportId))
                .get("version")
                .asLong();
        MockHttpServletResponse response = admin.postJson(ADMIN + "/" + reportId + "/handle",
                "{\"action\":\"REMOVE\",\"note\":\"시험 처리\",\"version\":" + version + extra + "}");
        assertThat(response.getStatus()).as("신고 처리 응답")
                .isEqualTo(200);
    }

    private void remove(long reportId) {
        remove(reportId, "");
    }

    private String reportStatus(long reportId) {
        AdminBrowser admin = admins.loginWith("reports:VIEW");
        return admin.json(admin.get(ADMIN + "/" + reportId))
                .get("status")
                .asString();
    }

    /** 그 보류의 사본 하나(대상, 열람 제한, 칸 값, 파일의 SHA-256). */
    private String snapshotOf(long holdId) {
        List<RetainedSnapshot> snapshots = holds.snapshots(holdId);
        if (snapshots.isEmpty()) {
            return "사본 없음";
        }
        RetainedSnapshot snapshot = snapshots.getFirst();
        // 열람 제한 사본은 사유가 꼭 있다
        RetainedSnapshot.Content content = holds.openSnapshot(holdId, snapshot.id(), "시험 확인");
        return snapshot.targetId() + " " + snapshot.restricted() + " " + content.fields()
                .stream()
                .map(RetainedField::value)
                .toList() + " "
                + content.files()
                        .stream()
                        .map(RetainedSnapshot.File::sha256)
                        .toList();
    }

    /** 사본 파일의 암호문이 암호화 보관 폴더에 남아 있고 풀면 그 SHA-256인지. */
    private boolean preservedIntact(long holdId, String sha256) {
        return superuser().sql("""
                SELECT f.vault_name, f.wrapped_key FROM kasl_retained.hold_snapshot_file f
                  JOIN kasl_retained.hold_snapshot s ON s.id = f.snapshot_id
                 WHERE s.hold_id = :hold
                """)
                .param("hold", holdId)
                .query((result, rowNumber) -> vault.openPreserved(result.getString(1), result.getString(2))
                        .map(FileVault::sha256)
                        .orElse("-"))
                .list()
                .equals(List.of(sha256));
    }

    private static String vaultState(long postId) {
        return superuser().sql("SELECT count(*) FROM kasl.file_vault WHERE owner_type = :type AND owner_id = :id")
                .param("type", FilePosts.TYPE)
                .param("id", postId)
                .query(String.class)
                .single();
    }

    private static String quarantineReason(String fileId) {
        return superuser().sql("SELECT coalesce(quarantine_reason, '-') FROM kasl.file WHERE public_id = :id")
                .param("id", fileId)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("영장·법원 명령의 보류가 걸린 글도 삭제로 처리하면 평소대로 지우고, 걸 때 뜬 사본(본문과 파일)은 보류 상세에 남는다")
        void handle_courtOrderHold_removesAndSnapshotRemains() {
            // Given
            Posted post = createPostWithFile();
            long postId = post.id();
            long holdId = createHold(postId, "COURT_ORDER");
            long reportId = createReport(postId, "SPAM", "203.0.113.1");

            // When
            remove(reportId);

            // Then
            assertThat(posts.exists(postId) + " " + posts.blocked(postId) + " " + reportStatus(reportId) + " "
                    + vaultState(postId) + " " + quarantineReason(post.file()
                            .id()))
                    .isEqualTo("false false REMOVED 0 -");
            assertThat(snapshotOf(holdId)).isEqualTo(postId + " false [file-post:" + postId + "] [" + post.file()
                    .sha256() + "]");
            assertThat(preservedIntact(holdId, post.file()
                    .sha256())).isTrue();
        }

        @Test
        @DisplayName("법령상 보존 의무의 보류도 같다: 평소대로 지우고 사본은 남는다")
        void handle_statutoryHold_removesAndSnapshotRemains() {
            // Given
            Posted post = createPostWithFile();
            long postId = post.id();
            long holdId = createHold(postId, "STATUTORY");
            long reportId = createReport(postId, "SPAM", "203.0.113.2");

            // When
            remove(reportId);

            // Then
            assertThat(posts.exists(postId) + " " + vaultState(postId) + " " + holds.snapshots(holdId)
                    .size()).isEqualTo("false 0 1");
        }

        @Test
        @DisplayName("불법촬영물 등 신고로 지우면 그 글의 사본에 열람 제한 표시가 켜진다")
        void handle_illegalFilmingRemove_restrictsSnapshot() {
            // Given
            Posted post = createPostWithFile();
            long postId = post.id();
            long holdId = createHold(postId, "COURT_ORDER");
            long reportId = createReport(postId, "ILLEGAL_FILMING", "203.0.113.3");

            // When
            remove(reportId);

            // Then
            assertThat(posts.exists(postId) + " " + holds.snapshots(holdId)
                    .getFirst()
                    .restricted()).isEqualTo("false true");
        }

        @Test
        @DisplayName("스팸 신고를 불법촬영물등으로 표시하며 지워도 사본에 열람 제한 표시가 켜진다")
        void handle_markedIllegalRemove_restrictsSnapshot() {
            // Given
            Posted post = createPostWithFile();
            long postId = post.id();
            long holdId = createHold(postId, "COURT_ORDER");
            long reportId = createReport(postId, "SPAM", "203.0.113.4");

            // When
            remove(reportId, ",\"illegalKinds\":[\"NONCONSENSUAL_DISTRIBUTION\"]");

            // Then
            assertThat(posts.exists(postId) + " " + holds.snapshots(holdId)
                    .getFirst()
                    .restricted()).isEqualTo("false true");
        }

        @Test
        @DisplayName("불법촬영물등이 아닌 신고로 지우면 사본에 열람 제한 표시를 켜지 않는다")
        void handle_otherReasonRemove_snapshotNotRestricted() {
            // Given
            Posted post = createPostWithFile();
            long postId = post.id();
            long holdId = createHold(postId, "COURT_ORDER");
            long reportId = createReport(postId, "ABUSE", "203.0.113.5");

            // When
            remove(reportId);

            // Then
            assertThat(posts.exists(postId) + " " + holds.snapshots(holdId)
                    .getFirst()
                    .restricted()).isEqualTo("false false");
        }

        @Test
        @DisplayName("불법촬영물 등 신고로 지운 글과 같은 파일을 담은 다른 글의 사본에도 열람 제한 표시가 켜지고, 상관없는 사본은 그대로다")
        void handle_illegalFilmingRemove_restrictsSnapshotsWithSameFile() {
            // Given
            Posted source = createPostWithImage();
            Posted other = createPostWithImage();
            Posted unrelated = createPostWithFile();
            long otherHold = createHold(other.id(), "COURT_ORDER");
            long unrelatedHold = createHold(unrelated.id(), "COURT_ORDER");
            long reportId = createReport(source.id(), "ILLEGAL_FILMING", "203.0.113.6");

            // When
            remove(reportId);

            // Then
            assertThat(holds.snapshots(otherHold)
                    .getFirst()
                    .restricted() + " "
                    + holds.snapshots(unrelatedHold)
                            .getFirst()
                            .restricted())
                    .isEqualTo("true false");
        }

        @Test
        @DisplayName("보류가 걸린 글을 불법촬영물 등 신고로 지워도 다른 글의 같은 이미지는 함께 격리된다")
        void handle_illegalFilmingRemoveOnHold_stillQuarantinesSameImages() {
            // Given
            Posted source = createPostWithImage();
            Posted other = createPostWithImage();
            long holdId = createHold(source.id(), "COURT_ORDER");
            long reportId = createReport(source.id(), "ILLEGAL_FILMING", "203.0.113.7");

            // When
            remove(reportId);

            // Then
            assertThat(posts.exists(source.id()) + " " + quarantineReason(other.file()
                    .id()) + " "
                    + holds.snapshots(holdId)
                            .getFirst()
                            .restricted())
                    .isEqualTo("false ILLEGAL_COPY true");
            assertThat(preservedIntact(holdId, source.file()
                    .sha256())).isTrue();
        }

        @Test
        @DisplayName("근거가 기타인 보류만 걸린 글은 사본 없이 바로 지운다")
        void handle_otherHold_removesWithoutSnapshot() {
            // Given
            Posted post = createPostWithFile();
            long postId = post.id();
            long holdId = createHold(postId, "OTHER");
            long reportId = createReport(postId, "SPAM", "203.0.113.8");

            // When
            remove(reportId);

            // Then
            assertThat(posts.exists(postId) + " " + vaultState(postId) + " " + snapshotOf(holdId)).isEqualTo(
                    "false 0 사본 없음");
        }

        @Test
        @DisplayName("보류가 없는 글은 바로 지운다")
        void handle_noHold_removesImmediately() {
            // Given
            Posted post = createPostWithFile();
            long postId = post.id();
            long reportId = createReport(postId, "SPAM", "203.0.113.9");

            // When
            remove(reportId);

            // Then
            assertThat(posts.exists(postId) + " " + vaultState(postId) + " " + reportStatus(reportId)).isEqualTo(
                    "false 0 REMOVED");
        }
    }

    @Nested
    @DisplayName("release 테스트")
    class ReleaseTest {

        @Test
        @DisplayName("신고로 지운 뒤 보류를 해제하면 사본과 복사한 파일이 파기된다")
        void release_afterReportRemoval_destroysSnapshot() {
            // Given
            Posted post = createPostWithFile();
            long postId = post.id();
            long holdId = createHold(postId, "COURT_ORDER");
            long reportId = createReport(postId, "SPAM", "203.0.113.10");
            remove(reportId);
            RetentionHold hold = holds.find(holdId)
                    .orElseThrow();

            // When
            holds.release(holdId, "수사기관의 종결 통보", hold.version());

            // Then
            assertThat(snapshotOf(holdId) + " " + preservedIntact(holdId, post.file()
                    .sha256())).isEqualTo("사본 없음 false");
        }
    }

    /** 테스트용 신고 대상: 파일을 붙일 수 있는 비회원 글(메모리). */
    static final class FilePosts extends ModerationGuestReportTest.MemoryPosts {

        static final String TYPE = "file-post";

        @Override
        public String type() {
            return TYPE;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Targets {

        @Bean
        FilePosts filePosts() {
            return new FilePosts();
        }

        @Bean
        FileOwnerType filePostFiles() {
            return FileOwnerType.superAdminOnly(FilePosts.TYPE);
        }

        /**
         * 보류 종류는 찾기와 사본을 내주는 쪽 없이 만들 수 없다. 이 테스트는 번호로 보류를 걸므로 찾아도 결과가 없다. 사본은 글의 번호와 연결된 파일이다.
         */
        @Bean
        RetentionHoldType filePostRetentionType(FilePosts posts, StoredFiles files) {
            return RetentionHoldType.of(FilePosts.TYPE, "kasl.report.retention-type", HoldTargetReauth.NOT_REQUIRED,
                    TestHoldSnapshots.noTargets(),
                    new HoldSnapshotSource() {

                        @Override
                        public Optional<HoldSnapshot> snapshot(long targetId) {
                            if (!posts.exists(targetId)) {
                                return Optional.empty();
                            }
                            return Optional.of(new HoldSnapshot(List.of(new RetainedField(
                                    "kasl.retention.field.record", FilePosts.TYPE + ":" + targetId)),
                                    HoldSnapshot.FileRef.allOf(files.links(Owner.of(FilePosts.TYPE, targetId))),
                                    null, null));
                        }

                        @Override
                        public MemberAuthored memberAuthored() {
                            return MemberAuthored.none("테스트용 종류: 비회원 글");
                        }
                    });
        }
    }
}
