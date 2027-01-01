package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 사이트 개발자가 읽는 문서(레시피, 사이트 안내서, 사이트 템플릿)가 프론트의 이름과 가져올 경로를 함께 적은 곳이 실제로 공개한 것인지 사이트용 API
 * 목록({@code scripts/public-api/frontend.txt})과 비교한다. 문서대로 가져온 이름이 공개되지 않았으면 따라 한 사람의 빌드가 실패한다.
 *
 * <p>
 * 보는 곳은 둘이다: 코드 구역의 {@code import { 이름 } from '@isaacwell/kasl/…'}과, 글의 {@code `이름`(`@isaacwell/kasl/경로`)}. 글의 코드에는 호출의
 * 인자와 JSX의 속성이 섞여 있으므로({@code `<Link state={pageNavState(id)}>`}) 그 안의 이름이 하나도 공개되지 않았을 때만 틀린 것으로 본다. 경로 없이 이름만 적은 곳은
 * 어디의 것인지 알 수 없어 보지 않는다.
 */
class DocImportsTest {

    private static final Pattern FENCE = Pattern.compile("^\\s*(?:```|~~~)");

    /** {@code import}·{@code export} 문. 여러 줄이어도 된다. 1은 가져오는 것, 2는 경로다. */
    private static final Pattern IMPORT = Pattern.compile(
            "\\b(?:import|export)\\s+([^;'\"()]*?)\\s*\\bfrom\\s*['\"]@isaacwell/kasl/([a-z0-9/-]+)['\"]");

    /** 글의 {@code `이름`(`@isaacwell/kasl/경로`)}. 이름은 {@code `가`·`나`}처럼 이어 적을 수 있다. 1은 이름들, 2는 경로다. */
    private static final Pattern MENTION = Pattern.compile(
            "((?:`[^`]+`·)*`[^`]+`)\\(`@isaacwell/kasl/([a-z0-9/-]+)`");

    private static final Pattern CODE = Pattern.compile("`([^`]+)`");

