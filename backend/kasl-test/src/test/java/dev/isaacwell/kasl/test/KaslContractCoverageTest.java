package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class KaslContractCoverageTest {

    @Nested
    @DisplayName("problems 테스트")
    class ProblemsTest {

        @Test
        @DisplayName("사이트의 보류 종류와 신고 대상마다 계약 테스트가 있으면 문제가 없다")
        void problems_allCovered_returnsEmpty() {
            // Given
            Map<String, String> holds = Map.of("member-post", "org.example.MemberPostFeature");
            Map<String, String> reports = Map.of("member-post", "org.example.MemberPostService");

            // When
            List<String> problems = KaslContractCoverage.problems(holds, reports, Set.of("member-post"), Set.of(
                    "member-post"));

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("사본 계약 테스트가 없는 보류 종류와 수정 계약 테스트가 없는 신고 대상을 이름과 선언한 클래스로 알린다")
        void problems_missingContracts_namesTypeAndOwner() {
            // Given
            Map<String, String> holds = Map.of("counsel", "org.example.CounselFeature", "member-post",
                    "org.example.MemberPostFeature");
            Map<String, String> reports = Map.of("club-post", "org.example.ClubPostService");

            // When
            List<String> problems = KaslContractCoverage.problems(holds, reports, Set.of("member-post"), Set.of(
                    "member-post"));

            // Then
            assertThat(problems).hasSize(2);
            assertThat(problems.get(0)).contains("'counsel'", "org.example.CounselFeature", "HoldSnapshotContractTest");
            assertThat(problems.get(1)).contains("'club-post'", "org.example.ClubPostService",
                    "ReportEditContractTest", "notEditable");
        }
    }

    @Nested
    @DisplayName("memberBodyProblems 테스트")
    class MemberBodyProblemsTest {

        @Test
        @DisplayName("회원이 쓰는 본문마다 계약 테스트가 있으면 문제가 없고, 없으면 종류와 선언한 클래스를 알린다")
        void memberBodyProblems_missing_namesTypeAndOwner() {
            // Given
            Map<String, String> bodies = Map.of("member-post", "org.example.MemberPostFeature", "club-post",
                    "org.example.ClubPostFeature");

            // When
            List<String> problems = KaslContractCoverage.memberBodyProblems(bodies, Set.of("member-post"));

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("'club-post'", "org.example.ClubPostFeature", "MemberBodyContractTest");
        }
    }

    @Nested
    @DisplayName("publicContentProblems 테스트")
    class PublicContentProblemsTest {

        @Test
        @DisplayName("비회원에게 공개하는 회원 글마다 계약 테스트가 있으면 문제가 없고, 없으면 종류와 선언한 클래스를 알린다")
        void publicContentProblems_missing_namesTypeAndOwner() {
            // Given
            Map<String, String> bodies = Map.of("story", "org.example.StoryFeature", "review",
                    "org.example.ReviewFeature");

            // When
            List<String> problems = KaslContractCoverage.publicContentProblems(bodies, Set.of("story"));

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("'review'", "org.example.ReviewFeature", "MemberPublicContentContractTest");
        }
    }

    @Nested
    @DisplayName("exposureProblems 테스트")
    class ExposureProblemsTest {

        @Test
        @DisplayName("노출 점검의 대상마다 계약 테스트가 있으면 문제가 없고, 없으면 종류와 클래스를 알린다")
        void exposureProblems_missing_namesTypeAndOwner() {
            // Given
            Map<String, String> exposures = Map.of("member-post", "org.example.MemberPostExposureSource", "club-post",
                    "org.example.ClubPostExposureSource");

            // When
            List<String> problems = KaslContractCoverage.exposureProblems(exposures, Set.of("member-post"));

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("'club-post'", "org.example.ClubPostExposureSource", "ExposureHiddenContractTest");
        }
    }

    @Nested
    @DisplayName("subjectProblems 테스트")
    class SubjectProblemsTest {

        @Test
        @DisplayName("정보주체의 종류마다 계약 테스트가 있으면 문제가 없고, 없으면 종류와 선언한 클래스를 알린다")
        void subjectProblems_missing_namesTypeAndOwner() {
            // Given
            Map<String, String> subjects = Map.of("counsel", "org.example.CounselFeature", "sponsor",
                    "org.example.SponsorFeature");

            // When
            List<String> problems = KaslContractCoverage.subjectProblems(subjects, Set.of("counsel"));

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("'sponsor'", "org.example.SponsorFeature", "DataSubjectKindContractTest");
        }
    }

    @Nested
    @DisplayName("paymentProblems 테스트")
    class PaymentProblemsTest {

        @Test
        @DisplayName("결제대행 업체의 구현마다 계약 테스트가 있으면 문제가 없고, 없으면 이름과 클래스, 상속할 테스트를 알린다")
        void paymentProblems_missing_namesKeyAndOwner() {
            // Given
            Map<String, String> providers = Map.of("first", "org.example.FirstProvider", "second",
                    "org.example.SecondProvider");

            // When
            List<String> problems = KaslContractCoverage.paymentProblems(providers, Set.of("first"), "결제대행 업체의 구현",
                    "PaymentProviderContractTest");

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("'second'", "org.example.SecondProvider", "PaymentProviderContractTest",
                            "providerKey()");
        }
    }

    @Nested
    @DisplayName("tradeProblems 테스트")
    class TradeProblemsTest {

        @Test
        @DisplayName("거래 기록마다 계약 테스트가 있으면 문제가 없다")
        void tradeProblems_covered_returnsEmpty() {
            // Given
            Map<String, String> records = Map.of("order", "org.example.Orders");

            // When
            List<String> problems = KaslContractCoverage.tradeProblems(records, Set.of(), Set.of("order"), Set.of());

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("계약 테스트가 없는 거래 기록을 이름과 클래스로 알린다")
        void tradeProblems_missing_namesKeyAndOwner() {
            // Given
            Map<String, String> records = Map.of("order", "org.example.Orders", "refund", "org.example.Refunds");

            // When
            List<String> problems = KaslContractCoverage.tradeProblems(records, Set.of(), Set.of("order"), Set.of());

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("'refund'", "org.example.Refunds", "TradeRecordContractTest");
        }

        @Test
        @DisplayName("구매자 정보가 없는 표시·광고 기록은 두 계약 테스트 가운데 하나만 있으면 된다")
        void tradeProblems_withoutBuyer_acceptsEitherContract() {
            // Given
            Map<String, String> records = Map.of("campaign", "org.example.Campaigns", "banner", "org.example.Banners");

            // When
            List<String> problems = KaslContractCoverage.tradeProblems(records, Set.of("campaign", "banner"), Set.of(
                    "campaign"), Set.of("banner"));

            // Then
            assertThat(problems).isEmpty();
        }

        @Test
        @DisplayName("구매자가 있는 기록은 표시·광고 기록의 계약 테스트로 대신할 수 없다")
        void tradeProblems_buyerWithAdvertisementContract_isRejected() {
            // Given
            Map<String, String> records = Map.of("order", "org.example.Orders");

            // When
            List<String> problems = KaslContractCoverage.tradeProblems(records, Set.of(), Set.of(), Set.of("order"));

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("'order'", "TradeRecordContractTest를 상속", "ADVERTISEMENT뿐이고 items()가 비어 있을 때만");
        }

        @Test
        @DisplayName("계약 테스트가 없는 표시·광고 기록에는 상속할 수 있는 두 테스트를 모두 알린다")
        void tradeProblems_withoutBuyerMissing_namesBothContracts() {
            // Given
            Map<String, String> records = Map.of("campaign", "org.example.Campaigns");

            // When
            List<String> problems = KaslContractCoverage.tradeProblems(records, Set.of("campaign"), Set.of(), Set
                    .of());

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("'campaign'", "AdvertisementRecordContractTest", "TradeRecordContractTest");
        }
    }

    @Nested
    @DisplayName("inboundProblems 테스트")
    class InboundProblemsTest {

        @Test
        @DisplayName("계약 테스트가 없는 외부 서버의 주소만, 상속할 클래스와 함께 알린다")
        void inboundProblems_missing_isReported() {
            // Given
            Map<String, String> calls = Map.of("partner", "org.example.PartnerController", "delivery",
                    "org.example.DeliveryController");

            // When
            List<String> problems = KaslContractCoverage.inboundProblems(calls, Set.of("partner"),
                    InboundLookupContractTest.class);

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("'delivery'", "org.example.DeliveryController", "InboundLookupContractTest");
        }
    }
}
