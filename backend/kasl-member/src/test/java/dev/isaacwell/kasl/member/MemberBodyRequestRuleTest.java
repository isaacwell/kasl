package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import dev.isaacwell.kasl.member.archfixture.ReadsRawMemberBody;
import dev.isaacwell.kasl.test.KaslArchitectureRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 사이트의 구조 규칙은 회원 모듈의 타입을 이름으로 가리킨다: 이름이 어긋나면 규칙이 조용히 꺼지므로 실제 타입으로 본다. */
class MemberBodyRequestRuleTest {

    @Nested
    @DisplayName("siteStoresSanitizedBodiesOnly 테스트")
    class SiteStoresSanitizedBodiesOnlyTest {

        @Test
        @DisplayName("회원의 편집기가 보낸 HTML을 꺼내는 사이트 코드를 잡는다")
        void check_siteReadingRawMemberHtml_fails() {
            // Given
            String fixture = ReadsRawMemberBody.class.getPackageName();
            JavaClasses classes = new ClassFileImporter().importPackages(fixture);

            // When, Then
            assertThatThrownBy(() -> KaslArchitectureRules.siteStoresSanitizedBodiesOnly(fixture)
                    .check(classes)).isInstanceOf(AssertionError.class)
                    .hasMessageContaining("ReadsRawMemberBody.read")
                    .hasMessageContaining("MemberBodyRequest.html()");
        }
    }
}
