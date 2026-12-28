package dev.isaacwell.kasl.infra.deploy;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.release.ReleaseStore;

/**
 * 배포하는 버전의 SBOM을 서버의 배포 기록 곁으로 보낸다. SBOM은 {@code release load}가 이 PC의 보관소({@link ReleaseStore})에 둔 것이다. 서버의
 * {@code kasl-deploy sbom <사이트> <버전> <종류>}가 표준 입력으로 받아 {@code ~/.config/kasl/<사이트>/state/sbom/<버전>/<종류>.cdx.json}에 둔다.
 * 서버의 {@code kasl-sbom find}가 그것을 읽는다.
 */
final class SbomTransfer {

    /** 꼭 있어야 하는 종류(앱 이미지의 릴리스가 늘 만드는 것). DB 이미지(권장 인프라의 확장)는 있으면 보낸다. */
    static final List<String> REQUIRED = List.of("backend", "frontend", "image");

    private SbomTransfer() {
    }

    /** 이미지 이름의 태그. 없으면 빈 글자. */
    static String tag(String image) {
        String name = image.contains("@") ? image.substring(0, image.indexOf('@')) : image;
        int colon = name.lastIndexOf(':');
        if (colon < 0 || colon < name.lastIndexOf('/')) {
            return "";
        }
        return name.substring(colon + 1);
    }

    /** 이미지 이름의 버전(태그). {@code localhost/demo:1.4.0} → {@code 1.4.0}. 태그가 없으면 멈춘다. */
    static String version(String image) {
        String name = image.contains("@") ? image.substring(0, image.indexOf('@')) : image;
        int colon = name.lastIndexOf(':');
        if (colon < 0 || colon < name.lastIndexOf('/')) {
            throw DeployArgs.die("이미지 이름에 버전(태그)이 없습니다: " + image);
        }
        return name.substring(colon + 1);
    }

    /**
     * 보관소의 그 버전 SBOM. 꼭 있어야 하는 종류가 빠졌으면 멈춘다: 이미지와 SBOM이 같은 릴리스에서 왔다는 것을 서버 기록에 남기기 위해서다.
     */
    static Map<String, Path> find(ReleaseStore store, String site, String version) {
        Map<String, Path> sboms = store.sboms(site, version);
        List<String> missing = REQUIRED.stream()
                .filter(kind -> !sboms.containsKey(kind))
                .toList();
        if (!missing.isEmpty()) {
            throw DeployArgs.die(site + " " + version + "의 SBOM(" + String.join(", ", missing) + ")이 이 PC의 보관소에 없습니다: "
                    + store.releaseDir(site, version) + " (그 버전의 릴리스 파일로 ./kasl release load를 먼저 실행하세요)");
        }
        return sboms;
    }

    /** SBOM 하나를 받는 서버 명령(ssh가 셸에 넘기는 한 줄). 값은 모두 모양을 본 것이다. */
    static String putCommand(String site, String version, String kind) {
        return DeployArgs.REMOTE + " sbom " + site + " " + version + " " + kind;
    }

    /**
     * SBOM을 모두 보낸다.
     *
     * @param sender
     *            서버 명령과 보낼 파일을 받아 {@code ssh <대상> <명령> < 파일}을 돌린다
     */
    static void send(Map<String, Path> sboms, String site, String version,
            BiFunction<String, Path, ProcResult> sender) {
        for (Map.Entry<String, Path> sbom : sboms.entrySet()) {
            ProcResult result = sender.apply(putCommand(site, version, sbom.getKey()), sbom.getValue());
            if (!result.ok()) {
                throw new DevToolException(result.exitCode(), "오류: SBOM을 서버에 보내지 못했습니다: " + sbom.getKey());
            }
        }
    }
}
