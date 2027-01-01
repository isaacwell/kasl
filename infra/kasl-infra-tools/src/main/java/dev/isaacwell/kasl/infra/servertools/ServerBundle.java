package dev.isaacwell.kasl.infra.servertools;

import java.nio.file.Files;
import java.nio.file.Path;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Workspace;

/** 사이트의 실행 스크립트가 받아 둔 서버 도구 번들(사이트의 KASL 버전과 같다)에서 파일을 꺼낸다. */
public final class ServerBundle {

    private ServerBundle() {
    }

    /**
     * 번들 안 파일 하나의 글.
     *
     * @param entry
     *            번들 안의 자리({@code kasl-infra-server/…})
     * @throws DevToolException
     *             번들이 없거나 그 안에 파일이 없으면 까닭을 적은 {@code 오류: …}(1)
     */
    public static String require(Workspace workspace, String entry) {
        Path bundle = ServerToolsCommand.defaultBundle(workspace);
        if (!Files.isRegularFile(bundle)) {
            throw InstallArgs.die("서버 도구 번들이 없습니다: " + bundle + " (" + ServerToolsCommand.bundleHint() + ")");
        }
        String text = BundleVersion.read(bundle, entry);
        if (text == null) {
            throw InstallArgs.die("서버 도구 번들에 " + entry + "가 없습니다: " + bundle);
        }
        return text;
    }
}
