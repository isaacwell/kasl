package dev.isaacwell.kasl.repotools.dependencylocks;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 의존성 검증 파일({@code verification-metadata.xml})에 빠진 항목이 없는지 빈 Gradle 캐시로 빌드해 확인하고, 쓰기 모드면 빠진 항목을 더한다. 백엔드의
 * {@code ./kasl-repo check dependency-locks}와 {@code ./kasl-repo update dependency-locks}(잠금 파일을 다시 쓴 뒤)가 부른다.
 *
 * <p>
 * Gradle은 처음 받을 때만 부모 POM과 BOM을 읽고, 그 뒤에는 캐시에 둔 해석 결과를 쓴다. 그래서 이미 채워진 캐시({@code ~/.gradle})에서
 * {@code --write-verification-metadata}로 만든 검증 파일에는 부모 POM·BOM이 빠지고, 캐시가 빈 새 PC에서만 빌드가 실패한다. 그래서 늘 빈 캐시로 확인한다.
 *
 * <ol>
 * <li>작업 폴더의 파일(git이 추적하는 것과 무시하지 않는 새 파일)을 {@code build/check-verification-metadata/tree}로 복사한다. 작업 폴더의 검증 파일은 쓰지 않으므로
 * 함께 도는 다른 빌드가 바뀐 파일을 보지 않는다.
 * <li>빈 {@code GRADLE_USER_HOME}으로 복사본에서 {@code --write-verification-metadata sha256}을 준 빌드를 돌린다: 루트 빌드(포함 빌드 포함)와
 * {@code backend/gradle-plugin}을 따로 루트로(각각 새 캐시). 쓰기 모드의 Gradle은 모든 해석 가능한 설정을 해석하고 작업이 쓰는 분리된 설정(Spotless 등)도 작업을 돌리며
 * 해석한다. 테스트와 프론트(npm) 작업은 돌리지 않는다: Gradle 의존성을 더 받지 않는다.
 * <li>복사본의 검증 파일은 원래 항목에 새로 받은 것을 더한 것이다. 더해진 항목(빠졌던 항목)이 있으면 목록을 보이고 1로 끝난다. 쓰기 모드({@code update})면 복사본의 파일로 작업 폴더의 검증
 * 파일을 바꾸고 더한 항목의 목록을 보인다(더해진 것만 늘어난다). 넣은 뒤 새 항목의 sha256이 저장소의 것과 같은지 사람이 대조한다({@code docs/dev-setup/daily-work.md}의
 * "의존성을 바꿀 때").
 * <li>이미 적힌 산출물(같은 {@code 그룹:이름:버전}의 같은 파일)의 체크섬이 다르거나 빠졌으면 산출물이 바뀌었다는 신호로 본다: 검사는 실패하고, 쓰기 모드도 파일을 바꾸지 않고 실패한다. 이유를
 * 확인한 뒤 {@code --accept-changed-checksums}를 주어야 덮어쓴다.
 * </ol>
 *
 * <p>
 * 빈 캐시는 Gradle 배포판과 모든 의존성(약 1GB씩)을 새로 받으므로 몇 분 걸린다. 검증 파일·잠금 파일·빌드 스크립트·Gradle 플러그인 소스(아래 {@link #isInput})가 마지막 통과 때와
 * 같으면 다시 돌리지 않고 통과로 끝낸다({@code --force}나 쓰기 모드면 다시 돈다). 임시 캐시와 복사본은 끝나면 지운다({@code --keep}이면 남긴다).
 */
final class VerificationMetadata {

    /** 검증 파일(루트 빌드, 따로 루트로 도는 플러그인 빌드). */
    static final List<String> METADATA = List.of("gradle/verification-metadata.xml",
            "backend/gradle-plugin/gradle/verification-metadata.xml");

    /**
     * 루트 빌드의 작업. 의존성을 더 받지 않는 테스트와 npm·node 작업은 뺀다. API 타입 생성({@code generateCoreApiTypes}·
     * {@code generateDemoApiTypes}·사이트의 {@code frontendGenApi})은 테스트({@code OpenApiExportTest})가 쓴 명세를 읽는다. 테스트를 빼면 스스로
     * 건너뛰지만, node·npm을 부르지 않게 함께 뺀다.
     */
    static final List<String> ROOT_TASKS = List.of("build", "publishAllPublicationsToLocalRepository",
            ":demo-site:bootJar", "-Pkasl.coverage=true", "-x", "test", "-x", "frontendInstall", "-x",
            "frontendBuild", "-x", "frontendCheck", "-x", "apiTypesInstall", "-x", "generateCoreApiTypes", "-x",
            "generateDemoApiTypes", "-x", "frontendGenApi");

    /**
     * Kotlin 컴파일({@code backend/gradle-plugin}의 {@code kotlin-dsl})을 Gradle 데몬 안에서 한다. 기본값({@code daemon})이면 Kotlin 컴파일
     * 데몬이 따로 떠서 Gradle 데몬보다 늦게(1~2초) 끝나고, 그동안 임시 캐시의 컴파일러 jar를 열어 둔다(Windows에서는 지우지 못한다). 기다릴 프로세스를 일회용 데몬 하나로
     * 줄인다({@link SingleUseDaemons}). 받는 의존성은 같다: 쓰기 모드는 해석 가능한 설정을 모두 해석한다.
     */
    static final String KOTLIN_IN_PROCESS = "-Pkotlin.compiler.execution.strategy=in-process";

    /** 따로 루트로 도는 플러그인 빌드의 작업. */
    static final List<String> PLUGIN_TASKS = List.of("build", "publishAllPublicationsToLocalRepository");

    private VerificationMetadata() {
    }

    /** 한 검증 파일에서 달라진 것. 둘 다 {@code 파일: 그룹:이름:버전 산출물 sha256} 줄이다. */
    record Diff(List<String> added, List<String> changed) {

        Diff plus(Diff other) {
            List<String> allAdded = new ArrayList<>(added);
            allAdded.addAll(other.added);
            List<String> allChanged = new ArrayList<>(changed);
            allChanged.addAll(other.changed);
            return new Diff(List.copyOf(allAdded), List.copyOf(allChanged));
        }
    }

    /**
     * 검증 파일을 확인하거나(쓰기 모드면) 다시 쓰고 종료 코드를 돌려준다.
     *
     * @param write
     *            빠진 항목을 작업 폴더의 검증 파일에 더한다
     * @param force
     *            입력이 마지막 통과 때와 같아도 다시 돈다
     * @param keep
     *            복사본과 임시 캐시를 남긴다
     * @param acceptChanged
     *            쓰기 모드에서 이미 적힌 산출물의 체크섬이 달라졌어도 덮어쓴다({@code --accept-changed-checksums}). 없으면 쓰지 않고 실패한다
     */
    static int run(Path root, PrintStream out, boolean write, boolean force, boolean keep, boolean acceptChanged)
            throws IOException {
        Path work = root.resolve("build/check-verification-metadata");
        Path stampFile = work.resolve("passed.sha256");
        List<String> files = trackedFiles(root);
        String stamp = stamp(root, files);
        if (!force && !write && Files.isRegularFile(stampFile)
                && Files.readString(stampFile, StandardCharsets.UTF_8)
                        .strip()
                        .equals(stamp)) {
            out.println(GuideText.fold("검증 파일·잠금 파일·빌드 스크립트가 마지막 통과 때와 같아 검사를 다시 실행하지 않습니다(--force를 주면 다시 실행합니다)"));
            return Exit.OK;
        }
        Files.deleteIfExists(stampFile);
        Path tree = work.resolve("tree");
        FileOps.deleteRecursively(tree);
        try {
            out.println("작업 폴더를 복사합니다: " + tree);
            out.flush();
            copy(root, tree, files);
            Diff diff = build(out, work, tree, tree, "root", ROOT_TASKS, METADATA.get(0), root).plus(
                    build(out, work, tree, tree.resolve("backend/gradle-plugin"), "plugin", PLUGIN_TASKS,
                            METADATA.get(1), root));
            return report(root, tree, out, write, acceptChanged, diff, stampFile, stamp);
        } finally {
            if (!keep) {
                FileOps.deleteRecursively(tree);
                FileOps.deleteRecursively(work.resolve("gradle-home"));
            }
        }
    }

    /** 결과를 알리고, 쓰기 모드면 복사본의 검증 파일로 작업 폴더의 것을 바꾼다. */
    static int report(Path root, Path tree, PrintStream out, boolean write, boolean acceptChanged, Diff diff,
            Path stampFile, String stamp) throws IOException {
        if (diff.added()
                .isEmpty()
                && diff.changed()
                        .isEmpty()) {
            out.println("의존성 검증 파일에 빠진 항목이 없습니다(빈 Gradle 캐시)");
            Files.createDirectories(stampFile.getParent());
            Files.writeString(stampFile, stamp + "\n", StandardCharsets.UTF_8);
            return Exit.OK;
        }
        if (!diff.changed()
                .isEmpty()) {
            // 같은 그룹:이름:버전의 같은 산출물인데 체크섬이 다르다(또는 있던 체크섬이 빠졌다): 저장소의 산출물이 바뀌었을 수 있다(탈취, 덮어쓰기)
            out.println(
                    GuideText.fold(String.format("이미 적힌 산출물 %d곳의 체크섬이 빈 Gradle 캐시로 받은 것과 다릅니다(저장소의 산출물이 바뀌었을 수 있습니다):",
                            diff.changed()
                                    .size())));
            diff.changed()
                    .forEach(line -> out.println("  " + line));
        }
        if (!diff.added()
                .isEmpty()) {
            out.printf("%s 항목 %d개:%n", write ? "새로 더할" : "의존성 검증 파일에 빠진", diff.added()
                    .size());
            diff.added()
                    .forEach(line -> out.println("  " + line));
        }
        if (!write) {
            if (!diff.added()
                    .isEmpty()) {
                out.println(GuideText.fold(
                        "빈 Gradle 캐시의 새 PC에서 빌드가 실패합니다. 고치기: ./kasl-repo update dependency-locks backend를 실행한 뒤 새 항목의 sha256을 대조하세요"));
            }
            if (!diff.changed()
                    .isEmpty()) {
                out.println(GuideText.fold("체크섬이 달라진 이유를 먼저 확인하세요(docs/dev-setup/daily-work.md \"의존성을 바꿀 때\")"));
            }
            return Exit.FAIL;
        }
        if (!diff.changed()
                .isEmpty() && !acceptChanged) {
            out.println(GuideText.fold("검증 파일을 바꾸지 않았습니다. 출처에서 받은 파일의 sha256(Maven Central은 .sha1도)과 대조해 바뀐 이유가 확인되면"
                    + " ./kasl-repo update dependency-locks backend --accept-changed-checksums로 다시 실행하세요"));
            return Exit.FAIL;
        }
        for (String file : METADATA) {
            Files.copy(tree.resolve(file), root.resolve(file), StandardCopyOption.REPLACE_EXISTING);
        }
        out.println(GuideText.fold(String.format("검증 파일을 바꿨습니다(새 항목 %d개%s). 새 항목의 sha256을 출처와 대조하세요(문서의 \"의존성을 바꿀 때\")",
                diff.added()
                        .size(),
                diff.changed()
                        .isEmpty()
                                ? ""
                                : ", --accept-changed-checksums로 받아들인 체크섬 변경 " + diff.changed()
                                        .size() + "곳")));
        return Exit.OK;
    }

    /** 빈 캐시로 한 빌드를 쓰기 모드로 돌리고, 검증 파일에 더해진 항목을 돌려준다. */
    private static Diff build(PrintStream out, Path work, Path tree, Path projectDir, String label,
            List<String> tasks, String metadata, Path root) throws IOException {
        Path home = work.resolve("gradle-home");
        FileOps.deleteRecursively(home);
        Files.createDirectories(home);
        Path log = work.resolve(label + ".log");
        out.printf("빈 Gradle 캐시로 %s 빌드를 실행합니다(몇 분 걸립니다, 기록 %s)%n", label, log);
        out.flush();
        List<String> command = new ArrayList<>(List.of(Tools.gradlew(tree)
                .toString(), "--no-daemon", "--no-configuration-cache", "--project-dir", projectDir.toString(),
                "--write-verification-metadata", "sha256", KOTLIN_IN_PROCESS));
        command.addAll(DependencyLocksCommand.REPOSITORY_RETRY);
        command.addAll(tasks);
        // 출판 서명 키를 넘기지 않는다: 키가 있으면 signing 플러그인이 붙어 쓰지 않는 항목이 검증 파일에 들어간다
        ProcResult result = DependencyLocksCommand.withoutSigningKey(Proc.of(command))
                .dir(tree)
                .env("GRADLE_USER_HOME", home.toString())
                .stdout(Sink.file(log))
                .mergeStderr()
                .label("gradlew (" + label + ", 빈 캐시)")
                .run();
        // gradlew가 끝나도 일회용 데몬은 캐시를 닫고 정리하느라 이 캐시에 더 쓴다: 끝난 뒤에 지운다(SingleUseDaemons)
        SingleUseDaemons.awaitExit(home, SingleUseDaemons.TIMEOUT);
        if (!result.ok()) {
            throw DevToolException.fail(label + " 빌드가 실패했습니다: " + log);
        }
        FileOps.deleteRecursively(home);
        return diff(read(root.resolve(metadata)), read(tree.resolve(metadata)), metadata);
    }

    /**
     * 두 검증 파일의 차이. 새 파일에만 있는 항목 가운데 같은 {@code 그룹:이름:버전 산출물}이 원래 파일에 이미 있는 것(다른 체크섬)과, 원래 파일에만 있는 항목(쓰기 모드는 지우지 않으므로
     * Gradle이 바꿔 쓴 것)은 {@code changed}다: 이미 믿은 산출물의 내용이 바뀌었다는 신호다. 나머지 새 항목이 {@code added}다.
     */
    static Diff diff(Set<String> before, Set<String> after, String file) {
        Set<String> knownArtifacts = new TreeSet<>();
        for (String entry : before) {
            knownArtifacts.add(artifactOf(entry));
        }
        List<String> added = new ArrayList<>();
        List<String> changed = new ArrayList<>();
        for (String entry : after) {
            if (!before.contains(entry)) {
                (knownArtifacts.contains(artifactOf(entry)) ? changed : added).add(file + ": " + entry);
            }
        }
        for (String entry : before) {
            if (!after.contains(entry)) {
                changed.add(file + ": (사라짐) " + entry);
            }
        }
        return new Diff(List.copyOf(added), List.copyOf(changed));
    }

    /** 항목({@code 그룹:이름:버전 산출물 sha256})에서 체크섬을 뺀 것. */
    private static String artifactOf(String entry) {
        return entry.substring(0, entry.lastIndexOf(' '));
    }

    private static Set<String> read(Path file) {
        try {
            return entries(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 검증 파일의 항목. {@code <also-trust>}로 더한 다른 체크섬도 항목 하나로 센다. */
    static Set<String> entries(String xml) {
        Set<String> entries = new TreeSet<>();
        Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setNamespaceAware(true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            document = builder.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw DevToolException.fail("검증 파일을 읽지 못했습니다: " + e.getMessage());
        }
        NodeList components = document.getElementsByTagNameNS("*", "component");
        for (int i = 0; i < components.getLength(); i++) {
            Element component = (Element) components.item(i);
            String id = component.getAttribute("group") + ":" + component.getAttribute("name") + ":"
                    + component.getAttribute("version");
            NodeList artifacts = component.getElementsByTagNameNS("*", "artifact");
            for (int j = 0; j < artifacts.getLength(); j++) {
                Element artifact = (Element) artifacts.item(j);
                NodeList sums = artifact.getElementsByTagNameNS("*", "sha256");
                for (int k = 0; k < sums.getLength(); k++) {
                    Element sum = (Element) sums.item(k);
                    entries.add(id + " " + artifact.getAttribute("name") + " " + sum.getAttribute("value"));
                    NodeList also = sum.getElementsByTagNameNS("*", "also-trust");
                    for (int m = 0; m < also.getLength(); m++) {
                        entries.add(id + " " + artifact.getAttribute("name") + " "
                                + ((Element) also.item(m)).getAttribute("value"));
                    }
                }
            }
        }
        return entries;
    }

    /** 받을 의존성과 그 검증에 영향을 주는 파일인가. 이것들이 같으면 결과도 같다. */
    static boolean isInput(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        return name.endsWith(".gradle.kts") || name.equals("gradle.properties") || name.endsWith(".lockfile")
                || name.endsWith(".versions.toml") || name.equals("verification-metadata.xml")
                || name.equals("gradle-wrapper.properties") || path.startsWith("backend/gradle-plugin/src/main/");
    }

    /** 입력 파일의 경로와 내용으로 만든 지문. */
    static String stamp(Path root, List<String> files) {
        StringBuilder text = new StringBuilder();
        for (String file : files) {
            if (isInput(file) && Files.isRegularFile(root.resolve(file))) {
                text.append(file)
                        .append(' ')
                        .append(FileOps.sha256(root.resolve(file)))
                        .append('\n');
            }
        }
        return FileOps.sha256(text.toString());
    }

    /** git이 추적하는 파일과 무시하지 않는 새 파일(지운 파일은 뺀다). */
    private static List<String> trackedFiles(Path root) {
        ProcResult result = Proc.of("git", "-C", root.toString(), "ls-files", "-z", "--cached", "--others",
                "--exclude-standard")
                .capture()
                .run();
        if (!result.ok()) {
            throw DevToolException.fail("git ls-files가 실패했습니다: " + result.stderr());
        }
        Set<String> files = new TreeSet<>();
        for (String file : result.stdout()
                .split("\0", -1)) {
            if (!file.isEmpty() && Files.isRegularFile(root.resolve(file))) {
                files.add(file);
            }
        }
        if (!files.contains("gradlew")) {
            throw DevToolException.fail("git ls-files에 gradlew가 없습니다: 저장소 루트가 아닙니다(" + root + ")");
        }
        return List.copyOf(files);
    }

    private static void copy(Path root, Path tree, List<String> files) throws IOException {
        for (String file : files) {
            Path target = tree.resolve(file);
            Files.createDirectories(target.getParent());
            Files.copy(root.resolve(file), target, StandardCopyOption.COPY_ATTRIBUTES);
        }
    }
}
