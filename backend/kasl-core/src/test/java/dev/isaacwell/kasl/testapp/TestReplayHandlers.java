package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayResult;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 테스트용 사이트가 등록하는 다시 적용 처리기와 마무리 작업.
 */
@Configuration(proxyBeanMethods = false)
public class TestReplayHandlers {

    /** 테스트용 글 삭제 기록의 종류. */
    public static final String NOTE_DELETE = "test.note.delete";

    /**
     * 테스트용 글을 다시 지운다. 이미 없으면 건너뛴다.
     */
    @Bean
    ReplayHandler testNoteDeleteHandler(JdbcClient jdbcClient) {
        return new ReplayHandler() {

            @Override
            public String kind() {
                return NOTE_DELETE;
            }

            @Override
            public ReplayResult apply(ReplayRecord record) {
                int deleted = jdbcClient.sql("DELETE FROM site.test_note WHERE id = :id")
                        .param("id", Long.parseLong(record.target()
                                .id()))
                        .update();
                return deleted == 0 ? ReplayResult.skipped("이미 없음") : ReplayResult.applied();
            }
        };
    }

    /**
     * 마무리 작업이 불렸는지 DB에 표시를 남긴다(서버 명령은 다른 컨텍스트에서 돌기 때문에 DB로 확인한다).
     */
    @Bean
    ReplayFinisher testReplayFinisher(JdbcClient jdbcClient) {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return "test-finisher";
            }

            @Override
            public void finish(ReplayReport report) {
                jdbcClient.sql("""
                        INSERT INTO site.test_note (created_at, updated_at, version, title)
                        VALUES (now(), now(), 0, 'finisher-ran')
                        """)
                        .update();
            }
        };
    }
}
