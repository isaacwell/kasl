package dev.isaacwell.kasl.repotools.releasefreeze;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.ReleaseVersions;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.checklaws.LawGate;
import dev.isaacwell.kasl.repotools.checkmigrations.CheckMigrationsCommand;
import dev.isaacwell.kasl.repotools.checkpublicapi.PublicApi;
import dev.isaacwell.kasl.repotools.checktemplate.CheckTemplateCommand;
import dev.isaacwell.kasl.repotools.checktemplate.Skeleton;
import dev.isaacwell.kasl.repotools.checkupgrade.CheckUpgradeCommand;

/**
 * {@code release freeze <버전>}: KASL을 릴리스할 때 스키마 변경 파일, 업그레이드 기준선, 템플릿 지문, 사이트용 API 목록을 그 버전으로 고정한다.
 *
 * <ol>
 * <li>스키마 변경 SQL 검사(squawk를 받지 못하면 실패)를 돌리고, 통과하면 KASL 모듈의 스키마 변경 파일을 {@code scripts/migrations-released.txt}에 고정한다
 * <li>지금 스키마와 견본 데이터로 업그레이드 기준선 {@code scripts/upgrade/baselines/<버전>.sql}을 만든다(PostgreSQL 컨테이너, 데모 실행 jar)
 * <li>템플릿 지문을 {@code scripts/skeleton-released.txt}에 적는다
 * <li>사이트용 API 목록을 {@code scripts/public-api-released.txt}에 적는다. 커밋된 목록이 지금 코드와 다르거나, 직전 릴리스에서 깨진 것이 업그레이드 안내에 없으면 실패한다
 * </ol>
 * 마이너·주 릴리스({@code x.y.0})는 고정하기 전에 Windows·macOS의 OS 확인 기록을 본다({@link OsGate}): 기록이 없거나 그 뒤로 OS에 따라 달라지는 경로가 바뀌었으면
 * 아무것도 쓰지 않고 멈춘다. 패치 릴리스({@code x.y.z}, z가 0이 아님)는 보지 않는다. 버전은 세 자리만 받는다({@link ReleaseVersions}).
 * <p>
 * 모든 릴리스는 지금 버전을 적은 글이 이 버전인지({@link VersionTexts})와 법령 확인 조건({@link LawGate})도 본다.
 * <p>
 * 넷은 함께 커밋해야 하므로 하나라도 실패하면 앞에서 쓴 것을 원래대로 되돌린다(기준선 파일은 지운다). 빠른 검사를 먼저, 오래 걸리고 컨테이너가 필요한 기준선을 그다음에 둔다. 기준선이 이미 있으면(이미
 * 고정한 버전) 아무것도 하지 않고 멈춘다.
 */
public final class ReleaseFreezeCommand implements Command {

    static final String USAGE = """
            사용법: ./kasl-repo release freeze <버전(세 자리, 예: 0.1.0)>
              릴리스할 때 스키마 변경 파일(scripts/migrations-released.txt), 업그레이드 기준선(scripts/upgrade/baselines/<버전>.sql),
              템플릿 지문(scripts/skeleton-released.txt), 사이트용 API 목록(scripts/public-api-released.txt)을 그 버전으로
              고정합니다. 하나라도 실패하면 쓴 것을 되돌립니다.
              먼저 README와 docs/status.md 등에 적은 지금 버전이 이 버전과 같은지, 법령 확인 조건(원문을 대조한 지 6개월 안, 시행된 예정 없음, CHANGELOG의 "법령 반영")에
              맞는지 봅니다.
              마이너 릴리스는 Windows·macOS의 OS 확인 기록도 봅니다. 맞지 않으면 아무것도 고정하지 않습니다.""";

    /** 고정하는 네 단계. 테스트는 가짜를 넣는다. */
    interface Steps {

        /** 스키마 변경 파일 검사와 고정. 종료 코드. */
        int schemaSql(Context context, String version) throws Exception;

