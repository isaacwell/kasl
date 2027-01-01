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
 * @param configPrepare
 *            화면까지 다르게 빌드하는 구성의 빌드. 없는 구성은 {@code startPrepare}로 빌드한다
 * @param usage
 *            사용법 오류에 보일 문구
 */
public record DevAppSettings(RunDevSettings dev, List<RunDevSettings.Step> startPrepare,
        Map<String, List<String>> configs, Map<String, List<RunDevSettings.Step>> configPrepare, String usage) {

    public DevAppSettings {
        startPrepare = List.copyOf(startPrepare);
        configs = new LinkedHashMap<>(configs);
        if (!configs.containsKey(DevApp.DEFAULT_CONFIG)) {
            throw new IllegalArgumentException("기본 구성이 없습니다");
        }
        configPrepare = Map.copyOf(configPrepare);
        if (!configs.keySet()
                .containsAll(configPrepare.keySet())) {
            throw new IllegalArgumentException("없는 구성의 빌드가 있습니다: " + configPrepare.keySet());
        }
    }

    /** 모든 구성을 같은 방법으로 빌드하는 설정. */
    public DevAppSettings(RunDevSettings dev, List<RunDevSettings.Step> startPrepare,
            Map<String, List<String>> configs, String usage) {
        this(dev, startPrepare, configs, Map.of(), usage);
    }

    /** 그 구성으로 실행할 jar의 빌드. */
    public List<RunDevSettings.Step> prepare(String config) {
        return configPrepare.getOrDefault(config, startPrepare);
    }

    /** 안내 문구에 넣을 명령 앞부분({@code ./kasl}, {@code .\kasl.cmd}, {@code ./kasl-repo demo}). */
    public String commands() {
        return dev.commands();
    }
}
