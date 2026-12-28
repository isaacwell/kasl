package dev.isaacwell.kasl.repotools.checkpublicapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/** 견본 소스를 컴파일해 목록의 줄을 얻는다. 견본에는 KASL의 {@code @ModuleApi}와 같은 이름의 표시가 늘 함께 들어 있다. */
final class CompiledSources {

    private static final String MODULE_API = """
            package dev.isaacwell.kasl.core;
            import java.lang.annotation.*;
            @Retention(RetentionPolicy.RUNTIME)
            public @interface ModuleApi {
            }
            """;

    private static final Pattern PACKAGE = Pattern.compile("package ([\\w.]+);");
    private static final Pattern TYPE = Pattern.compile("(?:class|interface|enum|record) (\\w+)");

    private CompiledSources() {
    }

    /** 컴파일한 클래스를 {@code classes}에 둔다. */
    static void compile(Path sources, Path classes, String... texts) throws IOException {
        List<Path> files = new ArrayList<>();
        List<String> all = new ArrayList<>(List.of(texts));
        all.add(MODULE_API);
        for (String text : all) {
            Matcher packageName = PACKAGE.matcher(text);
            Matcher typeName = TYPE.matcher(text);
            assertThat(packageName.find() && typeName.find()).isTrue();
            Path file = sources.resolve(packageName.group(1)
                    .replace('.', '/'))
                    .resolve(typeName.group(1) + ".java");
            Files.createDirectories(file.getParent());
            Files.writeString(file, text, StandardCharsets.UTF_8);
            files.add(file);
        }
        Files.createDirectories(classes);
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        StringWriter messages = new StringWriter();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            boolean ok = compiler.getTask(messages, manager, null, List.of("-proc:none", "-Xlint:none", "-d", classes
                    .toString()), null, manager.getJavaFileObjectsFromPaths(files))
                    .call();
            assertThat(ok).as(messages.toString())
                    .isTrue();
        }
    }

    /** 견본의 목록 줄. 모듈 이름은 {@code m}이고 표시 타입의 줄은 뺀다. */
    static List<String> lines(Path dir, String... texts) throws IOException {
        Path work = Files.createTempDirectory(dir, "compiled");
        compile(work.resolve("src"), work.resolve("classes"), texts);
        return PublicApiJava.lines(Map.of("m", work.resolve("classes")))
                .stream()
                .filter(line -> !line.contains("kasl.core.ModuleApi"))
                .toList();
    }

    /** 견본의 목록 줄 가운데 사이트가 쓸 수 없는 타입이 나오는 것. */
    static List<String> exposures(Path dir, String... texts) throws IOException {
        Path work = Files.createTempDirectory(dir, "compiled");
        compile(work.resolve("src"), work.resolve("classes"), texts);
        return PublicApiJava.exposures(Map.of("m", work.resolve("classes")));
    }
}
