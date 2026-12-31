package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.MemoryPosts;
import dev.isaacwell.kasl.moderation.internal.MeasureRecord;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.FileSystemUtils;

/** 신고 모듈이 콘텐츠를 차단·해제·삭제할 때 기능에 전달하는 조치의 내용({@link ReportMeasureContext}). */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationMeasureContextTest.Targets.class}, properties = "kasl.replay.dir=build/tmp/moderation-context/${random.uuid}")
class ModerationMeasureContextTest extends MeasureTestSupport {

    @Autowired
    private ContextPosts posts;

    @Autowired
    private ReplayRunner replayRunner;

    @Autowired
    private Reports reports;

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/moderation-context"));
    }

    @Override
    MemoryPosts posts() {
        return posts;
    }

    private void restoreBackup() {
        posts.received.clear();
        replayRunner.run(new ReplayOptions(MONDAY, false, Set.of()));
    }

    @Nested
    @DisplayName("block 테스트")
    class BlockTest {

        @Test
        @DisplayName("불법촬영물등 신고의 접수 즉시 차단은 자동 조치이고 게시자에게는 사실만 알린다")
        void block_onReceipt_isAutomaticAndHidesReason() {
            // Given
            long post = posts.create();

            // When
            report(post, "ILLEGAL_FILMING");

            // Then
            assertThat(posts.received).containsExactly(
                    "block REPORT/ILLEGAL_FILMING illegal=true automatic=true HIDDEN_FACT_ONLY until=- replay=false -");
        }

        @Test
        @DisplayName("관리자의 임시조치는 접수 사유와 기한을 전달하고 자동 조치가 아니다")
        void block_temporaryMeasure_carriesReasonAndUntil() {
            // Given
            long report = report(posts.create(), "ABUSE");

            // When
            handle(report, "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");

            // Then
            assertThat(posts.received).containsExactly(
                    "block REPORT/ABUSE illegal=false automatic=false DISCLOSED until=2026-04-13T00:00:00Z replay=false -");
        }

        @Test
        @DisplayName("다른 사유의 신고를 불법촬영물등으로 표시하며 차단하면 접수 사유는 그대로이고 불법촬영물등 조치로 전달한다")
        void block_markedReport_keepsReasonAndHides() {
            // Given
            long report = report(posts.create(), "SPAM");

            // When
            handle(report, "\"action\":\"REMOVE\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]");

            // Then
            assertThat(posts.received).containsExactly(
                    "remove REPORT/SPAM illegal=true automatic=false HIDDEN_FACT_ONLY until=- replay=false -");
        }

        @Test
        @DisplayName("처리 중인 불법촬영물등 신고가 있는 글은 다른 사유의 조치도 사실만 알린다")
        void block_whileIllegalReportPending_hidesOtherMeasure() {
            // Given
            long post = posts.create();
            long abuse = report(post, "ABUSE");
            report(post, "ILLEGAL_FILMING");
            posts.received.clear();

            // When
            handle(abuse, "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");

            // Then
            assertThat(posts.received).containsExactly(
                    "block REPORT/ABUSE illegal=false automatic=false HIDDEN_FACT_ONLY until=2026-04-13T00:00:00Z replay=false -");
        }

        @Test
        @DisplayName("관리자가 대신 등록한 기관의 요청은 출처가 요청이고 자동 조치가 아니다")
        void block_registeredRequest_isRequest() {
            // Given
            AdminBrowser admin = reportAdmin();

            // When
            admin.postJson(REPORTS + "/agency", "{" + target(posts.create()) + ",\"agencyName\":\"시험상담소\","
                    + "\"channel\":\"EMAIL\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}");

            // Then
            assertThat(posts.received).containsExactly(
                    "block REQUEST/ILLEGAL_FILMING illegal=true automatic=false HIDDEN_FACT_ONLY until=- replay=false -");
        }

        @Test
        @DisplayName("법적 요청은 근거를 전달하고, 게시자에게 알리지 않기로 했으면 개별 통지가 없는 조치다")
        void block_legalRequest_carriesBasisAndNotice() {
            // When
            correction(posts.create(), true);
            correction(posts.create(), false);

            // Then
            assertThat(posts.received).containsExactly(
                    "block LEGAL_REQUEST/ILLEGAL_CONTENT illegal=false automatic=false DISCLOSED until=- replay=false KCSC_CORRECTION",
                    "block LEGAL_REQUEST/ILLEGAL_CONTENT illegal=false automatic=false NOT_NOTIFIED until=- replay=false KCSC_CORRECTION");
        }
    }

    @Nested
    @DisplayName("unblock·remove 테스트")
    class ReleaseTest {

        @Test
        @DisplayName("해제할 때도 해제하는 조치의 내용을 전달한다")
        void unblock_restoredReport_carriesContext() {
            // Given
            long report = report(posts.create(), "ILLEGAL_FILMING");
            posts.received.clear();

            // When
            handle(report, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true");

            // Then
            assertThat(posts.received).containsExactly(
                    "unblock REPORT/ILLEGAL_FILMING illegal=true automatic=false HIDDEN_FACT_ONLY until=- replay=false -");
        }

        @Test
        @DisplayName("알리지 않기로 한 법적 요청에 따른 삭제는 개별 통지가 없는 조치로 전달한다")
        void remove_legalRequest_carriesBasis() {
            // Given
            long request = correction(posts.create(), false);
            posts.received.clear();

            // When
            legalAction(request, "REMOVE");

            // Then
            assertThat(posts.received).containsExactly(
                    "remove LEGAL_REQUEST/ILLEGAL_CONTENT illegal=false automatic=false NOT_NOTIFIED until=- replay=false KCSC_CORRECTION");
        }
    }

    @Nested
    @DisplayName("다시 적용 테스트")
    class ReplayTest {

        @Test
        @DisplayName("복원한 뒤 다시 차단할 때 처음 조치의 출처, 근거, 통지 여부를 그대로 전달한다")
        void replay_blocks_keepOriginalContext() {
            // Given
            report(posts.create(), "ILLEGAL_FILMING");
            correction(posts.create(), false);
            handle(report(posts.create(), "ABUSE"), "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");
            db().sql("DELETE FROM kasl.report")
                    .update();

            // When
            restoreBackup();

            // Then
            assertThat(posts.received).containsExactly(
                    "blockForReplay REPORT/ILLEGAL_FILMING illegal=true automatic=true HIDDEN_FACT_ONLY until=- replay=true -",
                    "blockForReplay LEGAL_REQUEST/ILLEGAL_CONTENT illegal=false automatic=false NOT_NOTIFIED until=- replay=true KCSC_CORRECTION",
                    "blockForReplay REPORT/ABUSE illegal=false automatic=false DISCLOSED until=2026-04-13T00:00:00Z replay=true -");
        }

        @Test
        @DisplayName("0.1.x 형식의 기록은 사유와 통지 여부로 출처와 알려도 되는 범위를 정하고 자동 조치로 보지 않는다")
        void replay_oldRecords_areReadSafely() {
            // Given
            long illegal = posts.create();
            long notNotified = posts.create();
            long told = posts.create();

            // When
            reports.blockForReplay(posts.type(), illegal, MeasureRecord.read(Map.of("reason", "ILLEGAL_FILMING",
                    "authorNotice", "NOT_SENT")));
            reports.blockForReplay(posts.type(), notNotified, MeasureRecord.read(Map.of("reason", "ILLEGAL_CONTENT",
                    "authorNotice", "NOT_SENT")));
            reports.removeForReplay(posts.type(), told, MeasureRecord.read(Map.of("reason", "SPAM")));

            // Then
            assertThat(posts.received).containsExactly(
                    "blockForReplay REPORT/ILLEGAL_FILMING illegal=true automatic=false HIDDEN_FACT_ONLY until=- replay=true -",
                    "blockForReplay LEGAL_REQUEST/ILLEGAL_CONTENT illegal=false automatic=false NOT_NOTIFIED until=- replay=true -",
                    "removeForReplay REPORT/SPAM illegal=false automatic=false DISCLOSED until=- replay=true -");
        }
    }

    /** 테스트용 신고 대상을 등록한다. */
    @Configuration(proxyBeanMethods = false)
    static class Targets {

        @Bean
        ContextPosts contextPosts() {
            return new ContextPosts();
        }
    }

    /** 조치의 내용을 받는 신고 대상. 받은 순서대로 적어 둔다. */
    static final class ContextPosts extends MemoryPosts {

        private final List<String> received = new CopyOnWriteArrayList<>();

        @Override
        public String type() {
            return "context-post";
        }

        @Override
        void reset() {
            super.reset();
            received.clear();
        }

        private void record(String call, ReportMeasureContext context) {
            received.add(call + " " + context.ground() + "/" + context.reason()
                    .map(ReportReason::name)
                    .orElse("-") + " illegal=" + context.illegalFilming() + " automatic=" + context.automatic() + " "
                    + context.disclosure() + " until=" + (context.until() == null ? "-" : context.until())
                    + " replay=" + context.replay() + " " + context.legalBasis()
                            .orElse("-"));
        }

        @Override
        public void block(long targetId, ReportMeasureContext context) {
            record("block", context);
            super.block(targetId, context);
        }

        @Override
        public void unblock(long targetId, ReportMeasureContext context) {
            record("unblock", context);
            super.unblock(targetId, context);
        }

        @Override
        public void remove(long targetId, ReportMeasureContext context) {
            record("remove", context);
            super.remove(targetId, context);
        }

        @Override
        public boolean blockForReplay(long targetId, ReportMeasureContext context) {
            record("blockForReplay", context);
            return super.blockForReplay(targetId, context);
        }

        @Override
        public boolean removeForReplay(long targetId, ReportMeasureContext context) {
            record("removeForReplay", context);
            return super.removeForReplay(targetId, context);
        }
    }
}