        /** 업그레이드 기준선 만들기. 실패하면 예외. */
        void baseline(Context context, String version) throws Exception;

        /** 템플릿 지문 적기. 종료 코드. */
        int skeleton(Context context, String version) throws Exception;

        /** 사이트용 API 목록 고정. 종료 코드. */
        int publicApi(Context context, String version) throws Exception;
    }

    private static final Steps REAL = new Steps() {

        @Override
        public int schemaSql(Context context, String version) {
            return CheckMigrationsCommand.freeze(context, version);
        }

        @Override
        public void baseline(Context context, String version) throws IOException {
            CheckUpgradeCommand.makeBaseline(context, version);
        }

        @Override
        public int skeleton(Context context, String version) throws IOException {
            return Skeleton.freeze(context.root(), version, context.out());
        }

        @Override
        public int publicApi(Context context, String version) throws IOException {
            return PublicApi.freeze(context, version);
        }
    };

    /** OS 확인 조건. 문제가 없으면 빈 목록. 테스트는 가짜를 넣는다. */
    @FunctionalInterface
    interface Gate {

        List<String> problems(Path root);
    }

    /** 법령 확인 조건. 문제가 없으면 빈 목록. 테스트는 가짜를 넣는다. */
    @FunctionalInterface
    interface Laws {

        List<String> problems(Path root, String version);
    }

    /** 지금 버전을 적은 글의 조건. 문제가 없으면 빈 목록. 테스트는 가짜를 넣는다. */
    @FunctionalInterface
    interface Texts {

        List<String> problems(Path root, String version);
    }

    private final Steps steps;

    private final Gate gate;

    private final Laws laws;

    private final Texts texts;

    /** 실제 단계와 OS 확인·법령 확인·버전 글 조건을 쓴다. */
    public ReleaseFreezeCommand() {
        this(REAL, OsGate::check, LawGate::check, VersionTexts::check);
    }

    ReleaseFreezeCommand(Steps steps, Gate gate, Laws laws, Texts texts) {
        this.steps = steps;
        this.gate = gate;
        this.laws = laws;
        this.texts = texts;
    }

    @Override
    public String name() {
        return "release freeze";
    }

