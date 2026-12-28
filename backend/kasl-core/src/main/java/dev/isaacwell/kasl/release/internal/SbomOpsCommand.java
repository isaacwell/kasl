package dev.isaacwell.kasl.release.internal;

import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsInvocation;
import dev.isaacwell.kasl.ops.OpsOption;
import dev.isaacwell.kasl.release.internal.SoftwareInventory.SbomComponent;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * {@code sbom}: 이 앱(실행 jar)에 든 오픈소스 목록을 보여 준다. 서버에서 {@code kasl-cmd <사이트> sbom [--find=<이름>]}으로 부른다. 권장 인프라 없이도 도는
 * 프레임워크 기능이다. 이미지의 OS 패키지는 들어 있지 않다(권장 인프라의 {@code kasl-sbom find}가 본다).
 *
 * <p>
 * 출력은 머리 줄(KASL 버전, 릴리스 태그·커밋) 다음에 한 줄에 하나씩 {@code 종류<탭>이름<탭>버전<탭>라이선스}다(종류는 {@code backend}, {@code frontend}).
 * {@code --find}를 주면 이름에 그 글자가 든 것만(대소문자 무시) 보이고, 하나도 없으면 1로 끝난다. SBOM이 둘 다 없으면 1이다.
 */
public class SbomOpsCommand implements OpsCommand {

    /** 명령 이름. */
    public static final String NAME = "sbom";

    private final SoftwareInventory inventory;

    private final ReleaseInfo release;

    /**
     * @param inventory
     *            jar의 SBOM
     * @param release
     *            jar의 버전 정보
     */
    public SbomOpsCommand(SoftwareInventory inventory, ReleaseInfo release) {
        this.inventory = inventory;
        this.release = release;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String descriptionKey() {
        return "kasl.ops.sbom.description";
    }

    @Override
    public boolean mutating() {
        return false;
    }

    @Override
    public List<OpsOption> options() {
        return List.of(OpsOption.optional("find", "kasl.ops.sbom.option.find"));
    }

    @Override
    public int run(OpsInvocation invocation) {
        Optional<List<SbomComponent>> backend = inventory.backend();
        Optional<List<SbomComponent>> frontend = inventory.frontend();
        if (backend.isEmpty() && frontend.isEmpty()) {
            invocation.println("kasl.ops.sbom.missing");
            return OpsExitCode.FAILED;
        }
        invocation.println("kasl.ops.sbom.header", orDash(release.kaslVersion()), orDash(release.siteVersion()),
                orDash(release.releaseTag()), orDash(release.releaseCommit()));
        if (backend.isEmpty()) {
            invocation.println("kasl.ops.sbom.no-backend");
        }
        if (frontend.isEmpty()) {
            invocation.println("kasl.ops.sbom.no-frontend");
        }
        String find = invocation.option("find");
        String needle = find == null
                ? null
                : find.strip()
                        .toLowerCase(Locale.ROOT);
        int shown = print(invocation, "backend", backend.orElse(List.of()), needle)
                + print(invocation, "frontend", frontend.orElse(List.of()), needle);
        if (find != null && shown == 0) {
            invocation.println("kasl.ops.sbom.not-found", find);
            return OpsExitCode.FAILED;
        }
        return OpsExitCode.OK;
    }

    private static int print(OpsInvocation invocation, String kind, List<SbomComponent> components,
            @Nullable String needle) {
        int shown = 0;
        for (SbomComponent component : components) {
            if (needle != null && !component.name()
                    .toLowerCase(Locale.ROOT)
                    .contains(needle)) {
                continue;
            }
            invocation.out()
                    .println(kind + "\t" + component.name() + "\t" + component.version() + "\t"
                            + component.licenses());
            shown++;
        }
        return shown;
    }

    private static String orDash(@Nullable String value) {
        return value == null ? "-" : value;
    }
}
