package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 정보주체 요구, 유출 사고, 제공 기록 화면이 고르게 하는 선택지는 모두 저장되고, 화면이 막은 선택지는 서버도 받지 않는다. 선택지의 표는 프론트의 {@code save-choices.test.ts}와 함께
 * 읽는 {@code frontend/packages/kasl/test/fixtures/save-choices.json}이다. 신고 대상 아님을 고를 수 있는 답이 있도록 민감정보를 다루지 않는 사이트으로 둔다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.legal.sensitive-membership=no")
class PrivacySaveChoicesTest {

    private static final String REQUESTS = PrivacyRequestsTest.BASE;

    private static final String INCIDENTS = "/api/admin/privacy-incidents";

    private static final String HOLDS = "/api/admin/retention-holds";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestArticles articles;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private static JsonNode table(String section) throws IOException {
        return JsonMapper.builder()
                .build()
                .readTree(Files.readString(Path.of(System.getProperty("kasl.save-choices")), StandardCharsets.UTF_8))
                .get(section);
    }

    private static List<String> names(JsonNode values) {
        return values.valueStream()
                .map(JsonNode::asString)
                .toList();
    }

    private static <E extends Enum<E>> List<String> names(Class<E> type) {
        return Arrays.stream(type.getEnumConstants())
                .map(Enum::name)
                .toList();
    }

    @Nested
    @DisplayName("정보주체 요구의 선택지 테스트")
    class RequestTest {

        private static String createEntry(String channel, String kind, String relation, String extra) {
            return "{\"receivedOn\":\"" + PrivacyRequestsTest.TODAY + "\",\"channel\":\"" + channel
                    + "\",\"kinds\":[\"" + kind + "\"],\"relation\":\"" + relation
                    + "\",\"requestDetail\":\"시험 요구\",\"version\":0" + extra + "}";
        }

        private static String createProof(String proof) {
            return ",\"representativeProof\":\"" + proof + "\"" + ("OTHER".equals(proof)
                    ? ",\"representativeProofNote\":\"가족관계 자료를 봄\""
                    : "");
        }

        private static String createDecision(String outcome, String basis) {
            boolean refuses = "PARTIAL".equals(outcome) || "REFUSED".equals(outcome);
            return "{\"identityCheck\":\"회신 메일로 확인\",\"outcome\":\"" + outcome + "\",\"actionNote\":\"시험 조치\","
                    + (refuses
                            ? "\"refusalBasis\":\"" + basis + "\",\"refusalNote\":\"시험 이유\","
                                    + "\"objectionMethod\":\"이메일\","
                            : "")
                    + "\"version\":0}";
        }

        private AdminBrowser staff() {
            return admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE", "privacy-requests:UPDATE");
        }

        private static long registered(AdminBrowser admin, String kind) {
            return admin.json(admin.postJson(REQUESTS, createEntry("EMAIL", kind, "SELF", "")))
                    .get("id")
                    .asLong();
        }

        /** 그 종류의 요구를 그 결과와 근거로 정했을 때의 상태 코드. */
        private static int decide(AdminBrowser admin, String kind, String outcome, String basis) {
            return admin.postJson(REQUESTS + "/" + registered(admin, kind) + "/decision", createDecision(outcome,
                    basis))
                    .getStatus();
        }

        @Test
        @DisplayName("받은 경로와 종류는 표의 것이 모두 접수되고, 서버에만 있는 경로는 \"기록하지 않음\"뿐이다")
        void register_everyChannelAndKind_isSaved() throws IOException {
            // Given
            JsonNode table = table("request");
            AdminBrowser admin = staff();

            // When
            Map<String, Integer> statuses = new TreeMap<>();
            for (String channel : names(table.get("channels"))) {
                for (String kind : names(table.get("kinds"))) {
                    statuses.put(channel + " " + kind, admin.postJson(REQUESTS, createEntry(channel, kind, "SELF", ""))
                            .getStatus());
                }
            }

            // Then
            assertThat(statuses).allSatisfy((choice, status) -> assertThat(status).isEqualTo(201));
            assertThat(names(PrivacyRequest.Kind.class)).containsExactlyInAnyOrderElementsOf(names(table.get(
                    "kinds")));
            assertThat(names(PrivacyRequest.Channel.class)).filteredOn(name -> !"UNRECORDED".equals(name))
                    .containsExactlyInAnyOrderElementsOf(names(table.get("channels")));
        }