    @Override
    public String summary() {
        return "릴리스할 버전으로 스키마 변경 파일, 업그레이드 기준선, 템플릿 지문, 사이트용 API 목록을 고정합니다";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.REPO;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) throws Exception {
        if (args.size() != 1 || !ReleaseVersions.valid(args.getFirst())) {
            throw DevToolException.usage(USAGE);
        }
        String version = args.getFirst();
        Path root = context.root();
        List<String> textProblems = texts.problems(root, version);
        if (!textProblems.isEmpty()) {
            context.err()
                    .println("지금 버전을 적은 글이 릴리스할 버전(" + version + ")과 다릅니다. 아무것도 고정하지 않았습니다:");
            for (String problem : textProblems) {
                context.err()
                        .println("  - " + problem);
            }
            return Exit.FAIL;
        }
        List<String> lawProblems = laws.problems(root, version);
        if (!lawProblems.isEmpty()) {
            context.err()
                    .println("릴리스(" + version + ") 전에 법령 확인이 필요합니다. 아무것도 고정하지 않았습니다:");
            for (String problem : lawProblems) {
                context.err()
                        .println("  - " + problem);
            }
            return Exit.FAIL;
        }
        if (!ReleaseVersions.patch(version)) {
            List<String> problems = gate.problems(root);
            if (!problems.isEmpty()) {
                context.err()
                        .println(GuideText
                                .fold("마이너 릴리스(" + version + ") 전에 Windows·macOS의 OS 확인이 필요합니다. 아무것도 고정하지 않았습니다:"));
                for (String problem : problems) {
                    context.err()
                            .println("  - " + problem);
                }
                return Exit.FAIL;
            }
        }
        Path baseline = CheckUpgradeCommand.baseline(root, version);
        if (Files.exists(baseline)) {
            throw DevToolException.fail("이미 고정한 버전입니다(기준선이 있습니다): " + baseline);
        }
        List<Saved> saved = List.of(Saved.of(root.resolve(CheckMigrationsCommand.RELEASED)),
                Saved.of(root.resolve(CheckTemplateCommand.SKELETON_RELEASED)),
                Saved.of(root.resolve(PublicApi.RELEASED)));
        // Ctrl+C·TERM으로 끝나도 되돌린다(정리 목록은 신호에도 돈다). 끝까지 가면 등록을 지운다
        Cleanups.Registration rollback = context.cleanups()
                .register("release freeze 되돌리기", () -> {
                    try {
                        restore(context, saved, baseline);
                    } catch (IOException e) {
                        context.err()
                                .println("되돌리지 못했습니다: " + e.getMessage());
                    }
                });
        boolean done = false;
        try {
            context.out()
                    .println("① 스키마 변경 SQL을 검사하고 고정합니다");
            context.out()
                    .flush();
            if (steps.schemaSql(context, version) != Exit.OK) {
                context.err()
                        .println("스키마 변경 SQL 검사가 실패해 고정하지 않았습니다");
                return Exit.FAIL;
            }
            context.out()
                    .println("② 업그레이드 기준선을 만듭니다");
            context.out()
                    .flush();
            steps.baseline(context, version);
            context.out()
                    .println("③ 템플릿 지문을 적습니다");
            context.out()
                    .flush();
            if (steps.skeleton(context, version) != Exit.OK) {
                context.err()
                        .println("템플릿 지문을 적지 못했습니다");
                return Exit.FAIL;
            }
            context.out()
                    .println("④ 사이트용 API 목록을 고정합니다");
            context.out()
                    .flush();
            if (steps.publicApi(context, version) != Exit.OK) {
                context.err()
                        .println("사이트용 API 목록을 고정하지 못했습니다");
                return Exit.FAIL;
            }
            done = true;
        } finally {
            rollback.close();
            if (!done) {
                restore(context, saved, baseline);
            }
        }
        context.out()
                .println(new GuideText().line(version + ": 고정했습니다. 아래 파일을 함께 커밋하세요.")
                        .command(CheckMigrationsCommand.RELEASED)
                        .command("scripts/upgrade/baselines/" + version + ".sql")
                        .command(CheckTemplateCommand.SKELETON_RELEASED)
                        .command(PublicApi.RELEASED));
        return Exit.OK;
    }

    private static void restore(Context context, List<Saved> saved, Path baseline) throws IOException {
        List<String> restored = new ArrayList<>();
        for (Saved file : saved) {
            if (file.restore()) {
                restored.add(file.path()
                        .getFileName()
                        .toString());
            }
        }
        for (Path written : List.of(baseline, baseline.resolveSibling(baseline.getFileName() + ".tmp"))) {
            if (Files.deleteIfExists(written)) {
                restored.add(written.getFileName()
                        .toString() + "(지움)");
            }
        }
        if (!restored.isEmpty()) {
            context.err()
                    .println("실패해 쓴 것을 되돌렸습니다: " + String.join(", ", restored));
        }
    }

    /** 바꾸기 전의 파일 내용(없었으면 null). */
    private static final class Saved {

        private final Path path;
        private final byte @Nullable [] bytes;

        private Saved(Path path, byte @Nullable [] bytes) {
            this.path = path;
            this.bytes = bytes;
        }

        static Saved of(Path path) throws IOException {
            return new Saved(path, Files.exists(path) ? Files.readAllBytes(path) : null);
        }

        Path path() {
            return path;
        }

        /** 내용이 달라졌으면 되돌리고 true. */
        boolean restore() throws IOException {
            byte[] now = Files.exists(path) ? Files.readAllBytes(path) : null;
            if (Arrays.equals(now, bytes)) {
                return false;
            }
            if (bytes == null) {
                Files.delete(path);
            } else {
                Files.write(path, bytes);
            }
            return true;
        }
    }
}
