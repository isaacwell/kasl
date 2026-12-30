package dev.isaacwell.kasl.devtools.release;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.SiteCode;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 운영 중 버전에 들어 있는 것을 보관한 SBOM으로 확인한다: 취약점이 알려진 패키지가 들어 있는지 찾고({@code find}), 지금 알려진 취약점이 있는지 모두 검사한다({@code scan}). 운영자
 * PC의 사이트 저장소에서 실행한다. 이미지 파일이나 레지스트리는 필요 없다.
 *
 * <pre>
 *   ./kasl sbom find &lt;패키지&gt; [버전] [--release &lt;릴리스 버전&gt;]
 *   예: ./kasl sbom find log4j-core 2.17
 *       ./kasl sbom find openssl
 *   ./kasl sbom scan [--release &lt;릴리스 버전&gt;]
 * </pre>
 *
 * <ul>
 * <li>보는 곳: 이 PC의 보관소({@link ReleaseStore})에 있는 그 버전의 SBOM 전부(백엔드, 프론트, 이미지, 권장 인프라의 DB 이미지). 버전은 배포 기록의 마지막 배포, 배포 기록이
 * 없으면(권장 인프라를 쓰지 않는 사이트) 마지막으로 불러온 릴리스다. {@code --release}로 다른 버전을 고른다.
 * <li>find의 패키지: 이름(Maven은 {@code group:name}, npm은 {@code @scope/name}, OS 패키지는 이름)이나 패키지 주소(purl)에 그 글자가 들면(대소문자 무시)
 * 맞는다. 버전을 주면 같거나 그 버전으로 시작하는 것만({@code 2.17}은 {@code 2.17.1}과 맞고 {@code 2.170}과는 맞지 않는다).
 * <li>find의 출력: 첫 줄({@code #}으로 시작하는 요약) 다음에 한 줄에 하나씩 {@code 종류<탭>이름<탭>버전<탭>라이선스}.
 * <li>패키지를 찾는 규칙과 이 네 칸은 서버 도구 {@code infra/server/tools/kasl-sbom}의 {@code find}와 맞춘다(그쪽은 앞에 사이트와 운영 중 버전이 더 있다).
 * <li>scan: 기준은 {@code release scan}과 같다({@link VulnerabilityScan}). 릴리스 때 통과한 버전도 그 뒤에 알려진 취약점이 있으면 실패한다. 취약점 DB를 받으므로
 * 네트워크와 podman이 필요하다. 백엔드·프론트·이미지의 SBOM은 늘 있어야 하고, 기록에 줄이 있는 그 밖의 SBOM(DB 이미지)도 있어야 한다: 하나라도 없으면 멈춘다.
 * <li>종료 코드: find는 0(찾음), 1(없음), scan은 0(없음), 1(취약점 있음, 검사하지 못함). 공통으로 1({@code 오류: …}), 2(사용법).
 * </ul>
 */
public final class SbomCommand implements CommandAction {

    static final String USAGE = """
            사용법: ./kasl sbom find <패키지> [버전] [--release <릴리스 버전>]
              운영 중인 버전 이미지의 SBOM에서 Java·npm 라이브러리와 OS 패키지를 모두 찾습니다.
              예: ./kasl sbom find log4j-core 2.17
                  ./kasl sbom find openssl""";

    static final String SCAN_USAGE = """
            사용법: ./kasl sbom scan [--release <릴리스 버전>]
              운영 중인 버전에 지금 알려진 취약점이 있는지 이 PC에 보관한 SBOM으로 검사합니다.
              앱·DB 이미지의 운영체제 패키지, 서버 라이브러리, 화면 패키지를 모두 검사합니다.
              수정할 수 있는 HIGH 이상이 있거나 하나라도 검사하지 못하면 1로 끝납니다.
              Podman과 인터넷 연결이 필요합니다(취약점 정보를 받습니다).
              Java 실행 환경(JRE)의 취약점은 찾지 못합니다.""";

    /** 이미지가 있는 릴리스에 늘 있는 SBOM. */
    private static final List<String> REQUIRED = List.of("backend", "frontend", "image");

    private final Containers containers;

    public SbomCommand() {
        this(Containers.podman());
    }

    SbomCommand(Containers containers) {
        this.containers = containers;
    }

    /** 등록할 경로: {@code sbom find}, {@code sbom scan}. 하위 명령은 고정 인자로 넘긴다. */
    public static List<Command> commands() {
        SbomCommand sbom = new SbomCommand();
        Set<Workspace.Kind> site = EnumSet.of(Workspace.Kind.SITE);
        return List.of(
                new Alias("sbom find", sbom, List.of("find"), "운영 중 버전의 SBOM에서 패키지를 찾습니다(운영자 PC)", USAGE,
                        Section.RELEASE, site),
                new Alias("sbom scan", sbom, List.of("scan"), "운영 중 버전에 알려진 취약점이 있는지 검사합니다(운영자 PC)", SCAN_USAGE,
                        Section.RELEASE, site));
    }

    /**
     * 볼 버전.
     *
     * @param site
     *            사이트 코드
     * @param version
     *            버전
     * @param basis
     *            그 버전을 고른 근거
     * @param sboms
     *            보관한 SBOM(종류 → 파일)
     * @param kept
     *            보관한 폴더
     * @param recorded
     *            기록에 줄이 있는 SBOM의 종류(값이 비었거나 파일이 없는 것도 든다)
     */
    private record Target(String site, String version, String basis, Map<String, Path> sboms, Path kept,
            Set<String> recorded) {
    }

    @Override
    public int run(Context context, List<String> args) {
        String action = args.isEmpty() ? "" : args.getFirst();
        String usage = action.equals("scan") ? SCAN_USAGE : USAGE;
        if (!action.equals("find") && !action.equals("scan")) {
            throw DevToolException.usage(USAGE + "\n" + SCAN_USAGE);
        }
        List<String> positional = new ArrayList<>();
        String release = null;
        for (int i = 1; i < args.size(); i++) {
            String arg = args.get(i);
            if (arg.equals("--release")) {
                if (i + 1 >= args.size()) {
                    throw DevToolException.usage(usage);
                }
                release = args.get(++i);
            } else if (arg.startsWith("--")) {
                throw DevToolException.usage(usage);
            } else {
                positional.add(arg);
            }
        }
        if (action.equals("scan")) {
            if (!positional.isEmpty()) {
                throw DevToolException.usage(usage);
            }
            return scan(context, target(context, release));
        }
        if (positional.isEmpty() || positional.size() > 2 || positional.getFirst()
                .isBlank()) {
            throw DevToolException.usage(usage);
        }
        Target target = target(context, release);
        return print(context.out(), target.site(), target.version(), target.basis(), target.sboms(),
                positional.getFirst(), positional.size() == 2 ? positional.get(1) : null);
    }

    private static Target target(Context context, @Nullable String release) {
        String site = SiteCode.read(context.root());
        if (site == null) {
            throw ReleaseRecord.die(SiteCode.APPLICATION_YAML + "의 " + SiteCode.KEY + "를 읽을 수 없습니다");
        }
        ReleaseStore store = ReleaseStore.of(context);
        String basis;
        String version;
        if (release != null) {
            version = release.replaceFirst("^v", "");
            basis = "--release";
        } else {
            version = store.deployedVersion(site);
            basis = "이 PC의 운영 서버 배포 기록. 다른 운영자가 배포했으면 다를 수 있습니다";
            if (version == null) {
                version = store.loadedVersion(site);
                basis = "불러온 릴리스(운영 서버 배포 기록 없음)";
            }
        }
        if (version == null) {
            throw ReleaseRecord.die(site + "의 배포 기록도 불러온 릴리스도 없습니다: " + store.siteDir(site)
                    + " (./kasl release load가 기록과 SBOM을 보관합니다)");
        }
        Map<String, Path> sboms = store.sboms(site, version);
        if (sboms.isEmpty()) {
            throw ReleaseRecord.die(site + " " + version + "의 SBOM이 이 PC에 없습니다: " + store.releaseDir(site, version)
                    + " (그 버전의 릴리스 파일로 ./kasl release load를 다시 하면 보관됩니다)");
        }
        Set<String> recorded = new LinkedHashSet<>();
        for (String key : store.record(site, version)
                .keySet()) {
            String kind = ReleaseRecord.sbomKind(key);
            if (kind != null) {
                recorded.add(kind);
            }
        }
        return new Target(site, version, basis, sboms, store.releaseDir(site, version), recorded);
    }

    private int scan(Context context, Target target) {
        Set<String> missing = new LinkedHashSet<>(REQUIRED);
        missing.addAll(target.recorded());
        missing.removeAll(target.sboms()
                .keySet());
        if (!missing.isEmpty()) {
            throw ReleaseRecord.die(target.site() + " " + target.version() + "의 SBOM 가운데 없는 것이 있어 검사할 수 없습니다: "
                    + String.join(", ", missing) + " (" + target.kept()
                    + ". 그 버전의 릴리스 파일로 ./kasl release load를 다시 하면 보관됩니다)");
        }
        PrintStream out = context.out();
        out.println(new GuideText().line("운영 중 버전의 취약점을 검사합니다.")
                .item("사이트", target.site())
                .item("버전", target.version())
                .item("근거", target.basis()));
        out.flush();
        int code = VulnerabilityScan.sboms(context, containers, target.sboms());
        GuideText last = new GuideText().blank()
                .text("Java 실행 환경(JRE)의 취약점은 이 검사로 찾지 못합니다.");
        if (code != Exit.OK) {
            last.text("수정된 버전은 새로 릴리스해 배포해야 운영 사이트에 반영됩니다.");
        }
        out.println(last);
        out.flush();
        return code;
    }

    private static int print(PrintStream out, String site, String version, String basis, Map<String, Path> sboms,
            String needle, @Nullable String wanted) {
        out.println("# " + site + " " + version + " (" + basis + ", SBOM " + String.join(", ", sboms.keySet())
                + "). 종류, 이름, 버전, 라이선스");
        int found = 0;
        for (Map.Entry<String, Path> sbom : sboms.entrySet()) {
            for (Sboms.Component component : Sboms.components(sbom.getKey(), sbom.getValue())) {
                if (Sboms.nameMatches(component, needle) && Sboms.versionMatches(component.version(), wanted)) {
                    out.println(component.kind() + "\t" + component.name() + "\t" + component.version() + "\t"
                            + component.licenses());
                    found++;
                }
            }
        }
        if (found == 0) {
            out.println("찾지 못했습니다: " + needle + (wanted == null ? "" : " " + wanted));
        }
        out.flush();
        return found == 0 ? Exit.FAIL : Exit.OK;
    }
}
