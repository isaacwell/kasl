package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import dev.isaacwell.kasl.sales.TradeRecords;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 거래 기록({@link TradeRecordSource})의 계약 테스트. 주문·결제 기능을 만든 사이트의 테스트가 상속해, 거래를 만들고 끝내고 탈퇴하는 법을 알려 준다. 전자상거래법 제6조가 보존하게 한
 * 기록이 탈퇴할 때 사라지지 않고, 기간이 지나면 남지 않는지를 실제 DB에서 확인한다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class OrderTradeRecordContractTest extends TradeRecordContractTest {
 *     // sourceKey(), createMember(), createTrade(…), completeTrade(id), withdraw(memberId)
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것:
 * <ol>
 * <li>끝난 거래는 탈퇴할 때 분리 보관되고 원래 표에 구매자의 이름이 남지 않는다.
 * <li>끝나지 않은 거래는 탈퇴한 뒤에도 원래 표에 남고, 끝나면 매일 작업이 분리한다.
 * <li>가입하지 않은 사람의 거래는 끝나기 전에는 원래 표에 남고, 끝난 날부터 넉 달 안에 분리된다(가입하지 않은 사람도 주문하는 사이트만).
 * <li>탈퇴하지 않은 사람의 기록은 기간이 지나기 전에는 남고 지나면 지워진다.
 * <li>끝나지 않은 거래는 오래돼도 지우지 않는다.
 * <li>분리 보관한 기록은 파기하는 날에 지워진다.
 * <li>법적 보류가 걸린 기록은 기간이 지나도 지우지 않는다.
 * </ol>
 * 매번 빈 DB에서 시작한다.
 */
public abstract class TradeRecordContractTest {

    /** 가입하지 않은 사람의 거래를 끝난 날부터 이 기간 안에 분리한다: 표시·계약과 다른 상품의 청약철회(공급받은 날부터 석 달)가 지나면 처리 목적이 남지 않는다. */
    private static final int GUEST_SEPARATION_MONTHS = 4;

    private static final String HOLDS = "/api/admin/retention-holds";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TradeRecords records;

    @Autowired
    private List<TradeRecordSource> sources;

    @Autowired
    private Environment environment;

    /** 거래 기록의 이름({@link TradeRecordSource#key()}). */
    protected abstract String sourceKey();

    /** 회원을 만들고 번호를 돌려준다. */
    protected abstract long createMember();

    /**
     * 그 회원이 한, 아직 끝나지 않은 거래를 만들고 번호(보류 종류의 대상 번호)를 돌려준다.
     *
     * @param memberId
     *            주문한 회원
     * @param buyerName
     *            구매자의 이름. 받는 사람을 따로 적는 기능이면 받는 사람의 이름에도 넣는다
     */
    protected abstract long createTrade(long memberId, String buyerName);

    /**
     * 가입하지 않은 사람이 한, 아직 끝나지 않은 거래를 만들고 번호를 돌려준다. 가입하지 않은 사람도 주문하는 사이트({@code kasl.legal.sales.buyers: anyone})만 구현한다.
     *
     * @param buyerName
     *            구매자의 이름. {@link #createTrade}와 같다
     */
    protected long createGuestTrade(String buyerName) {
        throw new IllegalStateException(
                "가입하지 않은 사람도 주문하는 사이트입니다(kasl.legal.sales.buyers: anyone). createGuestTrade(…)를 구현하세요");
    }

    /** 거래를 지금 끝낸다(공급과 결제까지). */
    protected abstract void completeTrade(long id);

    /** 회원이 탈퇴한다. 탈퇴 API를 부르거나 탈퇴와 같은 길을 거친다. */
    protected abstract void withdraw(long memberId);

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
    }

    @Test
    @DisplayName("끝난 거래는 탈퇴할 때 분리 보관되고 원래 표에 구매자의 이름이 남지 않는다")
    void withdraw_completedTrade_isSeparated() {
        // Given
        long member = createMember();
        completeTrade(createTrade(member, "분리될구매자"));

        // When
        withdraw(member);

        // Then
        assertThat(separated("분리될구매자") + " " + original("분리될구매자")).isEqualTo("1 0");
    }

    @Test
    @DisplayName("끝나지 않은 거래는 탈퇴한 뒤에도 원래 표에 남고, 끝나면 매일 작업이 한 번 분리한다")
    void withdraw_openTrade_isSeparatedAfterCompletion() {
        // Given
        long member = createMember();
        long trade = createTrade(member, "배송중구매자");
        withdraw(member);
        String afterWithdrawal = separated("배송중구매자") + " " + (original("배송중구매자") > 0);

        // When
        completeTrade(trade);
        records.purgeExpired();
        records.purgeExpired();

        // Then
        assertThat(List.of(afterWithdrawal, separated("배송중구매자") + " " + original("배송중구매자"))).containsExactly("0 true",
                "1 0");
    }

    @Test
    @DisplayName("가입하지 않은 사람의 거래는 끝나기 전에는 원래 표에 남고, 끝난 날부터 넉 달 안에 분리된다")
    void purge_guestTrade_isSeparatedAfterCompletion() {
        // Given
        assumeTrue("anyone".equalsIgnoreCase(environment.getProperty("kasl.legal.sales.buyers")),
                "회원만 주문하는 사이트입니다");
        long trade = createGuestTrade("비회원구매자");
        records.purgeExpired();
        String open = separated("비회원구매자") + " " + (original("비회원구매자") > 0);

        // When
        completeTrade(trade);
        moveTo(KstTime.today(clock)
                .plusMonths(GUEST_SEPARATION_MONTHS));
        records.purgeExpired();
        records.purgeExpired();

        // Then
        assertThat(List.of(open, separated("비회원구매자") + " " + original("비회원구매자"))).containsExactly("0 true", "1 0");
    }

    @Test
    @DisplayName("탈퇴하지 않은 사람의 기록은 기간이 지나기 전에는 남고 지나면 지워진다")
    void purge_afterRetention_deletesOriginal() {
        // Given
        completeTrade(createTrade(createMember(), "이용중구매자"));
        LocalDate completed = KstTime.today(clock);

        // When
        moveTo(completed.plus(shortest()));
        records.purgeExpired();
        boolean lastDay = original("이용중구매자") > 0;
        moveTo(completed.plus(longest())
                .plusDays(1));
        records.purgeExpired();

        // Then
        assertThat(lastDay + " " + original("이용중구매자") + " " + separated("이용중구매자")).isEqualTo("true 0 0");
    }

    @Test
    @DisplayName("끝나지 않은 거래는 오래돼도 지우지 않는다")
    void purge_openTrade_isKept() {
        // Given
        createTrade(createMember(), "끝나지않은구매자");

        // When
        moveTo(KstTime.today(clock)
                .plus(longest())
                .plusYears(1));
        records.purgeExpired();

        // Then
        assertThat(original("끝나지않은구매자")).isPositive();
    }

    @Test
    @DisplayName("분리 보관한 기록은 파기하는 날에 지워지고 그 전날까지는 남는다")
    void purge_separatedRecord_deletesOnExpiry() {
        // Given
        long member = createMember();
        completeTrade(createTrade(member, "보관될구매자"));
        LocalDate completed = KstTime.today(clock);
        withdraw(member);

        // When
        moveTo(completed.plus(shortest()));
        records.purgeExpired();
        long lastDay = separated("보관될구매자");
        moveTo(completed.plus(longest())
                .plusDays(1));
        records.purgeExpired();

        // Then
        assertThat(lastDay + " " + separated("보관될구매자")).isEqualTo("1 0");
    }

    @Test
    @DisplayName("법적 보류가 걸린 기록은 기간이 지나도 지우지 않는다")
    void purge_heldTrade_isKept() {
        // Given
        long trade = createTrade(createMember(), "분쟁중구매자");
        completeTrade(trade);
        LocalDate expiry = KstTime.today(clock)
                .plus(longest())
                .plusDays(1);
        moveTo(expiry.minusDays(10));
        hold(trade);

        // When
        moveTo(expiry);
        records.purgeExpired();

        // Then
        assertThat(original("분쟁중구매자")).isPositive();
    }

    private void hold(long trade) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson(HOLDS, "{\"targetType\":\"" + source().holdType()
                .type() + "\",\"targetId\":" + trade
                + ",\"basis\":\"OTHER\",\"reason\":\"소비자 분쟁 조정이 끝나지 않음\",\"expiresOn\":\"" + KstTime.today(clock)
                        .plusDays(90)
                + "\"" + RetentionHoldRequests.requiredFields("OTHER") + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
    }

    private TradeRecordSource source() {
        return sources.stream()
                .filter(source -> source.key()
                        .equals(sourceKey()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("거래 기록 '" + sourceKey() + "'이 빈으로 등록되지 않았습니다"));
    }

    private Period shortest() {
        return source().kinds()
                .stream()
                .map(TradeRecordKind::retention)
                .min(Comparator.comparingLong(Period::toTotalMonths))
                .orElseThrow();
    }

    private Period longest() {
        return source().kinds()
                .stream()
                .map(TradeRecordKind::retention)
                .max(Comparator.comparingLong(Period::toTotalMonths))
                .orElseThrow();
    }

    /** 그 날의 정오(한국 시간)로 시계를 옮긴다. */
    private void moveTo(LocalDate date) {
        Instant noon = KstTime.startOfDay(date)
                .plus(Duration.ofHours(12));
        clock.advance(Duration.between(clock.instant(), noon));
    }

    /** 분리 보관 표에서 그 이름의 기록 수. */
    private static long separated(String name) {
        return superuser().sql("SELECT count(*) FROM kasl_retained.trade_record WHERE name = :name")
                .param("name", name)
                .query((result, rowNumber) -> result.getLong(1))
                .single();
    }

    /** 원래 표에서 그 이름이 든 행의 수. */
    private long original(String name) {
        long found = 0;
        for (String table : source().tables()) {
            found += superuser().sql("SELECT count(*) FROM " + table + " t WHERE to_jsonb(t)::text LIKE :pattern")
                    .param("pattern", "%" + name + "%")
                    .query((result, rowNumber) -> result.getLong(1))
                    .single();
        }
        return found;
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }
}
