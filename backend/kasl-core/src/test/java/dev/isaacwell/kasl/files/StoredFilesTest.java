package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.internal.FileAuditAction;
import dev.isaacwell.kasl.files.internal.FilePurgeJobs;
import dev.isaacwell.kasl.files.internal.StorageKeys;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RecordingCachePurger;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestFileFeatures;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 파일의 생애주기와 공개 상태.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class StoredFilesTest {

    private static final Owner POST = Owner.of(TestFileFeatures.POST, 1);

    private static final Owner OTHER_POST = Owner.of(TestFileFeatures.POST, 2);

    private static final String ROLE = "attachment";

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private FilePurgeJobs purgeJobs;

    @Autowired
    private MediaUrls mediaUrls;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private RecordingCachePurger purger;

    @Autowired
    private MutableClock clock;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanUp() {
        FileTestSupport.cleanUp();
        clock.reset();
        purger.clear();
    }

    private List<String> linkedIds(Owner owner) {
        return files.links(owner, ROLE)
                .stream()
                .map(link -> link.file()
                        .id())
                .toList();
    }

    /** 이미지 종류의 파일 행을 직접 만든다(이미지 올리기는 이미지 처리 단계가 있어야 한다). 저장소에는 내용이 없다. */
    private static String createImageRow(@Nullable String defaultAlt) {
        String id = StorageKeys.newFileId();
        FileTestSupport.db()
                .sql("""
                        INSERT INTO kasl.file (public_id, kind, storage_key, original_name, content_type, size_bytes,
                                               sha256, width, height, default_alt, created_at)
                        VALUES (:id, 'IMAGE', :key, 'photo.jpg', 'image/jpeg', 10, 'x', 100, 50, :alt,
                                '2026-01-01T00:00:00Z')
                        """)
                .param("id", id)
                .param("key", "2026/01/" + id + "/image.jpg")
                .param("alt", defaultAlt)
                .update();
        return id;
    }

    @Nested
    @DisplayName("link 테스트")
    class LinkTest {

        @Test
        @DisplayName("올린 파일을 글에 연결하면 그 글의 파일로 조회된다")
        void link_uploadedFile_linksToOwner() {
            // Given
            StoredFile file = testFiles.uploadDocument();

            // When
            files.link(POST, ROLE, List.of(file.id()));

            // Then
            assertThat(linkedIds(POST)).containsExactly(file.id());
        }

        @Test
        @DisplayName("비공개 글에 연결한 파일은 비공개다")
        void link_toPrivateOwner_keepsFilePrivate() {
            // Given
            StoredFile file = testFiles.uploadDocument();

            // When
            files.link(POST, ROLE, List.of(file.id()));

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PRIVATE);
        }

        @Test
        @DisplayName("이미 공개된 글에 붙인 파일은 바로 공개된다")
        void link_toPublicOwner_makesFilePublic() {
            // Given
            StoredFile file = testFiles.uploadDocument();
            files.setOwnerVisibility(POST, OwnerVisibility.PUBLIC);

            // When
            files.link(POST, ROLE, List.of(file.id()));

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PUBLIC);
        }

        @Test
        @DisplayName("목록의 순서대로 연결 순서를 맞춘다")
        void link_reordered_updatesSortOrder() {
            // Given
            StoredFile first = testFiles.uploadDocument();
            StoredFile second = testFiles.uploadDocument();
            files.link(POST, ROLE, List.of(first.id(), second.id()));

            // When
            files.link(POST, ROLE, List.of(second.id(), first.id()));

            // Then
            assertThat(linkedIds(POST)).containsExactly(second.id(), first.id());
        }

        @Test
        @DisplayName("남아 있는 연결의 설명은 다시 연결해도 그대로다(바뀐 연결만 반영)")
        void link_keptFile_preservesDescription() {
            // Given
            String image = createImageRow(null);
            files.link(POST, ROLE, List.of(image));
            files.describe(POST, ROLE, image, ImageDescription.described("행사 사진"));
            StoredFile added = testFiles.uploadDocument();

            // When
            files.link(POST, ROLE, List.of(image, added.id()));

            // Then
            assertThat(files.links(POST, ROLE)
                    .getFirst()
                    .altText()).isEqualTo("행사 사진");
        }

        @Test
        @DisplayName("목록에서 빠진 파일은 연결을 풀고, 다른 글이 쓰지 않으면 파일 행을 지운다")
        void link_removedFile_deletesFileRow() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);

            // When
            files.link(POST, ROLE, List.of());

            // Then
            assertThat(files.find(file.id())).isEmpty();
        }

        @Test
        @DisplayName("마지막 연결이 풀린 파일은 커밋 직후 디스크에서 지운다")
        void link_removedFile_deletesFromStoreAfterCommit() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);

            // When
            files.link(POST, ROLE, List.of());

            // Then
            assertThat(testFiles.stored(file)).isFalse();
        }

        @Test
        @DisplayName("공개였던 파일을 지우면 그 주소를 캐시에서 지운다")
        void link_removedPublicFile_purgesCache() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            files.link(POST, ROLE, List.of());

            // Then
            assertThat(purger.urls()).containsExactly(mediaUrls.url(file.storageKey()));
        }

        @Test
        @DisplayName("공개된 적 없는 파일을 지울 때는 캐시 퍼지를 부르지 않는다")
        void link_removedPrivateFile_doesNotPurgeCache() {
            // Given
            testFiles.uploadAndLink(POST, ROLE);

            // When
            files.link(POST, ROLE, List.of());

            // Then
            assertThat(purger.urls()).isEmpty();
        }

        @Test
        @DisplayName("글 저장이 되돌려지면 연결 해제도 되돌려지고 파일은 디스크에 그대로 남는다")
        void link_transactionRolledBack_keepsFileOnDisk() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);

            // When
            transaction.executeWithoutResult(status -> {
                files.link(POST, ROLE, List.of());
                status.setRollbackOnly();
            });

            // Then
            assertThat(List.of(testFiles.stored(file), linkedIds(POST).contains(file.id()),
                    FileTestSupport.purgeJobCount() == 0)).containsExactly(true, true, true);
        }

        @Test
        @DisplayName("여러 글이 쓰는 파일은 한 글에서 빼도 지워지지 않는다")
        void link_fileUsedByAnotherOwner_keepsFile() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            files.link(OTHER_POST, ROLE, List.of(file.id()));

            // When
            files.link(POST, ROLE, List.of());

            // Then
            assertThat(List.of(files.find(file.id())
                    .isPresent(), testFiles.stored(file))).containsExactly(true, true);
        }

        @Test
        @DisplayName("여러 글이 쓰는 파일은 연결이 모두 풀려야 지워진다")
        void link_lastOwnerRemoved_deletesFile() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            files.link(OTHER_POST, ROLE, List.of(file.id()));
            files.link(POST, ROLE, List.of());

            // When
            files.link(OTHER_POST, ROLE, List.of());

            // Then
            assertThat(List.of(files.find(file.id())
                    .isPresent(), testFiles.stored(file))).containsExactly(false, false);
        }

        @Test
        @DisplayName("파일 삭제는 사유와 함께 감사 로그에 남는다")
        void link_removedFile_recordsDeleteAudit() {
            // Given
            testFiles.uploadAndLink(POST, ROLE);

            // When
            files.link(POST, ROLE, List.of());

            // Then
            assertThat(FileTestSupport.auditDetails(FileAuditAction.DELETE, "reason")).containsExactly("unlinked");
        }

        @Test
        @DisplayName("기본 설명이 있는 이미지는 새 연결이 그 설명으로 시작한다")
        void link_imageWithDefaultAlt_startsDescribed() {
            // Given
            String image = createImageRow("단체 사진");

            // When
            files.link(POST, ROLE, List.of(image));

            // Then
            assertThat(files.links(POST, ROLE)
                    .getFirst()).extracting(FileLink::altState, FileLink::altText)
                    .containsExactly(AltState.DESCRIBED, "단체 사진");
        }

        @Test
        @DisplayName("없는 파일 id를 연결하려 하면 입력 오류다")
        void link_unknownFile_fails() {
            // Given
            List<String> fileIds = List.of(StorageKeys.newFileId());

            // When & Then
            assertThatThrownBy(() -> files.link(POST, ROLE, fileIds)).isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("등록하지 않은 소유자 종류로는 연결할 수 없다")
        void link_unregisteredOwnerType_fails() {
            // Given
            StoredFile file = testFiles.uploadDocument();
            Owner unknown = Owner.of("not-registered", 1);

            // When & Then
            assertThatThrownBy(() -> files.link(unknown, ROLE, List.of(file.id())))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("FileOwnerType");
        }
    }

    @Nested
    @DisplayName("unlinkAll 테스트")
    class UnlinkAllTest {

        @Test
        @DisplayName("글의 모든 자리의 연결을 풀고 다른 글이 쓰지 않는 파일을 지운다")
        void unlinkAll_ownerWithFiles_deletesUnusedFiles() {
            // Given
            StoredFile attachment = testFiles.uploadAndLink(POST, ROLE);
            StoredFile cover = testFiles.uploadAndLink(POST, "cover");

            // When
            files.unlinkAll(POST);

            // Then
            assertThat(List.of(files.find(attachment.id())
                    .isPresent(),
                    files.find(cover.id())
                            .isPresent()))
                    .containsExactly(false, false);
        }

        @Test
        @DisplayName("다른 글도 쓰는 파일은 남기고, 공개 글이 더는 쓰지 않으면 비공개로 바꾼다")
        void unlinkAll_fileSharedWithPrivateOwner_becomesPrivate() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            files.link(OTHER_POST, ROLE, List.of(file.id()));

            // When
            files.unlinkAll(POST);

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PRIVATE);
        }
    }

    @Nested
    @DisplayName("setOwnerVisibility 테스트")
    class SetOwnerVisibilityTest {

        @Test
        @DisplayName("글을 공개하면 연결된 파일이 공개된다")
        void setOwnerVisibility_public_makesLinkedFilesPublic() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);

            // When
            files.setOwnerVisibility(POST, OwnerVisibility.PUBLIC);

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PUBLIC);
        }

        @Test
        @DisplayName("공개 글에 하나라도 연결돼 있으면 다른 글을 숨겨도 공개다")
        void setOwnerVisibility_oneOwnerStillPublic_keepsFilePublic() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            files.setOwnerVisibility(OTHER_POST, OwnerVisibility.PUBLIC);
            files.link(OTHER_POST, ROLE, List.of(file.id()));

            // When
            files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PUBLIC);
        }

        @Test
        @DisplayName("연결된 글이 모두 비공개가 되면 파일도 비공개가 된다")
        void setOwnerVisibility_allOwnersPrivate_makesFilePrivate() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PRIVATE);
        }

        @Test
        @DisplayName("공개에서 비공개가 된 파일은 커밋 뒤에 캐시에서 지운다")
        void setOwnerVisibility_publicToPrivate_purgesCache() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);

            // Then
            assertThat(purger.urls()).containsExactly(mediaUrls.url(file.storageKey()));
        }

        @Test
        @DisplayName("비공개로 바꿔도 파일은 디스크에서 지우지 않는다(위치는 그대로, DB 값으로 판단)")
        void setOwnerVisibility_publicToPrivate_keepsFileOnDisk() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);

            // When
            files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);

            // Then
            assertThat(testFiles.stored(file)).isTrue();
        }

        @Test
        @DisplayName("회원 공개 글에 연결된 파일은 공개로 보지 않는다")
        void setOwnerVisibility_member_keepsFilePrivate() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);

            // When
            files.setOwnerVisibility(POST, OwnerVisibility.MEMBER);

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PRIVATE);
        }

        @Test
        @DisplayName("퍼지가 실패하면 할 일이 대기열에 남는다")
        void setOwnerVisibility_purgeFails_keepsJobPending() {
            // Given
            testFiles.uploadPublic(POST, ROLE);
            purger.failing(true);

            // When
            files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);

            // Then
            assertThat(FileTestSupport.purgeJobs()).containsExactly(1);
        }
    }

    @Nested
    @DisplayName("runPending 테스트")
    class RunPendingTest {

        @Test
        @DisplayName("실패한 퍼지는 1분이 지나기 전에는 다시 시도하지 않는다")
        void runPending_beforeRetryInterval_doesNothing() {
            // Given
            testFiles.uploadPublic(POST, ROLE);
            purger.failing(true);
            files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);
            purger.failing(false);

            // When
            int done = purgeJobs.runPending();

            // Then
            assertThat(done).isZero();
        }

        @Test
        @DisplayName("1분 뒤 다시 시도해 성공하면 주소를 지우고 할 일을 없앤다")
        void runPending_afterRetryInterval_purgesAndRemovesJob() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            purger.failing(true);
            files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);
            purger.failing(false);
            clock.advance(Duration.ofMinutes(1));

            // When
            purgeJobs.runPending();

            // Then
            assertThat(List.of(purger.urls(), FileTestSupport.purgeJobs()))
                    .containsExactly(List.of(mediaUrls.url(file.storageKey())), List.of());
        }

        @Test
        @DisplayName("계속 실패하면 시도 횟수만 늘리고 다음 차례를 기다린다")
        void runPending_stillFailing_incrementsAttempts() {
            // Given
            testFiles.uploadPublic(POST, ROLE);
            purger.failing(true);
            files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);
            clock.advance(Duration.ofMinutes(1));

            // When
            purgeJobs.runPending();

            // Then
            assertThat(FileTestSupport.purgeJobs()).containsExactly(2);
        }

        @Test
        @DisplayName("하루 동안 실패해도 포기하지 않고, 원인을 고치면 한 시간 안에 저절로 지운다")
        void runPending_failedForADay_retriesHourly() {
            // Given
            StoredFile file = testFiles.uploadPublic(POST, ROLE);
            purger.failing(true);
            files.setOwnerVisibility(POST, OwnerVisibility.PRIVATE);
            FileTestSupport.db()
                    .sql("UPDATE kasl.file_purge_job SET attempts = :attempts")
                    .param("attempts", FilePurgeJobs.FAST_ATTEMPTS - 1)
                    .update();
            clock.advance(Duration.ofDays(1));
            purgeJobs.runPending();
            purger.failing(false);

            // When
            clock.advance(Duration.ofMinutes(59));
            int tooEarly = purgeJobs.runPending();
            clock.advance(Duration.ofMinutes(1));
            int done = purgeJobs.runPending();

            // Then
            assertThat(tooEarly + " " + done).isEqualTo("0 1");
            assertThat(purger.urls()).containsExactly(mediaUrls.url(file.storageKey()));
        }
    }

    @Nested
    @DisplayName("purgeExpiredTemporary 테스트")
    class PurgeExpiredTemporaryTest {

        @Test
        @DisplayName("임시 상태로 24시간이 지난 파일을 DB와 디스크에서 지운다")
        void purgeExpiredTemporary_after24Hours_deletesFile() {
            // Given
            StoredFile file = testFiles.uploadDocument();
            clock.advance(Duration.ofHours(24)
                    .plusSeconds(1));

            // When
            files.purgeExpiredTemporary();

            // Then
            assertThat(List.of(files.find(file.id())
                    .isPresent(), testFiles.stored(file))).containsExactly(false, false);
        }

        @Test
        @DisplayName("24시간이 지나지 않은 임시 파일은 남긴다")
        void purgeExpiredTemporary_before24Hours_keepsFile() {
            // Given
            StoredFile file = testFiles.uploadDocument();
            clock.advance(Duration.ofHours(23));

            // When
            int deleted = files.purgeExpiredTemporary();

            // Then
            assertThat(List.of(deleted, files.find(file.id())
                    .isPresent() ? 1 : 0)).containsExactly(0, 1);
        }

        @Test
        @DisplayName("글에 연결된 파일은 오래돼도 지우지 않는다")
        void purgeExpiredTemporary_linkedFile_keepsFile() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);
            clock.advance(Duration.ofDays(30));

            // When
            files.purgeExpiredTemporary();

            // Then
            assertThat(files.find(file.id())).isPresent();
        }
    }

    @Nested
    @DisplayName("deleteTemporary 테스트")
    class DeleteTemporaryTest {

        @Test
        @DisplayName("연결하지 않은 임시 파일을 지운다")
        void deleteTemporary_unlinkedFile_deletesFile() {
            // Given
            StoredFile file = testFiles.uploadDocument();

            // When
            files.deleteTemporary(file.id());

            // Then
            assertThat(List.of(files.find(file.id())
                    .isPresent(), testFiles.stored(file))).containsExactly(false, false);
        }

        @Test
        @DisplayName("글에 연결된 파일은 이 방법으로 지울 수 없다")
        void deleteTemporary_linkedFile_fails() {
            // Given
            StoredFile file = testFiles.uploadAndLink(POST, ROLE);

            // When & Then
            assertThatThrownBy(() -> files.deleteTemporary(file.id())).isInstanceOf(ConflictException.class);
        }
    }

    @Nested
    @DisplayName("describe 테스트")
    class DescribeTest {

        @Test
        @DisplayName("연결마다 설명을 따로 갖는다: 같은 이미지가 한 글에서는 장식용이고 다른 글에서는 설명이 있다")
        void describe_sameImageInTwoOwners_keepsSeparateDescriptions() {
            // Given
            String image = createImageRow(null);
            files.link(POST, ROLE, List.of(image));
            files.link(OTHER_POST, ROLE, List.of(image));
            files.describe(POST, ROLE, image, ImageDescription.decorative());

            // When
            files.describe(OTHER_POST, ROLE, image, ImageDescription.described("회장 인사말 사진"));

            // Then
            assertThat(List.of(files.links(POST, ROLE)
                    .getFirst()
                    .altState(),
                    files.links(OTHER_POST, ROLE)
                            .getFirst()
                            .altState()))
                    .containsExactly(AltState.DECORATIVE, AltState.DESCRIBED);
        }

        @Test
        @DisplayName("설명 변경은 감사 로그에 남는다(누가 설명을 썼는지)")
        void describe_linkedImage_recordsAudit() {
            // Given
            String image = createImageRow(null);
            files.link(POST, ROLE, List.of(image));

            // When
            files.describe(POST, ROLE, image, ImageDescription.described("행사 사진"));

            // Then
            assertThat(FileTestSupport.auditDetails(FileAuditAction.DESCRIPTION_CHANGE, "alt_state"))
                    .containsExactly("DESCRIBED");
        }

        @Test
        @DisplayName("이미 공개된 글의 이미지는 설명 요청 상태로 바꿀 수 없다")
        void describe_requestedOnPublicOwner_fails() {
            // Given
            String image = createImageRow("사진");
            files.link(POST, ROLE, List.of(image));
            files.setOwnerVisibility(POST, OwnerVisibility.PUBLIC);

            // When & Then
            assertThatThrownBy(() -> files.describe(POST, ROLE, image, ImageDescription.requested()))
                    .isInstanceOf(DescriptionRequiredException.class);
        }
    }

    @Nested
    @DisplayName("descriptionGaps 테스트")
    class DescriptionGapsTest {

        @Test
        @DisplayName("설명 요청 상태의 이미지와 아직 정하지 않은 이미지를 따로 센다")
        void descriptionGaps_requestedAndUndecided_countsBoth() {
            // Given
            String requested = createImageRow(null);
            String undecided = createImageRow(null);
            String described = createImageRow("사진");
            files.link(POST, ROLE, List.of(requested, undecided, described));
            files.describe(POST, ROLE, requested, ImageDescription.requested());

            // When
            DescriptionGaps gaps = files.descriptionGaps(POST);

            // Then
            assertThat(gaps).isEqualTo(new DescriptionGaps(1, 1));
        }

        @Test
        @DisplayName("문서 첨부는 설명이 없어도 공개를 막지 않는다")
        void descriptionGaps_documentsOnly_doesNotBlock() {
            // Given
            testFiles.uploadAndLink(POST, ROLE);

            // When
            DescriptionGaps gaps = files.descriptionGaps(POST);

            // Then
            assertThat(gaps.blocksPublishing()).isFalse();
        }
    }

    @Nested
    @DisplayName("findRequestedDescriptions 테스트")
    class FindRequestedDescriptionsTest {

        @Test
        @DisplayName("설명 요청 상태의 이미지가 연결된 글만 그 이미지 수와 함께 찾는다")
        void findRequestedDescriptions_mixedOwners_returnsOnlyRequested() {
            // Given
            String requested = createImageRow(null);
            String described = createImageRow("사진");
            files.link(POST, ROLE, List.of(requested));
            files.link(OTHER_POST, ROLE, List.of(described));
            files.describe(POST, ROLE, requested, ImageDescription.requested());

            // When
            List<RequestedDescriptions> found = files.findRequestedDescriptions();

            // Then
            assertThat(found).containsExactly(new RequestedDescriptions(POST, 1));
        }
    }

    @Nested
    @DisplayName("setFocalPoint 테스트")
    class SetFocalPointTest {

        @Test
        @DisplayName("연결에 기준점을 저장한다")
        void setFocalPoint_linkedImage_storesPoint() {
            // Given
            String image = createImageRow("사진");
            files.link(POST, "cover", List.of(image));

            // When
            files.setFocalPoint(POST, "cover", image, new BigDecimal("0.5"), new BigDecimal("0.25"));

            // Then
            assertThat(files.links(POST, "cover")
                    .getFirst()).extracting(FileLink::focalX, FileLink::focalY)
                    .containsExactly(new BigDecimal("0.500"), new BigDecimal("0.250"));
        }

        @Test
        @DisplayName("0~1 밖의 기준점은 받지 않는다")
        void setFocalPoint_outOfRange_fails() {
            // Given
            String image = createImageRow("사진");
            files.link(POST, "cover", List.of(image));

            // When & Then
            assertThatThrownBy(
                    () -> files.setFocalPoint(POST, "cover", image, new BigDecimal("1.5"), new BigDecimal("0.5")))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
