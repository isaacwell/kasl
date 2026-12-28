package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

@KaslIntegrationTest(classes = TestApplication.class)
class BaseEntityTest {

    @Autowired
    private TestNoteRepository repository;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private static Long idOf(TestNote note) {
        return Objects.requireNonNull(note.getId());
    }

    @Nested
    @DisplayName("저장 테스트")
    class SaveTest {

        @Test
        @DisplayName("처음 저장하면 생성 시각이 DB 시각이 아니라 Clock 빈의 시각으로 들어간다")
        void save_newEntity_setsCreatedAtFromClock() {
            // Given
            Instant now = Instant.parse("2030-05-06T07:08:09Z");
            clock.set(now);

            // When
            TestNote saved = repository.saveAndFlush(new TestNote("제목"));

            // Then
            TestNote found = repository.findById(idOf(saved))
                    .orElseThrow();
            assertThat(found.getCreatedAt()).isEqualTo(now);
        }

        @Test
        @DisplayName("처음 저장하면 수정 시각은 생성 시각과 같다")
        void save_newEntity_setsUpdatedAtEqualToCreatedAt() {
            // Given
            TestNote note = new TestNote("제목");

            // When
            TestNote saved = repository.saveAndFlush(note);

            // Then
            assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());
        }

        @Test
        @DisplayName("고쳐서 저장하면 수정 시각이 그때의 Clock 시각으로 바뀐다")
        void save_modifiedEntity_setsUpdatedAtFromClock() {
            // Given
            TestNote saved = repository.saveAndFlush(new TestNote("제목"));
            clock.advance(Duration.ofHours(2));
            saved.changeTitle("바꾼 제목");

            // When
            TestNote updated = repository.saveAndFlush(saved);

            // Then
            assertThat(updated.getUpdatedAt()).isEqualTo(MutableClock.INITIAL.plus(Duration.ofHours(2)));
        }

        @Test
        @DisplayName("고쳐서 저장해도 생성 시각은 그대로다")
        void save_modifiedEntity_keepsCreatedAt() {
            // Given
            TestNote saved = repository.saveAndFlush(new TestNote("제목"));
            clock.advance(Duration.ofHours(2));
            saved.changeTitle("바꾼 제목");

            // When
            repository.saveAndFlush(saved);

            // Then
            TestNote found = repository.findById(idOf(saved))
                    .orElseThrow();
            assertThat(found.getCreatedAt()).isEqualTo(MutableClock.INITIAL);
        }

        @Test
        @DisplayName("로그인한 계정을 알려 주는 빈이 없으면 생성자는 비어 있다")
        void save_noActorProvider_leavesCreatedByNull() {
            // Given
            TestNote note = new TestNote("제목");

            // When
            TestNote saved = repository.saveAndFlush(note);

            // Then
            assertThat(saved.getCreatedBy()).isNull();
        }

        @Test
        @DisplayName("beginEdit을 부른 뒤 저장하면 필드가 그대로이고 시계가 멈춰 있어도 버전이 1 오른다")
        void save_beginEditWithoutChange_raisesVersion() {
            // Given
            TestNote saved = repository.saveAndFlush(new TestNote("제목"));
            long version = saved.getVersion();
            TestNote note = repository.findById(idOf(saved))
                    .orElseThrow();
            note.beginEdit(version);

            // When
            TestNote updated = repository.saveAndFlush(note);

            // Then
            assertThat(updated.getVersion()).isEqualTo(version + 1);
        }

        @Test
        @DisplayName("beginEdit은 화면이 읽은 버전이 없거나 지금과 다르면 거부한다")
        void beginEdit_missingOrStaleVersion_isConflict() {
            // Given
            TestNote saved = repository.saveAndFlush(new TestNote("제목"));

            // When & Then
            assertThatThrownBy(() -> saved.beginEdit(null)).isInstanceOf(ConflictException.class);
            assertThatThrownBy(() -> saved.beginEdit(saved.getVersion() + 1)).isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("다른 사람이 먼저 고친 글을 옛 버전으로 저장하면 낙관적 잠금으로 실패한다")
        void save_staleVersion_throwsOptimisticLockingFailure() {
            // Given
            TestNote saved = repository.saveAndFlush(new TestNote("제목"));
            TestNote first = repository.findById(idOf(saved))
                    .orElseThrow();
            TestNote second = repository.findById(idOf(saved))
                    .orElseThrow();
            first.changeTitle("먼저 고침");
            repository.saveAndFlush(first);
            second.changeTitle("나중에 고침");

            // When & Then
            assertThatThrownBy(() -> repository.saveAndFlush(second))
                    .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        }
    }
}
