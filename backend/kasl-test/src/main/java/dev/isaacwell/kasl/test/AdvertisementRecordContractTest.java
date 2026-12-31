package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import dev.isaacwell.kasl.sales.TradeRecords;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 구매자 정보가 없는 표시·광고 기록의 계약 테스트. {@link TradeRecordSource#kinds()}가 {@link TradeRecordKind#ADVERTISEMENT}뿐이고
 * {@link TradeRecordSource#items()}가 비어 있는 거래 기록만 이 테스트로 충분하다. 다른 종류를 함께 담거나 개인정보 항목이 있으면
 * {@link TradeRecordContractTest}를 상속한다: 사이트의 시작 계약 테스트가 구분해 확인한다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class CampaignRecordContractTest extends AdvertisementRecordContractTest {
 *     // sourceKey(), createAdvertisement(…), endAdvertisement(id)
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것:
 * <ol>
 * <li>표시·광고 기록만 담고 개인정보 항목이 없으며, 회원을 참조하는 표가 없다.
 * <li>분리해 보관할 기록을 넘기지 않는다.
 * <li>마친 표시·광고의 기록은 6개월 동안 남고 지나면 지워진다(전자상거래법 시행령 제6조 ① 1호).
 * <li>마치지 않은 표시·광고의 기록은 오래돼도 지우지 않는다.
 * <li>법적 보류가 걸린 기록은 기간이 지나도 지우지 않는다.
 * </ol>
 * 매번 빈 DB에서 시작한다.
 */
public abstract class AdvertisementRecordContractTest {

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

    /** 거래 기록의 이름({@link TradeRecordSource#key()}). */
    protected abstract String sourceKey();

    /**
     * 아직 마치지 않은 표시·광고의 기록을 만들고 번호(보류 종류의 대상 번호)를 돌려준다.
     *
     * @param content
     *            표시·광고의 내용. 기록에 그대로 저장한다
     */
    protected abstract long createAdvertisement(String content);

    /** 표시·광고를 지금 마친다. */
    protected abstract void endAdvertisement(long id);

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
    }

    @Test
    @DisplayName("표시·광고 기록만 담고 개인정보 항목이 없으며, 회원을 참조하는 표가 없다")
    void source_declaration_hasNoBuyer() {
        // When
        List<String> memberTables = source().tables()
                .stream()
                .filter(AdvertisementRecordContractTest::refersToMember)
                .toList();

        // Then
        assertThat(TradeRecordSource.withoutBuyer(source()))
                .as("kinds()가 ADVERTISEMENT뿐이고 items()가 비어 있어야 합니다. 아니면 TradeRecordContractTest를 상속하세요")
                .isTrue();
        assertThat(memberTables).as("회원을 참조하는 표(구매자 정보가 있는 기록입니다. TradeRecordContractTest를 상속하세요)")
                .isEmpty();
    }

    @Test
    @DisplayName("분리해 보관할 기록을 넘기지 않는다")
    void separate_endedAdvertisement_returnsNothing() {
        // Given
        endAdvertisement(createAdvertisement("분리하지않는광고"));

        // When
        List<Object> separated = List.of(source().separate(1), source().separateCompleted());

        // Then
        assertThat(separated).containsOnly(List.of());
    }

    @Test
    @DisplayName("마친 표시·광고의 기록은 6개월 동안 남고 지나면 지워진다")
    void purge_afterRetention_deletesRecord() {
        // Given
        endAdvertisement(createAdvertisement("마친광고"));
        LocalDate lastDay = KstTime.today(clock)
                .plus(ComplianceDefaults.TRADE_ADVERTISEMENT_RECORD_RETENTION);

        // When
        TradeRecordFixtures.moveTo(clock, lastDay);
        records.purgeExpired();
        boolean kept = original("마친광고") > 0;
        TradeRecordFixtures.moveTo(clock, lastDay.plusDays(1));
        records.purgeExpired();

        // Then
        assertThat(kept + " " + original("마친광고")).isEqualTo("true 0");
    }

    @Test
    @DisplayName("마치지 않은 표시·광고의 기록은 오래돼도 지우지 않는다")
    void purge_runningAdvertisement_isKept() {
        // Given
        createAdvertisement("진행중광고");

        // When
        TradeRecordFixtures.moveTo(clock, KstTime.today(clock)
                .plusYears(2));
        records.purgeExpired();

        // Then
        assertThat(original("진행중광고")).isPositive();
    }

    @Test
    @DisplayName("법적 보류가 걸린 기록은 기간이 지나도 지우지 않는다")
    void purge_heldAdvertisement_isKept() {
        // Given
        long advertisement = createAdvertisement("분쟁중광고");
        endAdvertisement(advertisement);
        LocalDate expiry = KstTime.today(clock)
                .plus(ComplianceDefaults.TRADE_ADVERTISEMENT_RECORD_RETENTION)
                .plusDays(1);
        TradeRecordFixtures.moveTo(clock, expiry.minusDays(10));
        TradeRecordFixtures.hold(admins, source(), advertisement, KstTime.today(clock));

        // When
        TradeRecordFixtures.moveTo(clock, expiry);
        records.purgeExpired();

        // Then
        assertThat(original("분쟁중광고")).isPositive();
    }

    private TradeRecordSource source() {
        return TradeRecordFixtures.source(sources, sourceKey());
    }

    private long original(String content) {
        return TradeRecordFixtures.original(source(), content);
    }

    /** 그 표에 {@code kasl.member}를 가리키는 외래 키가 있는지. 회원 모듈이 없으면 없다. */
    private static boolean refersToMember(String table) {
        return TradeRecordFixtures.superuser()
                .sql("""
                        SELECT count(*) FROM pg_constraint
                         WHERE contype = 'f' AND conrelid = to_regclass(:table)
                           AND confrelid = to_regclass('kasl.member')
                        """)
                .param("table", table)
                .query((result, rowNumber) -> result.getLong(1))
                .single() > 0;
    }
}