        @Test
        @DisplayName("요구한 사람마다 표의 확인 서류만 접수되고 다른 서류는 받지 않는다")
        void register_everyProof_matchesTable() throws IOException {
            // Given
            JsonNode proofs = table("request").get("proofs");
            AdminBrowser admin = staff();

            // When
            Map<String, List<String>> saved = new TreeMap<>();
            for (String relation : names(PrivacyRequest.Relation.class)) {
                saved.put(relation, names(PrivacyRequest.RepresentativeProof.class).stream()
                        .filter(proof -> admin.postJson(REQUESTS, createEntry("EMAIL", "ACCESS", relation, createProof(
                                proof)))
                                .getStatus() == 201)
                        .toList());
            }

            // Then
            Map<String, List<String>> expected = new TreeMap<>();
            proofs.propertyStream()
                    .forEach(entry -> expected.put(entry.getKey(), names(entry.getValue())));
            assertThat(saved).isEqualTo(expected);
        }

        @Test
        @DisplayName("요구 종류마다 표의 결과만 저장되고 다른 결과는 받지 않는다")
        void decide_everyOutcome_matchesTable() throws IOException {
            // Given
            JsonNode table = table("request");
            AdminBrowser admin = staff();

            // When
            Map<String, List<String>> saved = new TreeMap<>();
            Map<String, List<String>> expected = new TreeMap<>();
            for (String kind : names(table.get("kinds"))) {
                expected.put(kind, names(table.get("outcomes")
                        .get(kind)));
                saved.put(kind, names(PrivacyRequest.Outcome.class).stream()
                        .filter(outcome -> decide(admin, kind, outcome, "OTHER_LAW") == 200)
                        .toList());
            }

            // Then
            assertThat(saved).isEqualTo(expected);
        }

        @Test
        @DisplayName("거절 근거는 화면이 읽는 목록에서 고를 수 있는 것이 모두 저장되고 나머지는 받지 않는다")
        void decide_everyRefusalBasis_matchesProfileAndTable() throws IOException {
            // Given
            JsonNode table = table("request");
            AdminBrowser admin = staff();
            JsonNode offered = admin.json(admin.get(REQUESTS + "/profile"))
                    .get("refusalBases");

            // When
            Map<String, List<String>> saved = new TreeMap<>();
            Map<String, List<String>> shown = new TreeMap<>();
            Map<String, List<String>> expected = new TreeMap<>();
            for (String kind : names(table.get("kinds"))) {
                expected.put(kind, names(table.get("refusalBases")
                        .get(kind)));
                shown.put(kind, offered.valueStream()
                        .filter(basis -> !basis.get("publicOnly")
                                .asBoolean() && names(basis.get("kinds")).contains(kind))
                        .map(basis -> basis.get("basis")
                                .asString())
                        .toList());
                saved.put(kind, names(PrivacyRequest.RefusalBasis.class).stream()
                        .filter(basis -> decide(admin, kind, "REFUSED", basis) == 200)
                        .toList());
            }

            // Then
            assertThat(shown).isEqualTo(expected);
            assertThat(saved).isEqualTo(expected);
        }

        @Test
        @DisplayName("보류에 이어진 요구에는 표의 결과만 저장된다(정보 없음은 받지 않는다)")
        void decide_heldRequest_matchesTable() throws IOException {
            // Given
            List<String> expected = names(table("request").get("outcomesOfHeld")
                    .get("ACCESS"));
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            List<String> saved = names(PrivacyRequest.Outcome.class).stream()
                    .filter(outcome -> admin.postJson(REQUESTS + "/" + createHeldRequest(admin) + "/decision",
                            createDecision(outcome, "A35_4_1"))
                            .getStatus() == 200)
                    .toList();

            // Then
            assertThat(saved).isEqualTo(expected);
        }