    private static final Pattern STRING = Pattern.compile("'[^']*'|\"[^\"]*\"");

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_$][\\w$]*");

    /** 사이트용 API 목록에서 {@code @isaacwell/kasl}의 진입점({@code site/admin})과 그곳이 내보내는 이름을 읽는다. */
    static Map<String, Set<String>> exports(String publicApi) {
        Map<String, Set<String>> exports = new HashMap<>();
        for (String line : publicApi.split("\n", -1)) {
            String[] parts = line.strip()
                    .split(" ", -1);
            if (parts.length < 3 || !parts[0].equals("@isaacwell/kasl") || !parts[1].startsWith("./")) {
                continue;
            }
            String entry = parts[1].substring(2);
            if (parts[2].equals("entry")) {
                exports.computeIfAbsent(entry, key -> new HashSet<>());
            } else if (parts.length > 3) {
                exports.computeIfAbsent(entry, key -> new HashSet<>())
                        .add(parts[3]);
            }
        }
        return exports;
    }

    /** 공개되지 않은 이름을 적은 곳을 {@code 경로:줄: 이유}로 돌려준다. */
    static List<String> unknownNames(Map<String, Set<String>> exports, String file, String text) {
        List<String> found = new ArrayList<>();
        // 코드 구역과 글을 같은 줄 번호로 나눈다. 다른 쪽의 줄은 비운다
        StringBuilder code = new StringBuilder();
        StringBuilder prose = new StringBuilder();
        boolean fenced = false;
        for (String line : text.split("\n", -1)) {
            boolean fence = FENCE.matcher(line)
                    .find();
            if (fence) {
                fenced = !fenced;
                // 이웃한 코드 구역이 한 문장으로 이어지지 않게 끊는다
                code.append(';');
            } else {
                (fenced ? code : prose).append(line);
            }
            code.append('\n');
            prose.append('\n');
        }
        Matcher statement = IMPORT.matcher(code);
        while (statement.find()) {
            String where = where(file, code, statement.start());
            Set<String> names = exports.get(statement.group(2));
            if (names == null) {
                found.add(where + "없는 진입점 @isaacwell/kasl/" + statement.group(2));
                continue;
            }
            for (String name : importedNames(statement.group(1))) {
                if (!names.contains(name)) {
                    found.add(where + name + "은(는) @isaacwell/kasl/" + statement.group(2) + "에 없음");
                }
            }
        }
        Matcher mention = MENTION.matcher(prose);
        while (mention.find()) {
            String where = where(file, prose, mention.start());
            Set<String> names = exports.get(mention.group(2));
            if (names == null) {
                found.add(where + "없는 진입점 @isaacwell/kasl/" + mention.group(2));
                continue;
            }
            Matcher each = CODE.matcher(mention.group(1));
            while (each.find()) {
                List<String> identifiers = IDENTIFIER.matcher(STRING.matcher(each.group(1))
                        .replaceAll(""))
                        .results()
                        .map(result -> result.group())
                        .toList();
                if (!identifiers.isEmpty() && identifiers.stream()
                        .noneMatch(names::contains)) {
                    found.add(where + each.group(1) + "은(는) @isaacwell/kasl/" + mention.group(2) + "에 없음");
                }
            }
        }
        return found;
    }

    /** 가져오는 것의 원래 이름: {@code { a, type B, c as d }} → a, B, c. 통째로 가져온 것({@code * as x})은 볼 이름이 없다. */
    private static List<String> importedNames(String clause) {
        List<String> names = new ArrayList<>();
        int open = clause.indexOf('{');
        int close = clause.lastIndexOf('}');
        if (open < 0 || close < open) {
            return names;
        }
        for (String item : clause.substring(open + 1, close)
                .replaceAll("//[^\n]*", "")
                .split(",", -1)) {
            String name = item.strip()
                    .replaceFirst("^type\\s+", "")
                    .replaceFirst("\\s+as\\s+.*$", "");
            // 줄임표(…)처럼 이름이 아닌 것은 넘어간다
            if (IDENTIFIER.matcher(name)
                    .matches()) {
                names.add(name);
            }
        }
        return names;
    }

    private static String where(String file, CharSequence text, int offset) {
        long line = text.subSequence(0, offset)
                .chars()
                .filter(character -> character == '\n')
                .count() + 1;
        return file + ":" + line + ": ";
    }

    @Nested
    @DisplayName("unknownNames 테스트")
    class UnknownNamesTest {

        private static final Map<String, Set<String>> EXPORTS = exports("""
                # 설명
                @isaacwell/kasl ./site entry
                @isaacwell/kasl ./site value pageNavState
                @isaacwell/kasl ./site type PageProps
                @isaacwell/kasl ./site/admin entry
                @isaacwell/kasl ./site/admin value defineFeatureAdmin
                @isaacwell/kasl ./styles/base.css file
                """);

        @Test
        @DisplayName("글에 적은 이름과 경로에서 공개되지 않은 이름과 없는 진입점을 찾는다")
        void unknownNames_prose_findsUnknown() {
            // Given
            String text = """
                    `pageNavState`·`missing`(`@isaacwell/kasl/site`)
                    `hidden(바꾼 값)`(`@isaacwell/kasl/site`, 설명), `x`(`@isaacwell/kasl/none`)
                    `defineFeatureAdmin`(`@isaacwell/kasl/site`)""";

            // When & Then
            assertThat(unknownNames(EXPORTS, "a.md", text)).containsExactly(
                    "a.md:1: missing은(는) @isaacwell/kasl/site에 없음",
                    "a.md:2: hidden(바꾼 값)은(는) @isaacwell/kasl/site에 없음", "a.md:2: 없는 진입점 @isaacwell/kasl/none",
                    "a.md:3: defineFeatureAdmin은(는) @isaacwell/kasl/site에 없음");
        }

        @Test
        @DisplayName("코드 구역의 import에서 여러 줄, type, as를 읽어 공개되지 않은 이름을 찾는다")
        void unknownNames_codeBlock_findsUnknown() {
            // Given
            String text = """
                    글
                    ```tsx
                    import { useState } from 'react';
                    import {
                      type PageProps,
                      missing as pageNavState,
                    } from '@isaacwell/kasl/site';
                    import { x } from "@isaacwell/kasl/none";
                    ```""";

            // When & Then
            assertThat(unknownNames(EXPORTS, "a.md", text)).containsExactly(
                    "a.md:4: missing은(는) @isaacwell/kasl/site에 없음", "a.md:8: 없는 진입점 @isaacwell/kasl/none");
        }

        @Test
        @DisplayName("맞는 이름, 속성·인자가 섞인 코드, 이름 없는 경로, 자리를 비운 경로, 스타일 파일, 다른 패키지는 넘어간다")
        void unknownNames_validText_findsNothing() {
            // Given
            String text = """
                    `<Link state={pageNavState(id)}>`(`@isaacwell/kasl/site`) `PageProps`(`@isaacwell/kasl/site`)
                    `export default defineFeatureAdmin({ nav: 'x' })`(`@isaacwell/kasl/site/admin`)
                    부품(`@isaacwell/kasl/site`) `board`(`@isaacwell/kasl/<모듈>/site`) `kasl`(`@isaacwell/kasl`)
                    `토큰`(`@isaacwell/kasl/styles/base.css`) `x`(`@isaacwell/kasl-config/eslint`)
                    ```tsx
                    import '@isaacwell/kasl/styles/base.css';
                    import { pageNavState, … } from '@isaacwell/kasl/site';
                    import { useState } from 'react';
                    ```""";

            // When & Then
            assertThat(unknownNames(EXPORTS, "a.md", text)).isEmpty();
        }
    }

    @Nested
    @DisplayName("repository 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("레시피, 사이트 안내서, 사이트 템플릿의 문서가 경로와 함께 적은 이름은 모두 그 경로에서 가져올 수 있다")
        void repository_siteDocs_nameOnlyPublicExports() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            Map<String, Set<String>> exports = exports(Files.readString(root.resolve("scripts/public-api/frontend.txt"),
                    StandardCharsets.UTF_8));
            List<String> files = TrackedFiles.list(root, "docs/recipes/*.md", "docs/site-guide/*.md",
                    "tools/kasl-new-site/src/main/site-template/*.md");

            // When
            List<String> found = new ArrayList<>();
            for (String file : files) {
                Path path = root.resolve(file);
                if (Files.isRegularFile(path)) {
                    found.addAll(unknownNames(exports, file, Files.readString(path, StandardCharsets.UTF_8)));
                }
            }

            // Then
            assertThat(files).isNotEmpty();
            assertThat(exports.get("headless")).isNotEmpty();
            assertThat(found).as("경로를 고치거나, 사이트가 사용할 이름이면 그 진입점의 index.ts에서 내보내세요")
                    .isEmpty();
        }
    }
}
