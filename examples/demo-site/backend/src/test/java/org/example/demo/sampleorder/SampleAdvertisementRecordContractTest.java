package org.example.demo.sampleorder;

import dev.isaacwell.kasl.test.AdvertisementRecordContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.sql.Timestamp;
import org.example.demo.DemoApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 표시·광고 기록의 견본이 구매자 정보가 없는 기록의 계약을 지키는지 본다. */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "spring.profiles.active="
        + SampleOrderFeature.SELLING)
class SampleAdvertisementRecordContractTest extends AdvertisementRecordContractTest {

    @Autowired
    private MutableClock clock;

    @Override
    protected String sourceKey() {
        return SampleOrderFeature.ADVERTISEMENT_TYPE;
    }

    @Override
    protected long createAdvertisement(String content) {
        return superuser().sql("""
                INSERT INTO site.sample_advertisement (title, content, started_at)
                VALUES ('달력 할인', :content, :now) RETURNING id
                """)
                .param("content", content)
                .param("now", Timestamp.from(clock.instant()))
                .query(Long.class)
                .single();
    }

    @Override
    protected void endAdvertisement(long id) {
        superuser().sql("UPDATE site.sample_advertisement SET ended_at = :now WHERE id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", id)
                .update();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }
}
