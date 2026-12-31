package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.MemoryPosts;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/** 글 하나에 한 조치의 조회({@link ReportLookup#authorMeasures}, {@link ReportLookup#measures}). */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationMeasureLookupTest.Targets.class})
class ModerationMeasureLookupTest extends MeasureTestSupport {

    private static final Duration DAY = Duration.ofDays(1);

    private static final String TEMPORARY = "\"action\":\"TEMPORARY_BLOCK\",\"days\":7";

    @Autowired
    private LookupPosts posts;

    @Autowired
    private ReportLookup lookup;

    @Override
    MemoryPosts posts() {
        return posts;
    }

    private List<AuthorMeasure> forAuthor(long post) {
        return lookup.authorMeasures(posts.type(), post);
    }

    @Nested
    @DisplayName("authorMeasures 테스트")
    class AuthorMeasuresTest {

        @Test
        @DisplayName("임시조치는 시작한 시각과 끝나는 시각을 돌려주고, 해제하면 끝난 시각을 돌려준다")
        void authorMeasures_temporaryBlock_returnsPeriod() {
            // Given
            long post = posts.create();
            long report = report(post, "ABUSE");
            handle(report, TEMPORARY);

            // When
            List<AuthorMeasure> blocked = forAuthor(post);
            clock.advance(DAY);
            handle(report, "\"action\":\"RESTORE\"");
            List<AuthorMeasure> released = forAuthor(post);

            // Then
            assertThat(blocked).containsExactly(new AuthorMeasure(MeasureState.TEMPORARY_BLOCK, MONDAY, MONDAY.plus(
                    Duration.ofDays(7)), null, false, true, null, null));
            assertThat(released).containsExactly(new AuthorMeasure(MeasureState.RELEASED, MONDAY, null, MONDAY.plus(
                    DAY), false, true, null, null));
        }

        @Test
        @DisplayName("숨김 처리 없이 삭제한 조치는 삭제한 시각이 시작이자 끝이다")
        void authorMeasures_removed_returnsRemovedAt() {
            // Given
            long post = posts.create();

            // When
            handle(report(post, "SPAM"), "\"action\":\"REMOVE\"");

            // Then
            assertThat(forAuthor(post)).containsExactly(new AuthorMeasure(MeasureState.REMOVED, MONDAY, null, MONDAY,
                    false, true, null, null));
        }

        @Test
        @DisplayName("처리하기 전의 신고와 조치하지 않기로 한 신고는 돌려주지 않는다")
        void authorMeasures_openOrDismissed_returnsNothing() {
            // Given
            long post = posts.create();
            long dismissed = report(post, "SPAM");

            // When
            handle(dismissed, "\"action\":\"DISMISS\"");
            report(post, "ABUSE");

            // Then
            assertThat(forAuthor(post)).isEmpty();
            assertThat(lookup.measures(posts.type(), post)).isEmpty();
        }

        @Test
        @DisplayName("불법촬영물등으로 차단하면 다른 조치가 있어도 숨김 처리한 사실 하나만 돌려준다")
        void authorMeasures_illegalFilmingBlocked_returnsOnlyTheFact() {
            // Given
            long post = posts.create();
            handle(report(post, "RIGHTS_INFRINGEMENT"), TEMPORARY);
            correction(post, true);
            clock.advance(DAY);

            // When
            report(post, "ILLEGAL_FILMING");

            // Then
            assertThat(forAuthor(post)).containsExactly(new AuthorMeasure(MeasureState.BLOCK, MONDAY, null, null, true,
                    true, null, null));
        }

        @Test
        @DisplayName("차단하지 않고 접수한 불법촬영물등 신고가 있어도 임시조치의 기한을 돌려주지 않는다")
        void authorMeasures_illegalFilmingPending_hidesPeriod() {
            // Given
            long post = posts.create();
            handle(report(post, "ABUSE"), TEMPORARY);
            handle(report(post, "ILLEGAL_FILMING"), "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");

            // When: 관리자가 이미 판단한 글이라 접수만 한다
            report(post, "ILLEGAL_FILMING");

            // Then
            assertThat(forAuthor(post)).containsExactly(new AuthorMeasure(MeasureState.BLOCK, MONDAY, null, null, true,
                    true, null, null));
        }

