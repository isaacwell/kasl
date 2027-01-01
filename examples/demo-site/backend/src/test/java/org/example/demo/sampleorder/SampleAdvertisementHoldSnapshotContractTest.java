package org.example.demo.sampleorder;

import dev.isaacwell.kasl.test.HoldSnapshotContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.sql.Timestamp;
import org.example.demo.DemoApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 표시·광고 기록의 보류 시점 사본이 계약을 지키는지 확인한다. 견본에는 기록을 수정하거나 삭제하는 화면이 없어 그 검사는 대상이 아니다. */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "spring.profiles.active="
        + SampleOrderFeature.SELLING)
class SampleAdvertisementHoldSnapshotContractTest extends HoldSnapshotContractTest {

    @Autowired
    private MutableClock clock;

    @Override
    protected String targetType() {
        return SampleOrderFeature.ADVERTISEMENT_TYPE;
    }

    @Override
    protected long createTarget(String marker) {
        return superuser().sql("""
                INSERT INTO site.sample_advertisement (title, content, started_at)
                VALUES ('달력 할인', :content, :now) RETURNING id
                """)
                .param("content", marker)
                .param("now", Timestamp.from(clock.instant()))
                .query(Long.class)
                .single();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }
}
