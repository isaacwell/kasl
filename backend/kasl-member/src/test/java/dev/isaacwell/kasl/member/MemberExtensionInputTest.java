package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.MemberExtensionInputTest.ClubConfig;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 글이 아닌 칸(선택, 날짜, 체크, 수)이 있는 부가 정보를 API로 주고받는 것과, 저장된 값을 읽지 못할 때. 값을 저장하는 곳은 메모리다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
@Import(ClubConfig.class)
class MemberExtensionInputTest {

    private static final String ME = "/api/member/me";

    private static final String CLUB = ME + "/extensions/club";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ClubExtension club;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
        club.unreadable = false;
    }

    private AdminBrowser createMember(String name) {
        return MemberFixtures.activeMember(admins, mails, MemberFixtures.email(name), "동호회원");
    }

    private static MockHttpServletResponse save(AdminBrowser member, String json) {
        return member.putJson(CLUB + "?version=" + MemberFixtures.version(member), json);
    }

    @Test
    @DisplayName("선택·날짜·체크·수 칸을 저장하고, 내 정보가 같은 모양으로 돌려준다")
    void updateExtension_typedFields_roundTrips() {
        // Given
        AdminBrowser member = createMember("club-types");
        String json = "{\"region\":\"BUSAN\",\"joined\":\"2020-03-01\",\"leader\":true,\"term\":7}";

        // When
        MockHttpServletResponse response = save(member, json);

        // Then
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(member.json(member.get(ME))
                .get("extensions")
                .get("club")
                .toString()).isEqualTo(json);
    }

    @Test
    @DisplayName("날짜와 수로 읽지 못하는 값은 400이고 어느 칸인지 알린다. 저장된 값은 그대로다")
    void updateExtension_unreadableInput_reportsFieldAndKeepsStored() {
        // Given
        AdminBrowser member = createMember("club-invalid");
        save(member, "{\"region\":\"SEOUL\",\"joined\":\"2020-03-01\",\"leader\":false,\"term\":7}");

        // When
        MockHttpServletResponse response = save(member,
                "{\"region\":\"SEOUL\",\"joined\":\"incomplete\",\"leader\":false,\"term\":\"1.5\"}");

        // Then
        JsonNode errors = member.json(response)
                .get("errors");
        assertThat(response.getStatus() + " " + errors.get(0)
                .get("field")
                .asString() + " "
                + errors.get(1)
                        .get("field")
                        .asString())
                .isEqualTo("400 extensions.club.joined extensions.club.term");
        assertThat(club.stored).containsValue(new Club(Region.SEOUL, LocalDate.of(2020, 3, 1), false, 7));
    }

    @Test
    @DisplayName("저장된 값을 읽지 못해도 내 정보가 열리고, 그 부가 정보의 저장은 거부해 값을 지우지 않는다")
    void updateExtension_storedValueUnreadable_isRefused() {
        // Given
        AdminBrowser member = createMember("club-unreadable");
        save(member, "{\"region\":\"SEOUL\",\"joined\":null,\"leader\":false,\"term\":null}");
        club.unreadable = true;

        // When
        MockHttpServletResponse me = member.get(ME);
        MockHttpServletResponse saved = save(member,
                "{\"region\":null,\"joined\":null,\"leader\":true,\"term\":null}");

        // Then
        assertThat(me.getStatus() + " " + member.json(me)
                .get("unreadableExtensions")
                .get(0)
                .asString() + " " + saved.getStatus()).isEqualTo("200 club 409");
        assertThat(club.stored).containsValue(new Club(Region.SEOUL, null, false, null));
    }

    enum Region {
        SEOUL, BUSAN
    }

    record Club(
            @MemberField(value = MemberFieldClass.GENERAL, label = "site.member.club.region") @Nullable Region region,
            @MemberField(value = MemberFieldClass.GENERAL, label = "site.member.club.joined") @Nullable LocalDate joined,
            @MemberField(value = MemberFieldClass.GENERAL, label = "site.member.club.leader") boolean leader,
            @MemberField(value = MemberFieldClass.GENERAL, label = "site.member.club.term") @Nullable @Min(1) @Max(99) Integer term) {
    }

    static final class ClubExtension implements MemberExtension<Club> {

        private final Map<Long, Club> stored = new ConcurrentHashMap<>();

        /** 저장된 상수를 사이트가 없앤 것처럼 {@code find}가 실패한다. */
        private boolean unreadable;

        @Override
        public String key() {
            return "club";
        }

        @Override
        public Class<Club> type() {
            return Club.class;
        }

        @Override
        public @Nullable Club find(long memberId) {
            if (unreadable) {
                throw new IllegalArgumentException("No enum constant");
            }
            return stored.get(memberId);
        }

        @Override
        public void save(long memberId, Club value) {
            stored.put(memberId, value);
        }

        @Override
        public void delete(long memberId) {
            stored.remove(memberId);
        }
    }

    /** 메모리에 저장하는 부가 정보. */
    @TestConfiguration(proxyBeanMethods = false)
    static class ClubConfig {

        @Bean
        ClubExtension clubExtension() {
            return new ClubExtension();
        }
    }
}
