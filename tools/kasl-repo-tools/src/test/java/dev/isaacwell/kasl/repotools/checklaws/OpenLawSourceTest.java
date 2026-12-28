package dev.isaacwell.kasl.repotools.checklaws;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.repotools.checkpins.Http;

/** 국가법령정보센터 응답 읽기. 견본은 공식 안내의 응답 항목으로 만든 것이고 실제 응답이 아니다. */
class OpenLawSourceTest {

    private static final String KEY = "fake key";

    private static final LawList.Row LAW = LawFixtures.rows(LawFixtures.LAWS)
            .getFirst();

    private static final LawList.Row RULE = LawFixtures.rows(
            "R-SAFE admrul id=73493 no=2026-9 ef=2026-07-01 checked=- at=x name=안전성 확보조치 기준")
            .getFirst();

    private static final String LAW_ITEM = """
            <law id="%s"><현행연혁코드>%s</현행연혁코드><법령명한글><![CDATA[개인정보 보호법]]></법령명한글><법령ID>%s</법령ID>
            <공포일자>20260310</공포일자><공포번호>%s</공포번호><시행일자>%s</시행일자></law>""";

    private static String laws(int total, String... items) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><LawSearch><target>eflaw</target><totalCnt>" + total
                + "</totalCnt><page>1</page>" + String.join("", items) + "</LawSearch>";
    }

    private static List<LawSource.Version> read(LawList.Row row, String body) {
        return new OpenLawSource((url, headers) -> new Http.Response(200, Map.of(), body), KEY).versions(row);
    }

    @Nested
    @DisplayName("versions 테스트")
    class VersionsTest {

        @Test
        @DisplayName("법령은 법령ID로 현행과 시행 예정을 함께 묻고, 번호 앞의 0을 빼고 읽는다")
        void versions_law() {
            // Given
            List<String> urls = new ArrayList<>();
            String body = laws(2, LAW_ITEM.formatted("1", "시행예정", "011357", "0021445", "20270309"),
                    LAW_ITEM.formatted("2", "현행", "011357", "21445", "20260911"));
            OpenLawSource source = new OpenLawSource((url, headers) -> {
                urls.add(url);
                return new Http.Response(200, Map.of(), body);
            }, KEY);

            // When
            List<LawSource.Version> versions = source.versions(LAW);

            // Then
            assertThat(versions).containsExactly(
                    new LawSource.Version("21445", LocalDate.of(2026, 3, 10), LocalDate.of(2027, 3, 9)),
                    new LawSource.Version("21445", LocalDate.of(2026, 3, 10), LocalDate.of(2026, 9, 11)));
            assertThat(urls).singleElement()
                    .asString()
                    .startsWith("https://www.law.go.kr/DRF/lawSearch.do?OC=fake+key&")
                    .contains("target=eflaw", "LID=011357", "nw=2%2C3");
        }

        @Test
        @DisplayName("행정규칙은 이름으로 찾은 것 가운데 ID가 같은 것만 읽는다")
        void versions_admrul() {
            // Given
            String item = "<admrul><행정규칙ID>%s</행정규칙ID><발령일자>20260701</발령일자><발령번호>%s</발령번호><시행일자>20260701</시행일자></admrul>";
            String body = "<AdmRulSearch><totalCnt>2</totalCnt>" + item.formatted("999", "2020-1") + item.formatted(
                    "73493", "2026-9") + "</AdmRulSearch>";

            // When
            List<LawSource.Version> versions = read(RULE, body);

            // Then
            assertThat(versions).containsExactly(new LawSource.Version("2026-9", LocalDate.of(2026, 7, 1), LocalDate.of(
                    2026, 7, 1)));
        }

        @Test
        @DisplayName("상태 200에 담긴 인증 실패, 0건, 덜 온 응답, XML이 아닌 응답, 200이 아닌 상태는 확인하지 못함이다")
        void versions_unusableResponses() {
            // Given
            String denied = "<Response><result>사용자 정보 검증에 실패하였습니다.</result><msg>주소를 등록해 주세요.</msg></Response>";
            String one = LAW_ITEM.formatted("1", "현행", "011357", "21445", "20260911");

            // When, Then
            assertThatThrownBy(() -> read(LAW, denied)).isInstanceOf(Http.Unreachable.class)
                    .hasMessageContaining("사용자 정보 검증에 실패");
            assertThatThrownBy(() -> read(LAW, laws(0))).isInstanceOf(Http.Unreachable.class)
                    .hasMessageContaining("찾지 못했습니다");
            assertThatThrownBy(() -> read(LAW, laws(150, one))).isInstanceOf(Http.Unreachable.class)
                    .hasMessageContaining("다 오지 않았습니다");
            assertThatThrownBy(() -> read(LAW, "점검 중입니다")).isInstanceOf(Http.Unreachable.class)
                    .hasMessageContaining("XML로 읽지 못했습니다");
            OpenLawSource down = new OpenLawSource((url, headers) -> new Http.Response(503, Map.of(), ""), KEY);
            assertThatThrownBy(() -> down.versions(LAW)).isInstanceOf(Http.Unreachable.class)
                    .hasMessageContaining("503");
        }

        @Test
        @DisplayName("DOCTYPE이 든 응답은 읽지 않는다")
        void versions_doctypeRejected() {
            // Given
            String body = "<!DOCTYPE LawSearch [<!ENTITY x \"21445\">]>"
                    + laws(1, LAW_ITEM.formatted("1", "현행", "011357",
                            "&x;", "20260911"));

            // When, Then
            assertThatThrownBy(() -> read(LAW, body)).isInstanceOf(Http.Unreachable.class);
        }

        @Test
        @DisplayName("알림에 인증 값이 들어 있으면 가린다(주소에 넣은 모양도)")
        void versions_keyMasked() {
            // Given
            OpenLawSource source = new OpenLawSource((url, headers) -> {
                throw new Http.Unreachable("실패: " + url + " " + KEY);
            }, KEY);

            // When, Then
            assertThatThrownBy(() -> source.versions(LAW)).isInstanceOf(Http.Unreachable.class)
                    .hasMessageContaining("OC=***")
                    .hasMessageNotContaining("fake");
        }
    }
}
