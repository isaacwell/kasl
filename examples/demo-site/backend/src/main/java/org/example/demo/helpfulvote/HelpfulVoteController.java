package org.example.demo.helpfulvote;

import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.security.PublicWrite;
import dev.isaacwell.kasl.security.PublicWriteData;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 페이지가 도움이 됐는지 방문자의 답을 센다.
 *
 * <p>
 * 한 사람이 여러 번 답하는 것은 가려내지 않는다. 가려내려면 방문자를 알아볼 값(IP, 쿠키)을 저장해야 하고 그것은 개인정보가 될 수 있다. 횟수 제한이 한 곳에서 많이 보내는 것만 막는다.
 */
@RestController
public class HelpfulVoteController {

    /** 비회원 쓰기 API는 {@code /api/public/site/} 아래에만 둔다. */
    public static final String PATH = "/api/public/site/helpful-votes";

    /** 투표 수의 테이블. */
    static final String TABLE = "site.helpful_vote";

    private final JdbcClient jdbcClient;

    HelpfulVoteController(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 페이지마다 한 번 누르는 것이라 짧은 구간은 작게, 한 사무실이 IP 하나를 함께 쓰는 것을 생각해 하루는 넉넉하게 정했다. */
    @PublicWrite(kind = "helpful-vote", limit = 10, windowMinutes = 1, dailyLimit = 200, data = PublicWriteData.NO_PERSONAL_DATA, maxBodyKb = 1)
    @PostMapping(PATH)
    HelpfulVotes voteHelpful(@Valid @RequestBody HelpfulVoteRequest request) {
        long helpful = jdbcClient.sql("""
                INSERT INTO site.helpful_vote AS vote (page, helpful, not_helpful)
                VALUES (:page, :helpful, :notHelpful)
                ON CONFLICT (page) DO UPDATE
                    SET helpful = vote.helpful + excluded.helpful, not_helpful = vote.not_helpful + excluded.not_helpful
                RETURNING helpful
                """)
                .param("page", request.page()
                        .name())
                .param("helpful", request.helpful() ? 1 : 0)
                .param("notHelpful", request.helpful() ? 0 : 1)
                .query(Long.class)
                .single();
        return new HelpfulVotes(helpful);
    }

    /** 투표를 받는 페이지. 주소를 글자로 받으면 아무 값이나 저장되어 행이 끝없이 늘 수 있다. */
    public enum VotedPage {
        ABOUT
    }

    /**
     * 방문자의 답.
     *
     * @param page
     *            보고 있던 페이지
     * @param helpful
     *            도움이 됐는지
     */
    public record HelpfulVoteRequest(@NotNull VotedPage page, @NotNull Boolean helpful) {
    }

    /**
     * 지금까지의 답.
     *
     * @param helpful
     *            도움이 됐다는 답의 수
     */
    public record HelpfulVotes(long helpful) {
    }

    /** 테이블의 보류 선언. */
    @Configuration(proxyBeanMethods = false)
    static class Tables {

        @Bean
        RetentionTables helpfulVoteTables() {
            return RetentionTables.notHeld("페이지마다 센 수만 있다. 누가 답했는지 남기지 않는다", TABLE);
        }
    }
}
