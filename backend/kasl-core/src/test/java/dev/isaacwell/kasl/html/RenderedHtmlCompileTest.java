package dev.isaacwell.kasl.html;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 정화하지 않은 문자열을 출력본 자리에 넣은 사이트 코드가 컴파일되지 않는지. 견본을 실제 컴파일러로 컴파일해 본다.
 */
class RenderedHtmlCompileTest {

    @TempDir
    private Path output;

    /** 식 하나를 돌려주는 사이트 코드를 컴파일하고 오류 코드들을 돌려준다. 컴파일되면 빈 목록이다. */
    private List<String> compile(String type, String expression) throws IOException {
        String source = """
                import dev.isaacwell.kasl.files.HtmlBodies;
                import dev.isaacwell.kasl.files.Owner;
                import dev.isaacwell.kasl.html.RenderedHtml;
                import dev.isaacwell.kasl.web.PageBody;
                import java.util.Locale;

                class Site {
                    %s write(String raw, HtmlBodies bodies) {
                        return %s;
                    }
                }
                """.formatted(type, expression);
        JavaFileObject file = new SimpleJavaFileObject(URI.create("string:///Site.java"), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return source;
            }
        };
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, Locale.ROOT, null)) {
            compiler.getTask(null, files, diagnostics, List.of("-proc:none", "-classpath", System.getProperty(
                    "java.class.path"), "-d", output.toString()), null, List.of(file))
                    .call();
        }
        return diagnostics.getDiagnostics()
                .stream()
                .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                .map(Diagnostic::getCode)
                .toList();
    }

    @Nested
    @DisplayName("PageBody.withHtml 테스트")
    class WithHtmlTest {

        @Test
        @DisplayName("문자열을 첫 HTML의 본문에 넣는 코드는 컴파일되지 않는다")
        void withHtml_rawString_doesNotCompile() throws IOException {
            // When
            List<String> errors = compile("PageBody", "PageBody.titled(\"제목\").withHtml(raw)");

            // Then
            assertThat(errors).containsExactly("compiler.err.prob.found.req");
        }

        @Test
        @DisplayName("사이트가 만든 HTML도 HtmlBodies.render를 거치면 넣을 수 있다")
        void withHtml_renderedString_compiles() throws IOException {
            // When
            List<String> errors = compile("PageBody",
                    "PageBody.titled(\"제목\").withHtml(bodies.render(Owner.of(\"history\", 1), raw, Locale.KOREAN))");

            // Then
            assertThat(errors).isEmpty();
        }
    }

    @Nested
    @DisplayName("RenderedHtml 생성 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("생성자로 문자열을 감싸는 코드는 컴파일되지 않는다")
        void constructor_calledBySite_doesNotCompile() throws IOException {
            // When
            List<String> errors = compile("RenderedHtml", "new RenderedHtml(raw)");

            // Then
            assertThat(errors).containsExactly("compiler.err.report.access");
        }
    }
}
