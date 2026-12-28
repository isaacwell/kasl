package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 지원하지 않는 판매의 목록이 네 곳(앱의 메시지, 새 사이트 생성기의 질문, 관리자 화면, 안내서)에서 같은지 본다. 한 곳만 고치면 개발자와 관리자가 서로 다른 범위를 읽는다.
 */
class NotSupportedSalesTest {

    /** 네 곳에 모두 있어야 하는 말. 하나를 고치면 네 곳의 글을 함께 고친다. */
    private static final List<String> ITEMS = List.of("장터", "통신판매중개", "방문판매", "전화권유판매", "다단계판매",
            "위약금이 있거나 약정 기간을 채워야 하는 계약",
            "해지해도 환급하지 않는 방법만 있는 정기 결제", "판매자가 대금을 직접 나누어 받는 할부", "선불식 할부", "구매자가 결제 화면에서 선택하는 신용카드 할부는", "상품권",
            "돈을 받고 충전하는 포인트", "식품", "의약품", "주류", "해외 사업자의 판매");

    private static String section(String file, String start, String end) throws IOException {
        String text = Files.readString(Path.of("../..", file), StandardCharsets.UTF_8);
        int from = text.indexOf(start);
        assertThat(from).as(file + "에서 찾는 자리: " + start)
                .isNotNegative();
        return text.substring(from, text.indexOf(end, from + start.length()))
                .replaceAll("\\s+", " ");
    }

    @Nested
    @DisplayName("items 테스트")
    class ItemsTest {

        @Test
        @DisplayName("지원하지 않는 판매의 목록은 네 곳에서 같은 말로 적는다")
        void items_everyPlace_areSame() throws IOException {
            // Given
            List<String> places = List.of(
                    section("backend/kasl-core/src/main/resources/messages/kasl/sales.properties",
                            "\nkasl.sales.not-supported=", "\n"),
                    section("tools/kasl-new-site/src/main/java/dev/isaacwell/kasl/newsite/LegalQuestionTexts.java",
                            "String SALES_NOT_SUPPORTED = ", "static final"),
                    section("frontend/packages/kasl/src/admin/messages/ko.site.ts",
                            "'kasl.policy.questions.terms.notice.selling.excluded':", "\n  'kasl."),
                    section("docs/site-guide/selling.md", "\n## 지원하지 않는 판매", "\n## "));

            // When
            List<String> missing = new ArrayList<>();
            for (int place = 0; place < places.size(); place++) {
                for (String item : ITEMS) {
                    if (!places.get(place)
                            .contains(item)) {
                        missing.add((place + 1) + "번째 글에 없음: " + item);
                    }
                }
            }

            // Then
            assertThat(missing).isEmpty();
        }
    }
}