        @Test
        @DisplayName("불법촬영물등으로 삭제한 조치는 삭제한 사실만 돌려준다")
        void authorMeasures_illegalFilmingRemoved_returnsFactOnly() {
            // Given
            long post = posts.create();

            // When
            handle(report(post, "SPAM"), "\"action\":\"REMOVE\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]");

            // Then
            assertThat(forAuthor(post)).containsExactly(new AuthorMeasure(MeasureState.REMOVED, MONDAY, null, MONDAY,
                    true, true, null, null));
        }

        @Test
        @DisplayName("알리지 않기로 한 법적 요청도 근거와 함께 돌려주고 개별 통지가 없는 조치로 표시한다")
        void authorMeasures_notNotifiedLegalRequest_returnsBasisOnly() {
            // Given
            long told = posts.create();
            long untold = posts.create();

            // When
            correction(told, true);
            correction(untold, false);

            // Then
            assertThat(forAuthor(told)).containsExactly(new AuthorMeasure(MeasureState.BLOCK, MONDAY, null, null,
                    false, true, null, "KCSC_CORRECTION"));
            assertThat(forAuthor(untold)).containsExactly(new AuthorMeasure(MeasureState.BLOCK, MONDAY, null, null,
                    false, false, null, "KCSC_CORRECTION"));
        }

        @Test
        @DisplayName("응답으로 만들어도 신고한 사람, 사유, 신고 내용, 처리 메모의 항목이 없다")
        void authorMeasures_serialized_hasNoReporterFields() {
            // Given
            long post = posts.create();
            handle(report(post, "RIGHTS_INFRINGEMENT"), TEMPORARY);

            // When
            String json = JsonMapper.builder()
                    .build()
                    .writeValueAsString(forAuthor(post));

            // Then
            assertThat(json).contains("TEMPORARY_BLOCK")
                    .doesNotContain("report", "reason", "ground", "note", "RIGHTS_INFRINGEMENT", "직접 확인함");
        }
    }

    @Nested
    @DisplayName("measures 테스트")
    class MeasuresTest {

        @Test
        @DisplayName("관리자 화면에는 출처, 사유, 게시자에게 알려도 되는 범위를 최근 조치부터 돌려준다")
        void measures_severalReports_returnsNewestFirst() {
            // Given
            long post = posts.create();
            long abuse = report(post, "ABUSE");
            handle(abuse, TEMPORARY);
            correction(post, false);
            long legal = lastReport();
            Instant until = MONDAY.plus(Duration.ofDays(7));

            // When
            List<TargetMeasure> before = lookup.measures(posts.type(), post);
            long illegal = report(post, "ILLEGAL_FILMING");
            List<TargetMeasure> after = lookup.measures(posts.type(), post);

            // Then
            assertThat(before).containsExactly(
                    new TargetMeasure(legal, MeasureGround.LEGAL_REQUEST, ReportReason.ILLEGAL_CONTENT, false,
                            MeasureState.BLOCK, MONDAY, null, null, AuthorDisclosure.NOT_NOTIFIED),
                    new TargetMeasure(abuse, MeasureGround.REPORT, ReportReason.ABUSE, false,
                            MeasureState.TEMPORARY_BLOCK, MONDAY, until, null, AuthorDisclosure.DISCLOSED));
            assertThat(after).extracting(TargetMeasure::reportId, TargetMeasure::illegalFilming,
                    TargetMeasure::disclosure)
                    .containsExactly(
                            tuple(illegal, true, AuthorDisclosure.HIDDEN_FACT_ONLY),
                            tuple(legal, false, AuthorDisclosure.HIDDEN_FACT_ONLY),
                            tuple(abuse, false, AuthorDisclosure.HIDDEN_FACT_ONLY));
        }
    }

    /** 테스트용 신고 대상을 등록한다. */
    @Configuration(proxyBeanMethods = false)
    static class Targets {

        @Bean
        LookupPosts lookupPosts() {
            return new LookupPosts();
        }
    }

    /** 조치를 조회할 신고 대상. */
    static final class LookupPosts extends MemoryPosts {

        @Override
        public String type() {
            return "lookup-post";
        }
    }
}