        private long createHeldRequest(AdminBrowser admin) {
            long holdId = admin.json(admin.postJson(HOLDS, "{\"targetType\":\"" + TestContentFeatures.ARTICLE
                    + "\",\"targetId\":" + articles.create("보류할 글") + ",\"basis\":\"OTHER\",\"reason\":\"시험 보류\","
                    + "\"reference\":\"시험-2026-0199\",\"expiresOn\":\"" + KstTime.today(clock)
                            .plusDays(30)
                    + "\"" + RetentionHoldRequests.requiredFields("OTHER") + "}"))
                    .get("id")
                    .asLong();
            return admin.json(admin.postJson(HOLDS + "/" + holdId + "/access-request", "{\"requestedOn\":\""
                    + PrivacyRequestsTest.TODAY + "\",\"channel\":\"EMAIL\"}"))
                    .at("/accessRequests/0/id")
                    .asLong();
        }
    }

    @Nested
    @DisplayName("유출 사고의 선택지 테스트")
    class IncidentTest {

        private static String createIncident(String kind, String group, String sensitive, String intrusion,
                int subjects, String report, String intrusionReport) {
            return "{\"title\":\"시험 사고\",\"kind\":\"" + kind + "\",\"knownAt\":\"2026-01-01T00:00:00Z\","
                    + "\"knownHow\":\"시험용 경위\",\"affectedGroups\":[\"" + group + "\"],\"subjectEstimate\":" + subjects
                    + ",\"sensitiveOrUnique\":\"" + sensitive + "\",\"externalIntrusion\":\"" + intrusion
                    + "\",\"reportStatus\":\"" + report + "\"" + ("REPORTED".equals(report)
                            ? ",\"reportedAt\":\"2026-01-01T00:00:00Z\""
                            : "")
                    + ",\"reportNote\":\"시험 메모\"" + ("NO".equals(intrusion)
                            ? ""
                            : ",\"intrusionReportStatus\":\"" + intrusionReport + "\",\"intrusionReportNote\":\"시험 메모\""
                                    + ("REPORTED".equals(intrusionReport)
                                            ? ",\"intrusionReportedAt\":\"2026-01-01T00:00:00Z\""
                                            : ""))
                    + ",\"version\":0}";
        }

        @Test
        @DisplayName("종류와 무리, 신고 상태는 표의 것이 서버의 것과 같고 모두 저장된다")
        void open_everyKindGroupAndStatus_isSaved() throws IOException {
            // Given
            JsonNode table = table("incident");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            Map<String, Integer> statuses = new TreeMap<>();
            for (String kind : names(table.get("kinds"))) {
                for (String group : names(table.get("groups"))) {
                    statuses.put(kind + " " + group,
                            admin.postJson(INCIDENTS, createIncident(kind, group, "NO", "NO", 1,
                                    "PENDING", ""))
                                    .getStatus());
                }
            }
            for (String intrusion : List.of("YES", "UNKNOWN")) {
                for (String status : names(table.get("intrusionReportStatuses"))) {
                    statuses.put(intrusion + " " + status, admin.postJson(INCIDENTS, createIncident("BREACH", "MEMBERS",
                            "NO", intrusion, 1, "PENDING", status))
                            .getStatus());
                }
            }

            // Then
            assertThat(statuses).allSatisfy((choice, status) -> assertThat(status).isEqualTo(201));
            assertThat(List.of(names(PrivacyIncident.IncidentKind.class), names(PrivacyIncident.Group.class), names(
                    PrivacyIncident.Answer.class), names(PrivacyIncident.ReportStatus.class),
                    names(
                            PrivacyIncident.IntrusionReportStatus.class)))
                    .containsExactly(names(table.get("kinds")),
                            names(table.get("groups")), names(table.get("answers")), names(table.get(
                                    "reportStatuses")),
                            names(table.get("intrusionReportStatuses")));
        }

