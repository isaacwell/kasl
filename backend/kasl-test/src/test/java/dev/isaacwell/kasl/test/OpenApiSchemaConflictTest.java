package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.test.OpenApiExportConfiguration.SchemaOwnerConverter;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 명세를 내보낼 때 단순 이름이 같은 클래스를 찾는지 확인한다.
 */
class OpenApiSchemaConflictTest {

    static final class Notices {

        record Item(String title) {
        }

        record Page(List<Notices.Item> items, Optional<Notices.Item> first) {
        }
    }

    static final class Albums {

        record Item(int photos) {
        }

        record Album(Albums.Item cover) {
        }
    }

    @RestController
    static final class FixedDocs {

        private final Map<String, Object> body;

        FixedDocs(Map<String, Object> body) {
            this.body = body;
        }

        @GetMapping(path = OpenApiExporter.API_DOCS_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
        Map<String, Object> docs() {
            return body;
        }
    }

    @Nested
    @DisplayName("takeConflicts 테스트")
    class TakeConflictsTest {

        private final ModelConverters converters = new ModelConverters();

        @BeforeEach
        void clear() {
            SchemaOwnerConverter.takeConflicts();
            converters.addConverter(new SchemaOwnerConverter());
        }

        private void resolve(Class<?> type) {
            converters.resolveAsResolvedSchema(new AnnotatedType(type).resolveAsRef(true));
        }

        @Test
        @DisplayName("이름이 같은 클래스가 둘이면 두 클래스의 전체 이름을 알린다")
        void takeConflicts_sameSimpleName_reportsBothClasses() {
            // Given
            resolve(Notices.Page.class);
            resolve(Albums.Album.class);

            // When
            List<String> conflicts = SchemaOwnerConverter.takeConflicts();

            // Then
            assertThat(conflicts).containsExactly("Item: " + Albums.Item.class.getName() + ", " + Notices.Item.class
                    .getName());
        }

        @Test
        @DisplayName("같은 클래스를 여러 번, 감싼 타입으로 사용해도 겹친 것이 아니다")
        void takeConflicts_sameClassRepeated_isEmpty() {
            // Given
            resolve(Notices.Page.class);
            resolve(Notices.Item.class);

            // When
            List<String> conflicts = SchemaOwnerConverter.takeConflicts();

            // Then
            assertThat(conflicts).isEmpty();
        }

        @Test
        @DisplayName("한 번 알린 뒤에는 비워 다음 명세에 섞이지 않는다")
        void takeConflicts_calledTwice_isEmptySecondTime() {
            // Given
            resolve(Notices.Item.class);
            SchemaOwnerConverter.takeConflicts();
            resolve(Albums.Item.class);

            // When
            List<String> conflicts = SchemaOwnerConverter.takeConflicts();

            // Then
            assertThat(conflicts).isEmpty();
        }
    }

    @Nested
    @DisplayName("fetch 테스트")
    class FetchTest {

        private static MockMvc serving(Map<String, Object> body) {
            return MockMvcBuilders.standaloneSetup(new FixedDocs(body))
                    .build();
        }

        @Test
        @DisplayName("겹친 이름이 있으면 두 클래스와 할 일을 알리고 실패한다")
        void fetch_conflicts_failsWithClassNames() {
            // Given
            MockMvc mockMvc = serving(Map.of("openapi", "3.1.0", OpenApiExportConfiguration.SCHEMA_CONFLICTS,
                    List.of("Item: site.album.Item, site.notice.Item")));

            // When & Then
            assertThatThrownBy(() -> OpenApiExporter.fetch(mockMvc)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("- Item: site.album.Item, site.notice.Item")
                    .hasMessageContaining("이름을 변경하세요");
        }

        @Test
        @DisplayName("겹친 이름이 없으면 명세를 그대로 돌려준다")
        void fetch_noConflicts_returnsDocument() {
            // Given
            MockMvc mockMvc = serving(Map.of("openapi", "3.1.0"));

            // When
            String document = OpenApiExporter.fetch(mockMvc);

            // Then
            assertThat(document).contains("\"openapi\" : \"3.1.0\"");
        }
    }
}
