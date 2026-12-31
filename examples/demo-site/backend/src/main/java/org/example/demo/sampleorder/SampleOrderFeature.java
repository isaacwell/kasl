package org.example.demo.sampleorder;

import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 주문 견본을 코어에 알리는 등록. 데모는 판매하지 않는 사이트라 {@value #SELLING} 프로필({@code application-selling.yaml})로 실행할 때만 거래 기록을 연결한다. 실제로
 * 판매하는 사이트는 프로필로 나누지 않고 {@code application.yaml}에 판매 설정을 적고 {@link #sampleOrderRetentionHoldType}과
 * {@link #sampleOrderTradeRecords}, {@link #sampleAdvertisementRetentionHoldType}과 {@link #sampleAdvertisementRecords}만
 * 둔다.
 */
@Configuration(proxyBeanMethods = false)
public class SampleOrderFeature {

    /** 판매하는 사이트로 실행하는 프로필. */
    public static final String SELLING = "selling";

    /** 기능 이름. 거래 기록의 이름과 법적 보류의 대상 종류에 함께 쓴다. */
    public static final String TYPE = "sample-order";

    /** 주문을 담은 테이블. */
    public static final String TABLE = "site.sample_order";

    /** 종류 이름의 메시지 키(관리자 화면의 "주문"). */
    public static final String NAME_KEY = "site.sample-order.name";

    /** 표시·광고 기록의 이름이자 법적 보류의 대상 종류. */
    public static final String ADVERTISEMENT_TYPE = "sample-advertisement";

    /** 표시·광고의 기록을 담은 테이블. */
    public static final String ADVERTISEMENT_TABLE = "site.sample_advertisement";

    @Bean
    @Profile(SELLING)
    RetentionHoldType sampleOrderRetentionHoldType(JdbcClient jdbcClient) {
        return RetentionHoldType.of(TYPE, NAME_KEY, HoldTargetReauth.REQUIRED, RetentionHoldTargetSearch.sql(jdbcClient,
                SampleOrderHoldSnapshots.SEARCH_SQL), new SampleOrderHoldSnapshots(jdbcClient));
    }

    /** 거래 기록의 연결. 테이블의 보관 성격 선언을 겸하므로 {@link RetentionTables} 빈을 따로 두지 않는다. */
    @Bean
    @Profile(SELLING)
    TradeRecordSource sampleOrderTradeRecords(JdbcClient jdbcClient,
            @Qualifier("sampleOrderRetentionHoldType") RetentionHoldType sampleOrderRetentionHoldType,
            Clock clock) {
        return new SampleOrderTradeRecords(jdbcClient, sampleOrderRetentionHoldType, clock);
    }

    @Bean
    @Profile(SELLING)
    RetentionHoldType sampleAdvertisementRetentionHoldType(JdbcClient jdbcClient) {
        return RetentionHoldType.of(ADVERTISEMENT_TYPE, "site.sample-advertisement.name", HoldTargetReauth.NOT_REQUIRED,
                RetentionHoldTargetSearch.sql(jdbcClient, SampleAdvertisementHoldSnapshots.SEARCH_SQL),
                new SampleAdvertisementHoldSnapshots(jdbcClient));
    }

    /** 표시·광고 기록의 연결. 보존 기간이 주문과 달라 거래 기록을 나눈다. */
    @Bean
    @Profile(SELLING)
    TradeRecordSource sampleAdvertisementRecords(JdbcClient jdbcClient,
            @Qualifier("sampleAdvertisementRetentionHoldType") RetentionHoldType sampleAdvertisementRetentionHoldType) {
        return new SampleAdvertisementRecords(jdbcClient, sampleAdvertisementRetentionHoldType);
    }

    /** 판매하지 않는 데모에서는 아무것도 적지 않는 빈 테이블들이다. */
    @Bean
    @Profile("!" + SELLING)
    RetentionTables sampleOrderRetentionTables() {
        return RetentionTables.notHeld("판매하지 않는 데모에서는 주문을 받지 않고 표시·광고도 하지 않아 비어 있다", TABLE,
                ADVERTISEMENT_TABLE);
    }
}