        @Test
        @DisplayName("민감정보 여부, 외부 접근, 인원, 신고 상태의 모든 조합에서 신고 대상 아님만 표의 답에서 받고 나머지는 늘 저장된다")
        void open_everyReportStatus_matchesTable() throws IOException {
            // Given
            JsonNode table = table("incident");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            List<String> notRequired = table.get("notRequiredAllowed")
                    .valueStream()
                    .map(row -> row.get("sensitiveOrUnique")
                            .asString() + " "
                            + row.get("externalIntrusion")
                                    .asString()
                            + " " + row.get("subjects")
                                    .asInt())
                    .toList();

            // When
            Map<String, Integer> statuses = new TreeMap<>();
            Map<String, Integer> expected = new TreeMap<>();
            for (String sensitive : names(table.get("answers"))) {
                for (String intrusion : names(table.get("answers"))) {
                    for (JsonNode subjects : table.get("subjects")) {
                        for (String report : names(table.get("reportStatuses"))) {
                            String answer = sensitive + " " + intrusion + " " + subjects.asInt();
                            statuses.put(answer + " " + report, admin.postJson(INCIDENTS, createIncident("BREACH",
                                    "MEMBERS", sensitive, intrusion, subjects.asInt(), report, "PENDING"))
                                    .getStatus());
                            expected.put(answer + " " + report, "NOT_REQUIRED".equals(report) && !notRequired.contains(
                                    answer) ? 400 : 201);
                        }
                    }
                }
            }

            // Then
            assertThat(statuses).isEqualTo(expected);
        }

        @Test
        @DisplayName("직접 알림과 게시의 기록은 통지의 종류마다 모두 저장된다")
        void recordNotice_everyKindAndChannel_isSaved() throws IOException {
            // Given
            JsonNode table = table("incident");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = admin.json(admin.postJson(INCIDENTS, createIncident("POSSIBILITY", "MEMBERS", "NO", "NO", 1,
                    "PENDING", "")))
                    .get("id")
                    .asLong();

            // When
            Map<String, Integer> statuses = new TreeMap<>();
            int version = 0;
            for (String channel : names(table.get("recordChannels"))) {
                for (String kind : names(table.get("noticeKinds"))) {
                    statuses.put(channel + " " + kind, admin.postJson(INCIDENTS + "/" + id + "/notices",
                            "{\"kind\":\"" + kind + "\",\"channel\":\"" + channel
                                    + "\",\"noticedAt\":\"2026-01-01T00:00:00Z\"," + ("MANUAL".equals(channel)
                                            ? "\"manualMethod\":\"전화\","
                                            : "\"postingLocation\":\"공지사항\",\"postingUntil\":\"2026-01-31\",")
                                    + "\"version\":" + version
                                    + ("FOLLOW_UP".equals(kind) ? ",\"purpose\":\"UPDATE\"" : "") + ","
                                    + NoticeDraftFixture.OTHER_TEXT + "}")
                            .getStatus());
                    version++;
                }
            }

            // Then
            assertThat(statuses).allSatisfy((choice, status) -> assertThat(status).isEqualTo(200));
            assertThat(names(PrivacyIncident.NoticeKind.class)).isEqualTo(names(table.get("noticeKinds")));
        }
    }

    @Nested
    @DisplayName("제공 기록의 선택지 테스트")
    class ProvisionTest {

        private static final String PROVISIONS = "/api/admin/privacy-provisions";

