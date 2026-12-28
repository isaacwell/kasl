package dev.isaacwell.kasl.files.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import dev.isaacwell.kasl.html.internal.HtmlElement;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 출력 단계의 표 제목 칸 연결({@code headers}·{@code id}·{@code scope})이 큰 병합 값에 메모리와 시간을 다 쓰지 않는지.
 */
class BodyHtmlRendererTableTest {

    private static HtmlElement cell(String tag, String rowSpan, String columnSpan) {
        return new HtmlElement(tag).attribute("rowspan", rowSpan)
                .attribute("colspan", columnSpan);
    }

    @Nested
    @DisplayName("tableHeaders 테스트")
    class TableHeadersTest {

        @Test
        @DisplayName("상한 전에 저장된, 칸마다 큰 병합 값이 든 표도 시간 안에 끝나고 제목 칸에 scope만 붙는다")
        void tableHeaders_hugeSpansInEveryCell_stopsCounting() {
            // Given
            HtmlElement body = new HtmlElement("tbody");
            HtmlElement first = new HtmlElement("tr").add(cell("th", "999", "999"));
            body.add(first);
            for (int row = 0; row < 300; row++) {
                HtmlElement line = new HtmlElement("tr");
                for (int column = 0; column < 20; column++) {
                    line.add(cell("td", "999", "999"));
                }
                body.add(line);
            }
            HtmlElement table = new HtmlElement("table").add(body);

            // When
            assertTimeoutPreemptively(Duration.ofSeconds(10), () -> BodyHtmlRenderer.tableHeaders(table, "kasl-t1",
                    BodyHtmlRenderer.MAX_HEADERS_PER_BODY));

            // Then
            HtmlElement header = (HtmlElement) first.children()
                    .get(0);
            assertThat(header.attribute("scope")).isEqualTo("col");
            assertThat(header.attribute("id")).isNull();
        }

        @Test
        @DisplayName("상한 안의 병합한 표는 제목 칸에 id, 내용 칸에 headers를 붙인다")
        void tableHeaders_mergedTableWithinLimits_linksHeaders() {
            // Given
            HtmlElement top = new HtmlElement("th").attribute("colspan", "2");
            HtmlElement left = new HtmlElement("th");
            HtmlElement value = new HtmlElement("td");
            HtmlElement table = new HtmlElement("table")
                    .add(new HtmlElement("tbody").add(new HtmlElement("tr").add(top))
                            .add(new HtmlElement("tr").add(left)
                                    .add(value)));

            // When
            BodyHtmlRenderer.tableHeaders(table, "kasl-t1",
                    BodyHtmlRenderer.MAX_HEADERS_PER_BODY);

            // Then
            assertThat(top.attribute("id")).isEqualTo("kasl-t1-h1");
            assertThat(value.attribute("headers")).isEqualTo("kasl-t1-h1 kasl-t1-h2");
        }

        @Test
        @DisplayName("한 칸에 걸리는 제목 칸이 상한을 넘는 표는 headers를 쓰지 않고 제목 칸에 scope만 붙인다")
        void tableHeaders_tooManyHeadersForOneCell_fallsBackToScope() {
            // Given: 제목 칸만 있는 행 20개 아래에 병합한 내용 칸 하나
            HtmlElement body = new HtmlElement("tbody");
            HtmlElement firstHeader = new HtmlElement("th");
            body.add(new HtmlElement("tr").add(firstHeader)
                    .add(new HtmlElement("th")));
            for (int row = 1; row < 20; row++) {
                body.add(new HtmlElement("tr").add(new HtmlElement("th"))
                        .add(new HtmlElement("th")));
            }
            HtmlElement value = new HtmlElement("td").attribute("colspan", "2");
            body.add(new HtmlElement("tr").add(value));
            HtmlElement table = new HtmlElement("table").add(body);

            // When
            BodyHtmlRenderer.tableHeaders(table, "kasl-t1",
                    BodyHtmlRenderer.MAX_HEADERS_PER_BODY);

            // Then
            assertThat(value.attribute("headers")).isNull();
            assertThat(firstHeader.attribute("id")).isNull();
            assertThat(firstHeader.attribute("scope")).isEqualTo("col");
        }

        @Test
        @DisplayName("한 칸에 걸리는 제목 칸이 상한과 같으면 headers를 그대로 쓴다")
        void tableHeaders_headersAtLimit_linksHeaders() {
            // Given
            HtmlElement body = new HtmlElement("tbody");
            for (int row = 0; row < BodyHtmlRenderer.MAX_HEADERS_PER_CELL; row++) {
                body.add(new HtmlElement("tr").add(new HtmlElement("th").attribute("colspan", "2")));
            }
            HtmlElement value = new HtmlElement("td");
            body.add(new HtmlElement("tr").add(value)
                    .add(new HtmlElement("td")));
            HtmlElement table = new HtmlElement("table").add(body);

            // When
            BodyHtmlRenderer.tableHeaders(table, "kasl-t1",
                    BodyHtmlRenderer.MAX_HEADERS_PER_BODY);

            // Then
            assertThat(String.valueOf(value.attribute("headers"))
                    .split(" ")).hasSize(BodyHtmlRenderer.MAX_HEADERS_PER_CELL);
        }

        @Test
        @DisplayName("글의 남은 headers 한도를 넘게 만드는 표는 제목 칸에 scope만 붙이고 쓴 수가 0이다")
        void tableHeaders_overBodyBudget_fallsBackToScope() {
            // Given: 병합한 제목 칸 하나 아래에 내용 칸 둘
            HtmlElement header = new HtmlElement("th").attribute("colspan", "2");
            HtmlElement value = new HtmlElement("td");
            HtmlElement table = new HtmlElement("table").add(new HtmlElement("tbody").add(new HtmlElement("tr").add(
                    header))
                    .add(new HtmlElement("tr").add(value)
                            .add(new HtmlElement("td"))));

            // When
            int used = BodyHtmlRenderer.tableHeaders(table, "kasl-t1", 1);

            // Then
            assertThat(used + " " + header.attribute("scope") + " " + value.attribute("headers")).isEqualTo(
                    "0 col null");
        }
    }
}
