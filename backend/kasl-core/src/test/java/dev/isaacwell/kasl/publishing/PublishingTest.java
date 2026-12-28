package dev.isaacwell.kasl.publishing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.DescriptionRequiredException;
import dev.isaacwell.kasl.files.FileVisibility;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.ImageDescription;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.publishing.internal.ScheduledPublisher;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 공개 상태 변경과 예약 공개.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PublishingTest {

    private static final String COVER = "cover";

    @Autowired
    private Publishing publishing;

    @Autowired
    private ScheduledPublisher scheduledPublisher;

    @Autowired
    private ContentTypes contentTypes;

    @Autowired
    private TestArticles articles;

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private MutableClock clock;

    @Autowired
    private FakeImageProcessor imaging;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        imaging.reset();
        clock.reset();
    }

    /** 설명이 있는 이미지를 글의 대표 이미지 자리에 붙인다. */
    private StoredFile linkDescribedImage(long id) {
        StoredFile file = testFiles.uploadImage("사진.jpg", TestImages.jpeg(800, 600), "content", "행사장 전경", null);
        files.link(TestArticles.owner(id), COVER, List.of(file.id()));
        return file;
    }

    /** 설명 상태를 정하지 않은 이미지를 글에 붙인다. */
    private StoredFile linkUndescribedImage(long id) {
        StoredFile file = testFiles.uploadImage("사진.jpg", TestImages.jpeg(800, 600), "content", null, null);
        files.link(TestArticles.owner(id), COVER, List.of(file.id()));
        return file;
    }

    private void publish(long id) {
        articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
    }

    @Nested
    @DisplayName("change 테스트")
    class ChangeTest {

        @Test
        @DisplayName("공개하면 상태가 공개가 되고 게시 시각이 지금으로 적힌다")
        void change_toPublished_setsStatusAndPublishedAt() {
            // Given
            long id = articles.create("공지");

            // When
            publish(id);

            // Then
            assertThat(articles.get(id)).extracting(Publishable::getStatus, Publishable::getPublishedAt)
                    .containsExactly(PublishStatus.PUBLISHED, MutableClock.INITIAL);
        }

        @Test
        @DisplayName("공개하면 연결된 파일이 공개된다")
        void change_toPublished_makesFilesPublic() {
            // Given
            long id = articles.create("공지");
            StoredFile file = linkDescribedImage(id);

            // When
            publish(id);

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PUBLIC);
        }

        @Test
        @DisplayName("설명을 정하지 않은 이미지가 있으면 공개를 거부하고 그 수를 알린다")
        void change_toPublishedWithUndescribedImage_isRejected() {
            // Given
            long id = articles.create("공지");
            linkUndescribedImage(id);

            // When, Then
            assertThatThrownBy(() -> publish(id)).isInstanceOf(DescriptionRequiredException.class)
                    .extracting(e -> ((DescriptionRequiredException) e).count())
                    .isEqualTo(1);
        }

        @Test
        @DisplayName("공개가 거부되면 글은 임시 그대로다")
        void change_rejectedPublish_leavesDraft() {
            // Given
            long id = articles.create("공지");
            linkUndescribedImage(id);

            // When
            try {
                publish(id);
            } catch (DescriptionRequiredException expected) {
                // 거부된다.
            }

            // Then
            assertThat(TestArticles.statusInDb(id)).isEqualTo("DRAFT");
        }

        @Test
        @DisplayName("설명 요청 이미지가 있어도 공개를 거부한다")
        void change_toPublishedWithRequestedImage_isRejected() {
            // Given
            long id = articles.create("공지");
            StoredFile file = linkUndescribedImage(id);
            files.describe(TestArticles.owner(id), COVER, file.id(), ImageDescription.requested());

            // When, Then
            assertThatThrownBy(() -> publish(id)).isInstanceOf(DescriptionRequiredException.class);
        }

        @Test
        @DisplayName("공개한 글을 숨기면 파일이 비공개가 된다")
        void change_publishedToHidden_makesFilesPrivate() {
            // Given
            long id = articles.create("공지");
            StoredFile file = linkDescribedImage(id);
            publish(id);

            // When
            articles.with(id, article -> publishing.change(article, PublishStatus.HIDDEN));

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PRIVATE);
        }

        @Test
        @DisplayName("숨겼다가 다시 공개해도 처음 게시 시각이 남는다")
        void change_republish_keepsFirstPublishedAt() {
            // Given
            long id = articles.create("공지");
            publish(id);
            articles.with(id, article -> publishing.change(article, PublishStatus.HIDDEN));
            clock.advance(Duration.ofDays(3));

            // When
            publish(id);

            // Then
            assertThat(articles.get(id)
                    .getPublishedAt()).isEqualTo(MutableClock.INITIAL);
        }

        @Test
        @DisplayName("공개와 공개 해제는 감사 로그에 남는다")
        void change_publishAndHide_areAudited() {
            // Given
            long id = articles.create("공지");

            // When
            publish(id);
            articles.with(id, article -> publishing.change(article, PublishStatus.HIDDEN));

            // Then
            assertThat(List.of(TestArticles.auditCount("content.publish", id),
                    TestArticles.auditCount("content.unpublish", id))).containsExactly(1, 1);
        }

        @Test
        @DisplayName("이미 그 상태면 아무것도 남기지 않는다")
        void change_sameStatus_doesNothing() {
            // Given
            long id = articles.create("공지");
            publish(id);

            // When
            publish(id);

            // Then
            assertThat(TestArticles.auditCount("content.publish", id)).isEqualTo(1);
        }

        @Test
        @DisplayName("예약 상태는 change로 걸 수 없다(시각이 필요하다)")
        void change_toScheduled_isNotAllowed() {
            // Given
            long id = articles.create("공지");

            // When, Then
            assertThatThrownBy(
                    () -> articles.with(id, article -> publishing.change(article, PublishStatus.SCHEDULED)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("schedule 테스트")
    class ScheduleTest {

        @Test
        @DisplayName("예약하면 예약 상태가 되고 파일은 비공개로 남는다")
        void schedule_futureTime_keepsFilesPrivate() {
            // Given
            long id = articles.create("공지");
            StoredFile file = linkDescribedImage(id);
            Instant publishAt = clock.instant()
                    .plus(Duration.ofHours(2));

            // When
            articles.with(id, article -> publishing.schedule(article, publishAt));

            // Then
            assertThat(List.of(String.valueOf(TestArticles.statusInDb(id)), testFiles.reload(file)
                    .visibility()
                    .name())).containsExactly("SCHEDULED", "PRIVATE");
        }

        @Test
        @DisplayName("지난 시각으로는 예약할 수 없다")
        void schedule_pastTime_isRejected() {
            // Given
            long id = articles.create("공지");
            Instant past = clock.instant()
                    .minusSeconds(1);

            // When, Then
            assertThatThrownBy(() -> articles.with(id, article -> publishing.schedule(article, past)))
                    .isInstanceOf(InvalidInputException.class);
        }
    }

    @Nested
    @DisplayName("apply 테스트")
    class ApplyTest {

        @Test
        @DisplayName("화면이 읽은 버전이 지금과 다르면 409다")
        void apply_staleVersion_isConflict() {
            // Given
            long id = articles.create("공지");
            PublishStatusRequest request = new PublishStatusRequest(PublishStatus.PUBLISHED, null, 99);

            // When, Then
            assertThatThrownBy(() -> articles.with(id, article -> publishing.apply(article, request)))
                    .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("예약 요청에 시각이 없으면 거부한다")
        void apply_scheduleWithoutTime_isRejected() {
            // Given
            long id = articles.create("공지");
            PublishStatusRequest request = new PublishStatusRequest(PublishStatus.SCHEDULED, null, 0);

            // When, Then
            assertThatThrownBy(() -> articles.with(id, article -> publishing.apply(article, request)))
                    .isInstanceOf(InvalidInputException.class);
        }
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("공개 중인 글에 설명 없는 이미지가 생겼으면 거부한다")
        void verify_publishedWithUndescribedImage_isRejected() {
            // Given
            long id = articles.create("공지");
            publish(id);
            linkUndescribedImage(id);

            // When, Then
            assertThatThrownBy(() -> articles.with(id, publishing::verify))
                    .isInstanceOf(DescriptionRequiredException.class);
        }
    }

    @Nested
    @DisplayName("publishIfDue 테스트")
    class PublishIfDueTest {

        @Test
        @DisplayName("예약 목록을 읽은 뒤 휴지통으로 간 글은 예약 시각이 지났어도 공개하지 않는다")
        void publishIfDue_trashedAfterListing_doesNotPublish() {
            // Given: 예약 상태가 남은 채 휴지통 표시가 붙은 글(복원 뒤 다시 적용, 직접 고친 행 등)
            long id = articles.create("공지");
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofHours(1))));
            clock.advance(Duration.ofHours(2));
            TestArticles.db()
                    .sql("UPDATE site.test_article SET deleted_at = now() WHERE id = :id")
                    .param("id", id)
                    .update();

            // When
            boolean published = scheduledPublisher.publishIfDue(contentTypes.find(TestContentFeatures.ARTICLE)
                    .orElseThrow(), id);

            // Then
            assertThat(List.of(published, String.valueOf(TestArticles.statusInDb(id))))
                    .containsExactly(false, "SCHEDULED");
        }
    }

    @Nested
    @DisplayName("publishDue 테스트")
    class PublishDueTest {

        @Test
        @DisplayName("예약 시각 전에는 공개하지 않는다")
        void publishDue_beforeScheduledTime_publishesNothing() {
            // Given
            long id = articles.create("공지");
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofHours(2))));
            clock.advance(Duration.ofHours(1));

            // When
            int published = scheduledPublisher.publishDue();

            // Then
            assertThat(published).isZero();
        }

        @Test
        @DisplayName("예약 시각이 되면 공개하고 파일도 공개된다")
        void publishDue_atScheduledTime_publishesPostAndFiles() {
            // Given
            long id = articles.create("공지");
            StoredFile file = linkDescribedImage(id);
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofHours(2))));
            clock.advance(Duration.ofHours(2));

            // When
            scheduledPublisher.publishDue();

            // Then
            assertThat(List.of(String.valueOf(TestArticles.statusInDb(id)), testFiles.reload(file)
                    .visibility()
                    .name())).containsExactly("PUBLISHED", "PUBLIC");
        }

        @Test
        @DisplayName("설명 없는 이미지가 있으면 공개하지 않고 막힌 예약으로 남긴다")
        void publishDue_withUndescribedImage_recordsBlockedSchedule() {
            // Given
            long id = articles.create("공지");
            linkUndescribedImage(id);
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofHours(2))));
            clock.advance(Duration.ofHours(3));

            // When
            scheduledPublisher.publishDue();

            // Then
            assertThat(publishing.blockedSchedules()).singleElement()
                    .extracting(BlockedSchedule::type, BlockedSchedule::id, BlockedSchedule::imageCount)
                    .containsExactly(TestContentFeatures.ARTICLE, id, 1);
        }

        @Test
        @DisplayName("막힌 예약은 여러 번 돌아도 감사 로그에 한 번만 남는다")
        void publishDue_blockedTwice_isAuditedOnce() {
            // Given
            long id = articles.create("공지");
            linkUndescribedImage(id);
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofHours(2))));
            clock.advance(Duration.ofHours(3));

            // When
            scheduledPublisher.publishDue();
            scheduledPublisher.publishDue();

            // Then
            assertThat(TestArticles.auditCount("content.schedule.blocked", id)).isEqualTo(1);
        }

        @Test
        @DisplayName("막힌 예약은 설명을 채우면 다음 실행에서 공개되고 기록이 지워진다")
        void publishDue_afterDescriptionFilled_publishesAndClearsBlocked() {
            // Given
            long id = articles.create("공지");
            StoredFile file = linkUndescribedImage(id);
            articles.with(id, article -> publishing.schedule(article, clock.instant()
                    .plus(Duration.ofHours(2))));
            clock.advance(Duration.ofHours(3));
            scheduledPublisher.publishDue();
            files.describe(TestArticles.owner(id), COVER, file.id(), ImageDescription.decorative());

            // When
            scheduledPublisher.publishDue();

            // Then
            List<Object> state = List.of(String.valueOf(TestArticles.statusInDb(id)), publishing.blockedSchedules()
                    .size());
            assertThat(state).containsExactly("PUBLISHED", 0);
        }
    }
}