        /** {@code request}와 {@code basis}가 빈 글이면 그 칸을 보내지 않는다. 근거는 영장이거나 제18조 제2항의 호다. */
        private static String createProvision(String useType, String status, String request, String basis,
                String visibility) {
            boolean provided = "PROVIDED".equals(status);
            boolean warrant = "WARRANT".equals(basis);
            return "{\"useType\":\"" + useType + "\",\"status\":\"" + status + "\"," + (request.isEmpty()
                    ? ""
                    : "\"requestType\":\"" + request + "\",")
                    + (basis.isEmpty()
                            ? ""
                            : "\"basisArticle\":\"" + (warrant ? "WARRANT\"," : "A18_2\",\"basisItem\":" + basis + ",")
                                    + "\"legalBasisNote\":\"시험 조문\",")
                    + (provided
                            ? "\"providedOn\":\"2026-01-01\",\"limitationRequest\":\"시험 요청\",\"visibility\":\""
                                    + visibility + "\","
                                    + ("HIDDEN".equals(visibility) ? "\"hiddenBasis\":\"시험 근거\"," : "")
                                    + "\"choiceReason\":\"시험 이유\","
                            : "")
                    + "\"recipientOrg\":\"가상경찰서\",\"purpose\":\"시험 목적\",\"items\":\"이메일\","
                    + ProvisionLedgerTest.UNLISTED + ",\"version\":0}";
        }

        @Test
        @DisplayName("이용 구분, 요청, 처리 상태의 모든 조합에서 제공했으면 화면이 준 근거가 있을 때만, 제공하지 않았으면 근거가 없을 때만 저장되고, 영장 요구는 임의제출 요청에만 저장된다")
        void record_everyChoice_matchesTable() throws IOException {
            // Given
            JsonNode table = table("provision");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            List<String> withBasis = names(table.get("statusesWithBasis"));
            List<String> voluntaryOnly = names(table.get("statusesForVoluntaryOnly"));
            List<String> items = table.get("basisItems")
                    .valueStream()
                    .map(item -> String.valueOf(item.asInt()))
                    .toList();
            List<String> requests = Stream.concat(Stream.of(""), names(table.get("requestTypes")).stream())
                    .toList();
            List<String> bases = Stream.concat(Stream.of("", "WARRANT"), items.stream())
                    .toList();

            // When
            Map<String, Integer> statuses = new TreeMap<>();
            Map<String, Integer> expected = new TreeMap<>();
            for (String useType : names(table.get("useTypes"))) {
                for (String status : names(table.get("statuses"))) {
                    for (String request : requests) {
                        for (String basis : bases) {
                            for (String visibility : names(table.get("visibilities"))) {
                                String choice = String.join(" ", useType, status, request, basis, visibility);
                                // 영장은 영장 요청에만, 호는 그 밖의 기록에만 짝이 맞는다
                                boolean matches = withBasis.contains(status)
                                        ? !basis.isEmpty() && "WARRANT".equals(request) == "WARRANT".equals(basis)
                                        : basis.isEmpty() && (!voluntaryOnly.contains(status)
                                                || "VOLUNTARY".equals(request));
                                expected.put(choice, matches ? 201 : 400);
                                statuses.put(choice, admin.postJson(PROVISIONS, createProvision(useType, status,
                                        request, basis, visibility))
                                        .getStatus());
                            }
                        }
                    }
                }
            }

            // Then
            assertThat(statuses).isEqualTo(expected);
        }

        @Test
        @DisplayName("고르게 하는 이름은 서버의 것과 같고, 화면이 읽는 목록에서 고를 수 있는 호는 표의 것이다")
        void profile_matchesTable() throws IOException {
            // Given
            JsonNode table = table("provision");
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            List<Integer> selectable = admin.json(admin.get(PROVISIONS + "/profile"))
                    .get("bases")
                    .valueStream()
                    .filter(basis -> "A18_2".equals(basis.get("article")
                            .asString()) && basis.get("selectable")
                                    .asBoolean())
                    .map(basis -> basis.get("item")
                            .asInt())
                    .toList();

            // Then
            assertThat(selectable).isEqualTo(table.get("basisItems")
                    .valueStream()
                    .map(JsonNode::asInt)
                    .toList());
            assertThat(List.of(names(PrivacyProvision.UseType.class), names(PrivacyProvision.ProvisionStatus.class),
                    names(
                            PrivacyProvision.Visibility.class)))
                    .containsExactly(names(table.get("useTypes")), names(table.get("statuses")), names(table.get(
                            "visibilities")));
        }
    }
}
