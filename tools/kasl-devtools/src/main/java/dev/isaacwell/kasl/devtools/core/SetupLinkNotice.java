package dev.isaacwell.kasl.devtools.core;

import java.nio.file.Path;

import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 첫 관리자 설정 링크를 보는 명령을 알리는 묶음. 개발용 실행과 실제 서버 E2E가 함께 쓴다(같은 문장을 여러 곳에 적지 않게).
 *
 * <p>
 * 링크 값은 넣지 않는다: 화면 출력이 기록에 남아도 링크가 섞이지 않게 파일로만 준다.
 */
public final class SetupLinkNotice {

    private SetupLinkNotice() {
    }

    /**
     * 안내에 묶음을 더한다.
     *
     * @param linkFile
     *            링크 파일의 경로. 명령을 실행한 루트(사이트 루트나 저장소 루트) 기준의 상대 경로를 넘긴다
     * @param windows
     *            Windows면 {@code type}, 아니면 {@code cat}으로 보는 명령을 알린다
     */
    public static void addTo(GuideText guide, Path linkFile, boolean windows) {
        guide.blank()
                .line("처음 로그인할 때")
                .text("아래 명령으로 첫 관리자 설정 링크를 확인합니다.")
                .command((windows ? "type " : "cat ") + linkFile);
    }
}
