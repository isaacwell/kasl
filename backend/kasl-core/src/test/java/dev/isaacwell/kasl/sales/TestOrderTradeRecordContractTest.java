package dev.isaacwell.kasl.sales;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TradeRecordContractTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestOrders;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.FileSystemUtils;

/** 테스트용 주문으로 거래 기록의 계약을 확인한다: 분리 보관, 기간이 지난 파기, 보류. 코어에는 회원이 없어 탈퇴는 회원 모듈이 부르는 메소드를 부른다. */
@KaslIntegrationTest(classes = TestApplication.class, properties = {SellingSite.KINDS, SellingSite.BUYERS,
        SellingSite.RECURRING, SellingSite.HOSTING,
        "kasl.replay.dir=build/tmp/trade-record-replay/${random.uuid}"})
class TestOrderTradeRecordContractTest extends TradeRecordContractTest {

    private static final ClientAddress BUYER = clientAddress(1);

    @Autowired
    private TradeRecords records;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ReplayRunner replayRunner;

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/trade-record-replay"));
    }

    @Override
    protected String sourceKey() {
        return TestOrders.KEY;
    }

    @Override
    protected long createMember() {
        return 7L;
    }

    @Override
    protected long createTrade(long memberId, String buyerName) {
        return TestArticles.db()
                .sql("""
                        INSERT INTO site.test_order (member_id, order_number, product, buyer_name)
                        VALUES (:member, 'T-1', '달력', :name) RETURNING id
                        """)
                .param("member", memberId)
                .param("name", buyerName)
                .query((result, rowNumber) -> result.getLong(1))
                .single();
    }

    @Override
    protected long createGuestTrade(String buyerName) {
        return TestArticles.db()
                .sql("""
                        INSERT INTO site.test_order (order_number, product, buyer_name, buyer_email, buyer_phone)
                        VALUES ('G-1', '달력', :name, 'guest-buyer@example.org', '010-0000-0000') RETURNING id
                        """)
                .param("name", buyerName)
                .query((result, rowNumber) -> result.getLong(1))
                .single();
    }

    @Override
    protected void completeTrade(long id) {
        TestArticles.db()
                .sql("UPDATE site.test_order SET completed_at = :now WHERE id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", id)
                .update();
    }

    @Override
    protected void withdraw(long memberId) {
        transaction.executeWithoutResult(status -> records.separate(memberId));
    }

    private static ClientAddress clientAddress(int last) {
        return new ClientAddress(InetAddress.ofLiteral("192.0.2." + last));
    }

    private String lookUp(String contact, ClientAddress client) {
        try {
            return "찾음 " + records.findForBuyer(sourceKey(), "G-1", contact, client)
                    .isPresent();
        } catch (RateLimitExceededException e) {
            return "거부 " + e.status()
                    .value();
        }
    }

    @Test
    @DisplayName("같은 방문자가 조회를 되풀이하면 연락처가 맞아도 429로 거부하고, 다른 방문자와 시간이 지난 뒤의 조회는 허용한다")
    void findForBuyer_repeatedGuesses_areLimitedPerVisitor() {
        // Given: 연락처를 변경하며 20번 맞혀 보았다
        completeTrade(createGuestTrade("비회원구매자"));
        clock.advance(Duration.ofDays(8));
        records.purgeExpired();
        Set<String> guesses = IntStream.range(0, 20)
                .mapToObj(index -> lookUp("guess-" + index + "@example.org", BUYER))
                .collect(Collectors.toSet());

        // When
        String limited = lookUp("guest-buyer@example.org", BUYER);
        String other = lookUp("guest-buyer@example.org", clientAddress(2));
        clock.advance(Duration.ofMinutes(11));
        String later = lookUp("guest-buyer@example.org", BUYER);

        // Then
        assertThat(guesses).containsExactly("찾음 false");
        assertThat(List.of(limited, other, later)).containsExactly("거부 429", "찾음 true", "찾음 true");
    }

    @ParameterizedTest(name = "{0} {1}: {2}")
    @CsvSource({"G-1, guest-buyer@example.org, true", "G-1, Guest-Buyer@Example.org, true", "G-1, 01000000000, true",
            "G-1, 010-0000-0001, false", "G-1, 0000, false", "G-1, ' ', false", "G-2, guest-buyer@example.org, false"})
    @DisplayName("가입하지 않은 구매자는 분리한 뒤에도 거래 번호와 주문할 때 적은 연락처로 자기 기록을 본다")
    void findForBuyer_separatedGuestTrade_needsReferenceAndContact(String reference, String contact,
            boolean expected) {
        // Given
        completeTrade(createGuestTrade("비회원구매자"));
        clock.advance(Duration.ofDays(8));
        records.purgeExpired();

        // When
        boolean found = records.findForBuyer(sourceKey(), reference, contact, BUYER)
                .isPresent();

        // Then
        assertThat(found).isEqualTo(expected);
    }

    @Test
    @DisplayName("분리한 뒤에 같은 거래에서 생긴 일은 거래 번호가 같은 별도 기록으로 분리되고, 기록마다 자기가 끝난 날부터 보존한다")
    void separateCompleted_laterEvent_isKeptAsOwnRecord() {
        // Given: 주문을 분리했다
        completeTrade(createGuestTrade("비회원구매자"));
        LocalDate ordered = KstTime.today(clock);
        clock.advance(Duration.ofDays(8));
        records.purgeExpired();

        // When: 두 달 뒤 같은 거래 번호로 청약철회를 처리했다
        clock.advance(Duration.ofDays(60));
        completeTrade(createGuestTrade("비회원구매자"));
        LocalDate withdrawn = KstTime.today(clock);
        clock.advance(Duration.ofDays(8));
        records.purgeExpired();
        List<StoredTradeRecord> found = records.findAllForBuyer(sourceKey(), "G-1", "guest-buyer@example.org", BUYER);
        clock.set(KstTime.startOfDay(ordered.plusYears(5)
                .plusDays(1)));
        records.purgeExpired();

        // Then
        assertThat(found).extracting(StoredTradeRecord::expiresOn)
                .containsExactly(ordered.plusYears(5)
                        .plusDays(1),
                        withdrawn.plusYears(5)
                                .plusDays(1));
        assertThat(records.findAllForBuyer(sourceKey(), "G-1", "guest-buyer@example.org", BUYER))
                .extracting(StoredTradeRecord::id)
                .containsExactly(found.getLast()
                        .id());
    }

    private static String rows() {
        return TestArticles.db()
                .sql("SELECT (SELECT count(*) FROM site.test_order) || ' ' || (SELECT count(*) FROM kasl_retained.trade_record)")
                .query(String.class)
                .single();
    }

    @Test
    @DisplayName("보존 기간이 지난 거래 기록은 복원한 뒤 사흘 동안 원래 표와 분리 보관 표에서 지우지 않는다")
    void purge_afterRestore_waitsThreeDays() {
        // Given: 하나는 분리해 보관했고 하나는 이용 중인 회원의 기록이다
        completeTrade(createTrade(7, "분리한구매자"));
        withdraw(7);
        completeTrade(createTrade(8, "이용중구매자"));
        clock.set(Instant.parse("2040-06-01T00:00:00Z"));
        replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));

        // When
        records.purgeExpired();
        String reopened = rows();
        clock.set(Instant.parse("2040-06-04T16:15:00Z"));
        records.purgeExpired();

        // Then
        assertThat(reopened + " / " + rows()).isEqualTo("2 1 / 0 0");
    }

    @Test
    @DisplayName("보존 기간이 지난 기록을 둔 회원이 탈퇴하면 분리해 두고, 보류가 없으면 매일 작업이 지운다")
    void separate_expiredTrade_isLeftToDailyPurge() {
        // Given: 보류가 있어 기간이 지나도 남아 있던 기록. 그 보류는 복원으로 사라졌을 수 있다
        completeTrade(createTrade(7, "보류했던구매자"));
        clock.set(Instant.parse("2040-06-01T00:00:00Z"));

        // When
        withdraw(7);
        String withdrawn = rows();
        records.purgeExpired();

        // Then
        assertThat(withdrawn + " / " + rows()).isEqualTo("1 1 / 0 0");
    }
}
