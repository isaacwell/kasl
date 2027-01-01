package dev.isaacwell.kasl.comment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.comment.internal.CommentProperties;
import dev.isaacwell.kasl.legal.CisoDesignation;
import dev.isaacwell.kasl.legal.DamageGuarantee;
import dev.isaacwell.kasl.legal.OrganizationType;
import dev.isaacwell.kasl.legal.PreventiveMeasureOperator;
import dev.isaacwell.kasl.legal.SensitiveMembership;
import dev.isaacwell.kasl.legal.SiteLegalProfile;
import dev.isaacwell.kasl.legal.SiteLegalProfiles;
import dev.isaacwell.kasl.legal.SiteSales;
import dev.isaacwell.kasl.legal.TelecomBusiness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/**
 * 사전조치의무사업자(질문 7이 예)는 댓글 폼의 불법촬영물 사전 안내를 끌 수 없다 (유통방지 고시 제8조).
 */
class CommentPreventiveNoticeTest {

    private static CommentProperties createProperties(boolean notice) {
        return new Binder(new MapConfigurationPropertySource(Map.of("kasl.comment.illegal-filming-notice",
                Boolean.toString(notice)))).bindOrCreate("kasl.comment", CommentProperties.class);
    }

    private static SiteLegalProfiles createLegal(PreventiveMeasureOperator preventive) {
        return new SiteLegalProfiles(new SiteLegalProfile(OrganizationType.COMMERCIAL, List.of(),
                SensitiveMembership.NO, TelecomBusiness.YES, DamageGuarantee.BELOW, CisoDesignation.NOT_PROVIDER,
                preventive, SiteSales.NONE));
    }

    @Nested
    @DisplayName("requireIllegalFilmingNotice 테스트")
    class RequireIllegalFilmingNoticeTest {

        @Test
        @DisplayName("사전조치의무사업자가 사전 안내를 끄면 조문과 고칠 방법을 알리고 시작하지 않는다")
        void requireIllegalFilmingNotice_preventiveYesNoticeOff_fails() {
            // Given
            CommentProperties properties = createProperties(false);
            SiteLegalProfiles legal = createLegal(PreventiveMeasureOperator.YES);

            // When / Then
            assertThatThrownBy(() -> KaslCommentAutoConfiguration.requireIllegalFilmingNotice(properties, legal))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("제8조")
                    .hasMessageContaining("true로 수정하세요");
        }

        @Test
        @DisplayName("사전조치의무사업자가 사전 안내를 켜 두면 시작한다")
        void requireIllegalFilmingNotice_preventiveYesNoticeOn_passes() {
            // Given
            CommentProperties properties = createProperties(true);
            SiteLegalProfiles legal = createLegal(PreventiveMeasureOperator.YES);

            // When / Then
            assertThatCode(() -> KaslCommentAutoConfiguration.requireIllegalFilmingNotice(properties, legal))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("사전조치의무사업자가 아니면 사전 안내를 꺼도 시작한다")
        void requireIllegalFilmingNotice_preventiveNo_passes() {
            // Given
            CommentProperties properties = createProperties(false);
            SiteLegalProfiles legal = createLegal(PreventiveMeasureOperator.NO);

            // When / Then
            assertThatCode(() -> KaslCommentAutoConfiguration.requireIllegalFilmingNotice(properties, legal))
                    .doesNotThrowAnyException();
        }
    }
}
