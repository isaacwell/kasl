package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.legal.OrganizationType;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class KaslRetentionAutoConfigurationTest {

    @Nested
    @DisplayName("operatorKind 테스트")
    class OperatorKindTest {

        @Test
        @DisplayName("운영 주체의 종류는 비영리와 영리를 그대로 보류 화면의 운영 주체에 옮긴다")
        void operatorKind_everyOrganizationType_mapsToOperatorKind() {
            // Given
            List<String> mapped = new ArrayList<>();

            // When
            for (OrganizationType type : OrganizationType.values()) {
                mapped.add(type.code() + "=" + KaslRetentionAutoConfiguration.operatorKind(type));
            }

            // Then
            assertThat(mapped).containsExactly("nonprofit=NON_PROFIT", "commercial=COMMERCIAL");
        }
    }
}
