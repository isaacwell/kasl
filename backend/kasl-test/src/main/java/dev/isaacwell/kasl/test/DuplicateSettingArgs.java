package dev.isaacwell.kasl.test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.bootstrap.ConfigurableBootstrapContext;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringApplicationRunListener;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * 테스트가 앱을 명령줄 인자로 띄울 때 같은 설정(이름에 점이 든 {@code --이름=값})을 두 번 주면 시작을 막는다. Spring은 같은 이름의 값을 쉼표로 이어 하나로 만든다:
 * {@code --kasl.files.dir=/a --kasl.files.dir=/b}는 {@code /a,/b}가 된다. 리눅스에서는 그 값도 경로라 조용히 엉뚱한 폴더를 쓰고, Windows에서만
 * {@code InvalidPathException}이 난다. 테스트 의존성(kasl-test)에만 있어 운영 앱에는 붙지 않는다. 점이 없는 인자(서버 명령의 옵션 {@code --ip}처럼 여러 번 줄 수
 * 있는 것)는 보지 않는다.
 */
final class DuplicateSettingArgs implements SpringApplicationRunListener {

    private final String[] args;

    DuplicateSettingArgs(SpringApplication application, String[] args) {
        this.args = args.clone();
    }

    @Override
    public void environmentPrepared(ConfigurableBootstrapContext bootstrapContext,
            ConfigurableEnvironment environment) {
        List<String> duplicates = duplicates(args);
        if (!duplicates.isEmpty()) {
            throw new IllegalStateException("같은 설정을 명령줄 인자로 두 번 넘겼습니다(Spring은 값을 쉼표로 잇습니다): "
                    + String.join(", ", duplicates) + ". 테스트의 인자 목록에서 앞의 것을 지우고 넘기세요(removeIf)");
        }
    }

    /** 두 번 이상 나온 설정 이름(나온 차례). */
    static List<String> duplicates(String... args) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String arg : args) {
            if (arg.equals("--")) {
                break;
            }
            if (!arg.startsWith("--")) {
                continue;
            }
            int equals = arg.indexOf('=');
            String name = equals < 0 ? arg.substring(2) : arg.substring(2, equals);
            if (name.contains(".")) {
                counts.merge(name, 1, Integer::sum);
            }
        }
        List<String> duplicates = new ArrayList<>();
        counts.forEach((name, count) -> {
            if (count > 1) {
                duplicates.add(name);
            }
        });
        return duplicates;
    }
}
