package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.policy.PolicyFactLabels;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 처리방침의 설정 요약에 들어가는 사실의 이름표가 모듈의 문구 파일에 있다. 없으면 모듈을 사용하는 사이트마다 시작 테스트가 실패한다. */
@KaslIntegrationTest(classes = CommerceTestApplication.class)
class CommercePolicyFactLabelsTest {

    @Autowired
    private PolicyFacts facts;

    @Autowired
    private PolicyFactLabels labels;

    @Test
    @DisplayName("주문·결제 모듈이 처리방침의 설정 요약에 추가하는 사실마다 관리자가 읽는 이름이 있다")
    void unlabeled_moduleFacts_none() {
        // When
        Map<String, String> current = facts.current();

        // Then
        assertThat(current).containsKeys("module.commerce", "module.commerce_member");
        assertThat(labels.unlabeled(current)).isEmpty();
    }
}
