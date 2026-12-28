package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.files.internal.FileRepository;
import dev.isaacwell.kasl.files.internal.ImageCopies;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.FakeMalwareScanner;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestAdminFeatures;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.JsonNode;

/**
 * 다른 글에서 복사한 이미지의 서버 사본.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ImageCopiesTest {

    private static final long UPLOADER_ID = 41;

    private static final AtomicLong POST_IDS = new AtomicLong(1000);

    /** 테스트 메뉴의 보기 권한이 있는 관리자(최고관리자가 아니다). */
    private static final AdminPrincipal EDITOR = new AdminPrincipal(52, "editor", "김편집", 1, "콘텐츠 담당자", false,
            Set.of(new AdminPermission(TestAdminFeatures.MENU, PermissionAction.VIEW)), null);

    /** 아무 메뉴 권한도 없는 관리자. */
    private static final AdminPrincipal STRANGER = new AdminPrincipal(53, "stranger", "박낯선", 2, "다른 담당자", false,
            Set.of(), null);

    @Autowired
    private ImageCopies copies;

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private FileQuarantine quarantine;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private FileStore store;

    @Autowired
    private FakeMalwareScanner scanner;

    @Autowired
    private FileRepository repository;

    @Autowired
    private FileAccess access;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MutableClock clock;

    @Autowired
    private AdminTestClient admins;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        scanner.reset();
        clock.reset();
    }

    private static Owner newPost() {
        return Owner.of(TestFileFeatures.POST, POST_IDS.incrementAndGet());
    }

    /** 관리자가 본문 슬롯에 올려 공개 글의 본문에 붙인 이미지. */
    private StoredFile publicImage(Owner owner, @Nullable String alt) {
        StoredFile file = testFiles.uploadImage("행사.jpg", TestImages.jpeg(1600, 900), ImageSlots.CONTENT, null,
                UPLOADER_ID);
        files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC);
        files.link(owner, StoredFiles.BODY_ROLE, List.of(file.id()));
        if (alt != null) {
            files.describe(owner, StoredFiles.BODY_ROLE, file.id(), ImageDescription.described(alt));
        }
        return testFiles.reload(file);
    }

    private ImageCopies.@Nullable CopiedImage copyOne(AdminPrincipal admin, String fileId, @Nullable String alt) {
        return copies.copy(admin, List.of(new ImageCopies.Request(fileId, alt, null)))
                .getFirst()
                .copy();
    }

    /** 사본을 만들고, 만들지 못했으면 테스트를 실패시킨다. */
    private ImageCopies.CopiedImage copied(AdminPrincipal admin, String fileId, @Nullable String alt) {
        ImageCopies.CopiedImage copy = copyOne(admin, fileId, alt);
        assertThat(copy).as("사본")
                .isNotNull();
        return Objects.requireNonNull(copy);
    }

    private static String fileColumn(String fileId, String column) {
        return FileTestSupport.db()
                .sql("SELECT coalesce(CAST(" + column + " AS text), '-') FROM kasl.file WHERE public_id = :id")
                .param("id", fileId)
                .query(String.class)
                .single();
    }

    private static List<String> variantNames(String fileId) {
        return FileTestSupport.db()
                .sql("""
                        SELECT v.name FROM kasl.file_variant v JOIN kasl.file f ON f.id = v.file_id
                         WHERE f.public_id = :id ORDER BY v.name
                        """)
                .param("id", fileId)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    @Nested
    @DisplayName("copy 테스트")
    class CopyTest {

        @Test
        @DisplayName("공개 글의 이미지로 요청한 관리자의 임시 파일(비공개, 연결 없음)을 만들고 내용(SHA-256)과 크기는 그대로다")
        void copy_publicImage_createsTemporaryCopyOwnedByRequester() {
            // Given
            StoredFile original = publicImage(newPost(), "행사장 전경");

            // When
            ImageCopies.CopiedImage copy = copied(EDITOR, original.id(), null);

            // Then
            StoredFile file = testFiles.reload(copy.file());
            assertThat(file.id()).isNotEqualTo(original.id());
            assertThat(file.storageKey()).isNotEqualTo(original.storageKey());
            assertThat(file).extracting(StoredFile::sha256, StoredFile::sizeBytes, StoredFile::width,
                    StoredFile::height, StoredFile::contentType, StoredFile::originalName, StoredFile::visibility,
                    StoredFile::uploadedBy, StoredFile::defaultAlt)
                    .containsExactly(original.sha256(), original.sizeBytes(), original.width(), original.height(),
                            original.contentType(), original.originalName(), FileVisibility.PRIVATE, EDITOR.id(),
                            null);
            assertThat(files.usages(file.id())).isEmpty();
            assertThat(fileColumn(file.id(), "slot")).isEqualTo(ImageSlots.CONTENT);
            assertThat(testFiles.stored(file)).isTrue();
        }

        @Test
        @DisplayName("폭 사본은 복사하고 공유 이미지(og) 사본은 복사하지 않는다")
        void copy_imageWithOgVariant_copiesWidthVariantsOnly() {
            // Given
            StoredFile original = publicImage(newPost(), "행사장 전경");
            List<String> widths = variantNames(original.id());
            FileTestSupport.db()
                    .sql("""
                            INSERT INTO kasl.file_variant (file_id, name, storage_key, width, height, size_bytes)
                            SELECT id, 'og-500-500', :key, 1200, 630, 10 FROM kasl.file WHERE public_id = :id
                            """)
                    .param("key", original.storageKey()
                            .replace("image.jpg", "og-500-500.jpg"))
                    .param("id", original.id())
                    .update();

            // When
            ImageCopies.CopiedImage copy = copied(EDITOR, original.id(), null);

            // Then
            assertThat(widths).isNotEmpty();
            assertThat(variantNames(copy.file()
                    .id())).containsExactlyElementsOf(widths);
            for (FileVariant variant : files.variants(copy.file()
                    .id())) {
                assertThat(store.exists(variant.storageKey())).as(variant.name())
                        .isTrue();
            }
        }

        @Test
        @DisplayName("감사 기록 file.copy에 원본 id와 SHA-256을 남기고 설명 내용은 남기지 않는다")
        void copy_success_recordsAuditWithoutDescription() {
            // Given
            StoredFile original = publicImage(newPost(), "행사장 전경");

            // When
            copied(EDITOR, original.id(), "붙여 넣은 설명");

            // Then
            assertThat(FileTestSupport.auditDetails(FileAuditAction.COPY, "source_file_id"))
                    .containsExactly(original.id());
            assertThat(FileTestSupport.auditDetails(FileAuditAction.COPY, "sha256")).containsExactly(original.sha256());
            String detail = FileTestSupport.db()
                    .sql("SELECT CAST(detail AS text) FROM kasl_audit.audit_log WHERE action = 'file.copy'")
                    .query(String.class)
                    .single();
            assertThat(detail).doesNotContain("붙여 넣은 설명")
                    .doesNotContain("행사장 전경");
        }

        @Test
        @DisplayName("원본을 지워도 사본은 남는다(사본은 원본과 독립이다)")
        void copy_originalRemoved_copySurvives() {
            // Given
            Owner source = newPost();
            StoredFile original = publicImage(source, "행사장 전경");
            ImageCopies.CopiedImage copy = copied(EDITOR, original.id(), null);
            Owner target = newPost();
            files.link(target, StoredFiles.BODY_ROLE, List.of(copy.file()
                    .id()));

            // When
            files.unlinkAll(source);

            // Then
            assertThat(files.find(original.id())).isEmpty();
            assertThat(files.find(copy.file()
                    .id())).isPresent();
            assertThat(testFiles.stored(copy.file())).isTrue();
        }

        @Test
        @DisplayName("사본은 보통의 임시 파일이다: 글에 붙이지 않으면 24시간 뒤에 지워진다")
        void copy_notLinked_expiresLikeTemporaryFile() {
            // Given
            StoredFile original = publicImage(newPost(), "행사장 전경");
            ImageCopies.CopiedImage copy = copied(EDITOR, original.id(), null);

            // When
            clock.advance(Duration.ofHours(25));
            files.purgeExpiredTemporary();

            // Then
            assertThat(files.find(copy.file()
                    .id())).isEmpty();
            assertThat(files.find(original.id())).isPresent();
        }

        @Test
        @DisplayName("거부된 항목이 있어도 나머지는 만든다. 거부는 감사에 남기지 않는다")
        void copy_mixed_copiesAllowedOnlyAndAuditsSuccessOnly() {
            // Given
            StoredFile original = publicImage(newPost(), "행사장 전경");
            String unknown = UUID.randomUUID()
                    .toString();

            // When
            List<ImageCopies.Result> results = copies.copy(EDITOR,
                    List.of(new ImageCopies.Request(unknown, null, null),
                            new ImageCopies.Request(original.id(), null, null)));

            // Then
            assertThat(results).extracting(ImageCopies.Result::sourceFileId)
                    .containsExactly(unknown, original.id());
            assertThat(results.get(0)
                    .copy()).isNull();
            assertThat(results.get(1)
                    .copy()).isNotNull();
            assertThat(FileTestSupport.auditCount(FileAuditAction.COPY)).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("거부 테스트")
    class RejectTest {

        @Test
        @DisplayName("없는 파일 id(다른 사이트의 id)는 거부한다")
        void copy_unknownId_rejected() {
            assertThat(copyOne(EDITOR, UUID.randomUUID()
                    .toString(), null)).isNull();
        }

        @Test
        @DisplayName("비공개 글(임시·숨김)의 이미지는 거부한다")
        void copy_privatePostImage_rejected() {
            // Given
            Owner owner = newPost();
            StoredFile file = testFiles.uploadImage("비공개.jpg", TestImages.jpeg(800, 600), ImageSlots.CONTENT, "설명",
                    UPLOADER_ID);
            files.link(owner, StoredFiles.BODY_ROLE, List.of(file.id()));

            // When, Then
            assertThat(copyOne(EDITOR, file.id(), null)).isNull();
            assertThat(FileTestSupport.fileCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("회원 공개 글의 이미지는 거부한다(파일이 비공개다)")
        void copy_memberOnlyPostImage_rejected() {
            // Given
            Owner owner = newPost();
            StoredFile file = testFiles.uploadImage("회원.jpg", TestImages.jpeg(800, 600), ImageSlots.CONTENT, "설명",
                    UPLOADER_ID);
            files.setOwnerVisibility(owner, OwnerVisibility.MEMBER);
            files.link(owner, StoredFiles.BODY_ROLE, List.of(file.id()));

            // When, Then
            assertThat(copyOne(EDITOR, file.id(), null)).isNull();
        }

        @Test
        @DisplayName("남이 올린 임시 파일(글에 붙지 않음)은 거부한다")
        void copy_othersTemporaryFile_rejected() {
            StoredFile file = testFiles.uploadImage("임시.jpg", TestImages.jpeg(800, 600), ImageSlots.CONTENT, null,
                    UPLOADER_ID);

            assertThat(copyOne(EDITOR, file.id(), null)).isNull();
        }

        @Test
        @DisplayName("회원이 올린 이미지(올린 관리자가 없음)는 공개 글에 있어도 거부한다")
        void copy_memberUploadedImage_rejected() {
            // Given
            Owner owner = newPost();
            StoredFile file = testFiles.uploadImage("회원이 올림.jpg", TestImages.jpeg(800, 600), ImageSlots.CONTENT,
                    "설명", null);
            files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC);
            files.link(owner, StoredFiles.BODY_ROLE, List.of(file.id()));

            // When, Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PUBLIC);
            assertThat(copyOne(EDITOR, file.id(), null)).isNull();
        }

        @Test
        @DisplayName("악성프로그램으로 격리된 이미지는 거부한다")
        void copy_quarantinedImage_rejected() {
            // Given
            StoredFile file = publicImage(newPost(), "설명");
            quarantine.quarantine(file.id(), "Eicar-Test-Signature");

            // When, Then
            assertThat(copyOne(EDITOR, file.id(), null)).isNull();
        }

        @Test
        @DisplayName("볼 권한이 없는 관리자는 공개 이미지여도 거부한다")
        void copy_adminWithoutViewPermission_rejected() {
            // Given
            StoredFile file = publicImage(newPost(), "설명");

            // When, Then
            assertThat(copyOne(STRANGER, file.id(), null)).isNull();
            assertThat(copyOne(EDITOR, file.id(), null)).isNotNull();
        }

        @Test
        @DisplayName("본문 슬롯이 아닌 슬롯(대표 이미지 등)의 이미지는 거부한다")
        void copy_otherSlotImage_rejected() {
            // Given
            Owner owner = newPost();
            StoredFile file = testFiles.uploadImage("표지.jpg", TestImages.jpeg(1600, 900), "hero", "설명",
                    UPLOADER_ID);
            files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC);
            files.link(owner, TestFileFeatures.COVER, List.of(file.id()));

            // When, Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PUBLIC);
            assertThat(copyOne(EDITOR, file.id(), null)).isNull();
        }

        @Test
        @DisplayName("문서는 거부한다")
        void copy_document_rejected() {
            // Given
            Owner owner = newPost();
            StoredFile document = testFiles.uploadDocumentAs(UPLOADER_ID);
            files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC);
            files.link(owner, "attachment", List.of(document.id()));

            // When, Then
            assertThat(copyOne(EDITOR, document.id(), null)).isNull();
        }

        @Test
        @DisplayName("지워진 이미지의 id는 거부한다")
        void copy_deletedImage_rejected() {
            // Given
            Owner owner = newPost();
            StoredFile file = publicImage(owner, "설명");
            files.unlinkAll(owner);

            // When, Then
            assertThat(copyOne(EDITOR, file.id(), null)).isNull();
        }

        @Test
        @DisplayName("다시 검사를 할 수 없거나 통과하지 못하면 거부한다")
        void copy_rescanUnavailable_rejected() {
            // Given
            StoredFile file = publicImage(newPost(), "설명");
            int before = scanner.scanned();

            // When
            scanner.unavailable(true);
            ImageCopies.@Nullable CopiedImage unavailable = copyOne(EDITOR, file.id(), null);
            scanner.unavailable(false)
                    .unscannable(true);
            ImageCopies.@Nullable CopiedImage unscannable = copyOne(EDITOR, file.id(), null);

            // Then
            assertThat(unavailable).isNull();
            assertThat(unscannable).isNull();
            assertThat(scanner.scanned()).isEqualTo(before + 2);
            assertThat(FileTestSupport.fileCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("FileCopyGuard가 막으면 거부하고, 확장점에는 원본이 연결된 글이 넘어간다")
        void copy_guardBlocks_rejected() {
            // Given
            Owner owner = newPost();
            StoredFile file = publicImage(owner, "설명");
            List<Collection<Owner>> asked = new ArrayList<>();
            ImageCopies guarded = new ImageCopies(repository, store, scanner, access, auditLog, rateLimiter,
                    transactionManager, clock, () -> List.of(owners -> {
                        asked.add(List.copyOf(owners));
                        return true;
                    }));

            // When
            List<ImageCopies.Result> results = guarded.copy(EDITOR,
                    List.of(new ImageCopies.Request(file.id(), null, null)));

            // Then
            assertThat(results.getFirst()
                    .copy()).isNull();
            assertThat(asked).containsExactly(List.of(owner));
        }

        @Test
        @DisplayName("복사하는 도중에 원본이 격리되면 넣기 직전의 다시 확인에서 거부하고 복사한 파일을 지운다")
        void copy_quarantinedDuringCopy_rejectedAndCleanedUp() throws Exception {
            // Given
            StoredFile file = publicImage(newPost(), "설명");
            MalwareScanner quarantiningScanner = new MalwareScanner() {

                @Override
                public ScanResult scan(InputStream content) {
                    // 검사하는 사이(디스크 복사 전)에 매일 밤 검사가 원본을 격리했다
                    quarantine.quarantine(file.id(), "Late-Signature");
                    return scanner.scan(content);
                }

                @Override
                public boolean testOnly() {
                    return true;
                }
            };
            ImageCopies racing = new ImageCopies(repository, store, quarantiningScanner, access, auditLog, rateLimiter,
                    transactionManager, clock, List::of);
            List<String> keysBefore = new ArrayList<>();
            store.forEach(object -> keysBefore.add(object.key()));

            // When
            List<ImageCopies.Result> results = racing.copy(EDITOR,
                    List.of(new ImageCopies.Request(file.id(), null, null)));

            // Then
            assertThat(results.getFirst()
                    .copy()).isNull();
            assertThat(FileTestSupport.fileCount()).isEqualTo(1);
            assertThat(FileTestSupport.auditCount(FileAuditAction.COPY)).isZero();
            // 복사한 보관본과 사본은 지웠다: 저장소에는 복사 전에 있던 파일만 남는다
            List<String> stored = new ArrayList<>();
            store.forEach(object -> stored.add(object.key()));
            assertThat(stored).isNotEmpty()
                    .allMatch(keysBefore::contains);
        }

        @Test
        @DisplayName("관리자별 횟수 제한을 넘으면 429이고 아무 사본도 만들지 않는다. 거부될 항목도 센다")
        void copy_overRateLimit_throwsAndCopiesNothing() {
            // Given
            StoredFile file = publicImage(newPost(), "설명");
            List<ImageCopies.Request> unknown = new ArrayList<>();
            for (int i = 0; i < ImageCopies.MAX_PER_REQUEST; i++) {
                unknown.add(new ImageCopies.Request(UUID.randomUUID()
                        .toString(), null, null));
            }
            for (int i = 0; i < ImageCopies.PER_MINUTE / ImageCopies.MAX_PER_REQUEST; i++) {
                copies.copy(EDITOR, unknown);
            }

            // When, Then
            assertThatThrownBy(() -> copyOne(EDITOR, file.id(), null))
                    .isInstanceOf(RateLimitExceededException.class);
            assertThat(FileTestSupport.fileCount()).isEqualTo(1);
            // 다른 관리자는 따로 센다
            assertThat(copyOne(STRANGER, file.id(), null)).isNull();
        }

        @Test
        @DisplayName("한 요청에 상한을 넘는 항목은 받지 않는다")
        void copy_tooManyItems_throws() {
            List<ImageCopies.Request> items = new ArrayList<>();
            for (int i = 0; i <= ImageCopies.MAX_PER_REQUEST; i++) {
                items.add(new ImageCopies.Request(UUID.randomUUID()
                        .toString(), null, null));
            }

            assertThatThrownBy(() -> copies.copy(EDITOR, items)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("설명 테스트")
    class DescriptionTest {

        @Test
        @DisplayName("복사해 온 내용의 대체 텍스트가 먼저다")
        void copy_clipboardAlt_usesClipboard() {
            // Given
            StoredFile file = publicImage(newPost(), "공개 글의 설명");

            // When
            ImageCopies.@Nullable CopiedImage copy = copies.copy(EDITOR,
                    List.of(new ImageCopies.Request(file.id(), " 붙여 넣은 설명 ", "긴 설명")))
                    .getFirst()
                    .copy();

            // Then
            assertThat(Objects.requireNonNull(copy, "사본")
                    .description()).isEqualTo(new ImageDescription(AltState.DESCRIBED, "붙여 넣은 설명", "긴 설명"));
        }

        @Test
        @DisplayName("없으면 공개 글의 설명이 하나로 정해질 때 그것을 쓴다")
        void copy_singlePublicDescription_usesIt() {
            StoredFile file = publicImage(newPost(), "공개 글의 설명");

            ImageCopies.CopiedImage copy = copied(EDITOR, file.id(), null);

            assertThat(copy.description()).isEqualTo(ImageDescription.described("공개 글의 설명"));
        }

        @Test
        @DisplayName("공개 글들의 설명이 서로 다르면 정하지 않는다")
        void copy_conflictingPublicDescriptions_leavesUndecided() {
            // Given
            Owner first = newPost();
            StoredFile file = publicImage(first, "첫 글의 설명");
            Owner second = newPost();
            files.setOwnerVisibility(second, OwnerVisibility.PUBLIC);
            files.link(second, StoredFiles.BODY_ROLE, List.of(file.id()));
            files.describe(second, StoredFiles.BODY_ROLE, file.id(), ImageDescription.described("둘째 글의 설명"));

            // When
            ImageCopies.CopiedImage copy = copied(EDITOR, file.id(), null);

            // Then
            assertThat(copy.description()).isNull();
        }

        @Test
        @DisplayName("비공개 글의 연결에 적힌 설명은 옮기지 않는다")
        void copy_privateLinkDescription_notUsed() {
            // Given
            Owner open = newPost();
            StoredFile file = publicImage(open, null);
            files.describe(open, StoredFiles.BODY_ROLE, file.id(), ImageDescription.decorative());
            Owner hidden = newPost();
            files.link(hidden, StoredFiles.BODY_ROLE, List.of(file.id()));
            files.describe(hidden, StoredFiles.BODY_ROLE, file.id(), ImageDescription.described("비공개 글의 비밀 설명"));

            // When
            ImageCopies.CopiedImage copy = copied(EDITOR, file.id(), null);

            // Then
            assertThat(copy.description()).isEqualTo(ImageDescription.decorative());
        }
    }

    @Nested
    @DisplayName("quarantineSameImages 테스트 (불법촬영물등이면 같은 sha256도 격리)")
    class QuarantineSameImagesTest {

        @Test
        @DisplayName("같은 이미지(사본)를 격리하고 평문을 지우며 풀 수 없다. 감사 기록을 남긴다")
        void quarantineSameImages_copyInOtherPost_quarantinedPermanently() {
            // Given
            Owner source = newPost();
            StoredFile original = publicImage(source, "설명");
            ImageCopies.CopiedImage copy = copied(EDITOR, original.id(), null);
            Owner other = newPost();
            files.setOwnerVisibility(other, OwnerVisibility.PUBLIC);
            files.link(other, StoredFiles.BODY_ROLE, List.of(copy.file()
                    .id()));
            files.describe(other, StoredFiles.BODY_ROLE, copy.file()
                    .id(), ImageDescription.described("설명"));
            String copyId = copy.file()
                    .id();

            // When
            List<StoredFile> quarantined = files.quarantineSameImages(source, 7L);

            // Then
            assertThat(quarantined).extracting(StoredFile::id)
                    .containsExactly(copyId);
            assertThat(fileColumn(copyId, "quarantine_reason")).isEqualTo("ILLEGAL_COPY");
            assertThat(fileColumn(copyId, "visibility")).isEqualTo("PRIVATE");
            assertThat(variantNames(copyId)).isEmpty();
            assertThat(fileColumn(original.id(), "quarantine_reason")).isEqualTo("-");
            assertThat(files.publicImages(other, StoredFiles.BODY_ROLE)).isEmpty();
            assertThat(FileTestSupport.auditDetails(FileAuditAction.QUARANTINE_SAME_IMAGE, "report_id"))
                    .containsExactly("7");
            assertThat(files.ownersOfSameImages(source)).isEmpty();
        }

        @Test
        @DisplayName("같은 이미지를 쓰는 다른 글의 목록은 격리 전에 그 글들을 보인다")
        void ownersOfSameImages_copyLinked_listsOtherPost() {
            // Given
            Owner source = newPost();
            StoredFile original = publicImage(source, "설명");
            ImageCopies.CopiedImage copy = copied(EDITOR, original.id(), null);
            Owner other = newPost();
            files.link(other, StoredFiles.BODY_ROLE, List.of(copy.file()
                    .id()));

            // When, Then
            assertThat(files.ownersOfSameImages(source)).containsExactly(other);
        }
    }

    @Nested
    @DisplayName("API 테스트")
    class ApiTest {

        private static final String PATH = "/api/admin/files/images/copies";

        @Test
        @DisplayName("만든 사본은 새 id와 미리 채울 설명을, 거부한 항목은 원본 id와 빈 값만 준다")
        void post_mixed_returnsCopyAndBareRejection() {
            // Given
            StoredFile original = publicImage(newPost(), "공개 글의 설명");
            AdminBrowser admin = admins.loginWith(TestAdminFeatures.MENU + ":VIEW");
            String unknown = UUID.randomUUID()
                    .toString();

            // When
            MockHttpServletResponse response = admin.postJson(PATH, "{\"items\":[{\"fileId\":\"" + original.id()
                    + "\"},{\"fileId\":\"" + unknown + "\",\"alt\":\"설명\"}]}");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            JsonNode items = admin.json(response)
                    .get("items");
            JsonNode copy = items.get(0)
                    .get("copy");
            assertThat(copy.get("fileId")
                    .asString()).isNotEqualTo(original.id());
            assertThat(copy.get("altState")
                    .asString()).isEqualTo("DESCRIBED");
            assertThat(copy.get("alt")
                    .asString()).isEqualTo("공개 글의 설명");
            assertThat(items.get(1)
                    .get("sourceFileId")
                    .asString()).isEqualTo(unknown);
            assertThat(items.get(1)
                    .get("copy")
                    .isNull()).isTrue();
            assertThat(items.get(1)
                    .propertyNames()).containsExactlyInAnyOrder("sourceFileId", "copy");
        }

        @Test
        @DisplayName("한 요청에 상한을 넘는 항목은 400이다")
        void post_tooManyItems_returns400() {
            AdminBrowser admin = admins.loginWith(TestAdminFeatures.MENU + ":VIEW");
            StringBuilder body = new StringBuilder("{\"items\":[");
            for (int i = 0; i <= ImageCopies.MAX_PER_REQUEST; i++) {
                body.append(i == 0 ? "" : ",")
                        .append("{\"fileId\":\"a")
                        .append(i)
                        .append("\"}");
            }
            body.append("]}");

            assertThat(admin.postJson(PATH, body.toString())
                    .getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("로그인하지 않으면 401이다")
        void post_anonymous_returns401() {
            assertThat(admins.newBrowser()
                    .postJson(PATH, "{\"items\":[{\"fileId\":\"a\"}]}")
                    .getStatus()).isEqualTo(401);
        }
    }
}
