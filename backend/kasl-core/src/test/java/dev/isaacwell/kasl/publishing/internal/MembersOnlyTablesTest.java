package dev.isaacwell.kasl.publishing.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 회원 전용 테이블을 SQL에서 찾는 식과 공개 노출 범위.
 */
class MembersOnlyTablesTest {

    @Nested
    @DisplayName("tablePattern 테스트")
    class TablePatternTest {

        @Test
        @DisplayName("스키마를 붙인 이름, 따옴표 친 이름, 기본 스키마의 스키마 없는 이름을 찾는다")
        void tablePattern_siteTable_matchesQualifiedQuotedAndBare() {
            // Given
            Pattern pattern = MembersOnlyTables.tablePattern("site.club_post");

            // When / Then
            assertThat(pattern.matcher("select c1_0.id from site.club_post c1_0")
                    .find()).isTrue();
            assertThat(pattern.matcher("SELECT * FROM \"site\".\"club_post\" WHERE id = ?")
                    .find()).isTrue();
            assertThat(pattern.matcher("SELECT count(*) FROM club_post")
                    .find()).isTrue();
            assertThat(pattern.matcher("SELECT count(*) FROM CLUB_POST")
                    .find()).isTrue();
        }

        @Test
        @DisplayName("다른 이름의 일부(다른 테이블, 열, 다른 스키마의 같은 이름)는 찾지 않는다")
        void tablePattern_otherNames_doNotMatch() {
            // Given
            Pattern pattern = MembersOnlyTables.tablePattern("site.club_post");

            // When / Then
            assertThat(pattern.matcher("select * from site.club_post_file")
                    .find()).isFalse();
            assertThat(pattern.matcher("select x.club_post from site.other x")
                    .find()).isFalse();
            assertThat(pattern.matcher("select * from kasl.club_post")
                    .find()).isFalse();
            assertThat(pattern.matcher("select * from site.my_club_post")
                    .find()).isFalse();
        }

        @Test
        @DisplayName("기본 스키마가 아닌 테이블은 스키마를 붙인 이름만 찾는다")
        void tablePattern_otherSchema_matchesOnlyQualified() {
            // Given
            Pattern pattern = MembersOnlyTables.tablePattern("club.post");

            // When / Then
            assertThat(pattern.matcher("select * from club.post")
                    .find()).isTrue();
            assertThat(pattern.matcher("select * from post")
                    .find()).isFalse();
        }
    }

    @Nested
    @DisplayName("PublicExposure 테스트")
    class PublicExposureTest {

        @Test
        @DisplayName("겹쳐 연 범위는 모두 닫아야 빠진다")
        void exit_nested_activeUntilOutermostExit() {
            // Given
            PublicExposure.enter();
            PublicExposure.enter();

            // When
            PublicExposure.exit();
            boolean afterInner = PublicExposure.active();
            PublicExposure.exit();

            // Then
            assertThat(afterInner).isTrue();
            assertThat(PublicExposure.active()).isFalse();
        }

        @Test
        @DisplayName("범위 안에서 넘긴 일은 다른 스레드에서도 범위 안에서 돌고, 끝나면 그 스레드의 범위가 닫힌다")
        void propagate_insideExposure_runsInsideOnOtherThread() throws Exception {
            // Given
            AtomicBoolean inside = new AtomicBoolean();
            AtomicBoolean afterwards = new AtomicBoolean(true);
            Runnable task;
            PublicExposure.enter();
            try {
                task = PublicExposure.propagate(() -> inside.set(PublicExposure.active()));
            } finally {
                PublicExposure.exit();
            }

            // When
            Thread thread = new Thread(() -> {
                task.run();
                afterwards.set(PublicExposure.active());
            });
            thread.start();
            thread.join();

            // Then
            assertThat(inside).isTrue();
            assertThat(afterwards).isFalse();
        }

        @Test
        @DisplayName("범위 밖에서 넘긴 일은 그대로 돌려준다")
        void propagate_outsideExposure_returnsSameTask() {
            // Given
            Runnable task = () -> {
            };

            // When
            Runnable propagated = PublicExposure.propagate(task);

            // Then
            assertThat(propagated).isSameAs(task);
        }
    }
}
