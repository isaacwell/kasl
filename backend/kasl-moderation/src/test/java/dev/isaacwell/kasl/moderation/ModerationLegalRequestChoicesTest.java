package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.LegalRequestBasis;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.LegalAction;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.ObjectionResult;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.Opinion;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 기관 요청 화면이 보이는 선택지는 모두 저장된다: 화면은 근거와 요청 내용을 {@code /bases}에서, 할 수 있는 일과 이의신청 결과를 요청의 응답에서 받아 그대로 보인다. 근거마다 닿을 수 있는 단계를
 * 모두 돌며 보이는 선택지를 하나씩 저장해 본다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ModerationLegalRequestChoicesTest {

    private static final String ADMIN = "/api/admin/legal-requests";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private GuestPosts posts;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts.reset();
        // 2026-04-06(월) 9시(한국 시간)
        clock.set(Instant.parse("2026-04-06T00:00:00Z"));
    }

    /** 화면에서 고른 일 하나와 그 일에 함께 보이는 칸. */
    private record Choice(LegalAction action, String fields) {

        String body(long version) {
            return "{\"action\":\"" + action + "\"" + fields + ",\"version\":" + version + "}";
        }
    }

    /** 등록 화면에 적은 요청 본문. */
    private static String createForm(JsonNode basis, JsonNode measure, boolean yes, Opinion opinion) {
        StringBuilder form = new StringBuilder("\"basis\":\"" + basis.get("basis")
                .asString() + "\",\"measure\":\""
                + measure.get("measure")
                        .asString()
                + "\",\"receivedOn\":\"2026-04-06\"");
        if (basis.get("dueRequired")
                .asBoolean()) {
            form.append(",\"dueOn\":\"2026-04-08\"");
        }
        if (basis.get("optional")
                .asBoolean()) {
            form.append(",\"comply\":" + yes + ",\"complyReason\":\"시험 이유\"");
        }
        if (basis.get("opinion")
                .asBoolean()) {
            form.append(",\"opinion\":\"" + opinion + "\"");
        }
        if ("CHOOSE".equals(measure.get("authorNotice")
                .asString())) {
            form.append(",\"notifyAuthor\":" + yes + ",\"notifyReason\":\"시험 이유\"");
        }
        if ("COPYRIGHT_TAKEDOWN".equals(basis.get("basis")
                .asString())) {
            return form.append(",\"work\":\"시험 저작물\",\"claimant\":{\"name\":\"시험권리자\","
                    + "\"email\":\"claimant@example.com\"}")
                    .toString();
        }
        return form.append(",\"requester\":\"시험기관\"")
                .toString();
    }

    private static List<Choice> createChoices(JsonNode view) {
        List<Choice> choices = new ArrayList<>();
        for (JsonNode node : view.get("actions")) {
            LegalAction action = LegalAction.valueOf(node.asString());
            switch (action) {
                case OBJECTION_RESULT -> {
                    for (JsonNode result : view.get("objectionResults")) {
                        choices.add(new Choice(action, ",\"objectionResult\":\"" + result.asString() + "\""));
                    }
                }
                case RESUME_REQUESTED -> choices.add(new Choice(action,
                        ",\"party\":{\"name\":\"시험게시자\",\"email\":\"author@example.com\"}"));
                case RESUME_DECISION -> {
                    choices.add(new Choice(action, ",\"accept\":true,\"resumeOn\":\"2026-04-14\""));
                    choices.add(new Choice(action,
                            ",\"accept\":false,\"notifyRejection\":true,\"reason\":\"시험 이유\""));
                    choices.add(new Choice(action,
                            ",\"accept\":false,\"notifyRejection\":false,\"reason\":\"시험 이유\""));
                }
                case KEEP -> choices.add(new Choice(action, ",\"reason\":\"소송 중\",\"recheckOn\":\"2026-05-06\""));
                case SUIT_FILED -> choices.add(new Choice(action, ",\"channel\":\"시험지방법원\",\"result\":\"2026가합1\""));
                case AUTHOR_NOTIFIED, AUTHOR_OBJECTION, WARNING_DELIVERED, CLAIMANT_NOTIFIED, COPY_SENT -> choices
                        .add(new Choice(action, ",\"channel\":\"전화\""));
                case NOTE, NOT_SUSPENDED, RESTORE -> choices.add(new Choice(action, ",\"note\":\"시험 메모\""));
                default -> choices.add(new Choice(action, ""));
            }
        }
        return choices;
    }

    private JsonNode register(AdminBrowser admin, String form) {
        MockHttpServletResponse response = admin.postJson(ADMIN, "{" + form + ",\"targets\":[{\"targetType\":\""
                + GuestPosts.TYPE + "\",\"targetId\":" + posts.create() + "}]}");
        assertThat(response.getStatus()).as("등록: " + form)
                .isEqualTo(201);
        return admin.json(response)
                .get("requests")
                .get(0);
    }

    private static MockHttpServletResponse act(AdminBrowser admin, JsonNode view, Choice choice) {
        return admin.postJson(ADMIN + "/" + view.get("id")
                .asLong() + "/actions", choice.body(
                        view.get("version")
                                .asLong()));
    }

    private JsonNode replay(AdminBrowser admin, String form, List<Choice> path) {
        JsonNode view = register(admin, form);
        for (Choice choice : path) {
            view = admin.json(act(admin, view, choice));
        }
        return view;
    }

    private static String state(JsonNode view) {
        return view.get("measure") + " " + view.get("status") + " " + view.get("stage") + " " + view.get("blocked")
                + " " + view.get("actions");
    }

    private static List<Choice> append(List<Choice> path, Choice choice) {
        List<Choice> next = new ArrayList<>(path);
        next.add(choice);
        return next;
    }

    @Nested
    @DisplayName("act 테스트")
    class ActTest {

        @ParameterizedTest
        @EnumSource(LegalRequestBasis.class)
        @DisplayName("근거의 요청 내용마다 닿을 수 있는 모든 단계에서, 응답이 할 수 있다고 한 일은 모두 저장된다")
        void act_everyOfferedChoice_isSaved(LegalRequestBasis basis) {
            // Given
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
            List<String> refused = new ArrayList<>();
            // 응답의 모습이 같은 단계는 한 번만 돈다(답만 다른 등록이 같은 단계에 닿는다)
            Set<String> seen = new HashSet<>();
            for (String form : forms(admin, basis)) {
                Deque<List<Choice>> paths = new ArrayDeque<>();
                paths.add(List.of());

                // When
                while (!paths.isEmpty()) {
                    List<Choice> path = paths.remove();
                    JsonNode reached = replay(admin, form, path);
                    if (!seen.add(state(reached))) {
                        continue;
                    }
                    for (Choice choice : createChoices(reached)) {
                        MockHttpServletResponse response = act(admin, replay(admin, form, path), choice);
                        if (response.getStatus() == 200) {
                            paths.add(append(path, choice));
                        } else {
                            refused.add(form + " " + path + " " + choice + " -> " + response.getStatus());
                        }
                    }
                }
            }
            outbox.deliverPending();

            // Then
            assertThat(refused).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(value = LegalRequestBasis.class, names = {"ELECTION", "KCSC_CORRECTION"})
        @DisplayName("이의신청 결과는 응답이 고를 수 있다고 한 것만 받고, 그 밖의 결과는 400으로 받지 않는다")
        void act_objectionResultNotOffered_rejected(LegalRequestBasis basis) {
            // Given
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
            Choice objection = new Choice(LegalAction.SITE_OBJECTION, "");
            for (String form : forms(admin, basis)) {
                JsonNode view = replay(admin, form, List.of(objection));
                Set<ObjectionResult> hidden = EnumSet.allOf(ObjectionResult.class);
                view.get("objectionResults")
                        .forEach(result -> hidden.remove(ObjectionResult.valueOf(result.asString())));

                // When
                List<Integer> statuses = hidden.stream()
                        .map(result -> act(admin, view, new Choice(LegalAction.OBJECTION_RESULT,
                                ",\"objectionResult\":\"" + result + "\"")).getStatus())
                        .toList();

                // Then
                assertThat(statuses).isNotEmpty()
                        .containsOnly(400);
            }
        }

        private List<String> forms(AdminBrowser admin, LegalRequestBasis basis) {
            List<String> forms = new ArrayList<>();
            for (JsonNode view : admin.json(admin.get(ADMIN + "/bases"))) {
                if (!basis.name()
                        .equals(view.get("basis")
                                .asString())) {
                    continue;
                }
                for (JsonNode measure : view.get("measures")) {
                    for (boolean yes : List.of(true, false)) {
                        for (Opinion opinion : Arrays.asList(Opinion.values())) {
                            forms.add(createForm(view, measure, yes, opinion));
                        }
                    }
                }
            }
            return forms.stream()
                    .distinct()
                    .toList();
        }
    }
}
