package dev.isaacwell.kasl.devtools.site.rundev;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link DevApp}의 설정: {@code dev}와 함께 쓰는 것({@link RunDevSettings}) 위에 {@code start}만 쓰는 것.
 *
 * @param dev
 *            {@code dev}의 설정(상태 폴더, 개발용 컨테이너, 실행 jar, 첫 관리자 아이디, 앱에 더 주는 인자)
 * @param startPrepare
 *            {@code start}·{@code restart}의 빌드. 화면(프론트 빌드 산출물)을 jar에 넣는다
 * @param configs
 *            구성 이름과 그 구성에서 앱에 더 주는 인자. 첫 것이 기본({@value DevApp#DEFAULT_CONFIG})이다
 * @param usage
 *            사용법 오류에 보일 문구
 */
public record DevAppSettings(RunDevSettings dev, List<RunDevSettings.Step> startPrepare,
        Map<String, List<String>> configs, String usage) {

    public DevAppSettings {
        startPrepare = List.copyOf(startPrepare);
        configs = new LinkedHashMap<>(configs);
        if (!configs.containsKey(DevApp.DEFAULT_CONFIG)) {
            throw new IllegalArgumentException("기본 구성이 없습니다");
        }
    }

    /** 안내 문구에 넣을 명령 앞부분({@code ./kasl}, {@code .\kasl.cmd}, {@code ./kasl-repo demo}). */
    public String commands() {
        return dev.commands();
    }
}
