package dev.isaacwell.kasl.db;

import java.util.ArrayList;
import java.util.List;

/**
 * 지금 설정으로는 실행할 수 없고 점검 모드에서 적용해야 하는 스키마 변경이 있을 때 던진다. 이 예외가 나면 아무 변경도 적용되지 않은 상태다.
 *
 * <ul>
 * <li>{@code -- kasl:maintenance-required} 표시가 있는 파일({@link #scripts()}): 테이블을 오래 잠그거나 이전 버전의 앱이 함께 동작할 수 없는 변경이라는
 * 선언이다.
 * <li>이전 앱과 함께 동작한다는 표시({@code -- kasl:compatible-with-previous-app: <이유>})가 없는 파일({@link #undeclaredScripts()}): 그 표시를
 * 요구하는 실행(무중단 배포)에서만 거부한다.
 * </ul>
 *
 * <p>
 * 배포 스크립트가 점검 모드 절차로 바꾸고 운영자 확인을 받은 뒤 {@code --kasl.migrate.allow-maintenance=true}로 다시 실행한다.
 */
public class MaintenanceRequiredException extends RuntimeException {

    private final transient List<String> scripts;

    private final transient List<String> undeclaredScripts;

    /**
     * @param scripts
     *            점검 표시가 있는 파일(클래스패스 위치)
     */
    public MaintenanceRequiredException(List<String> scripts) {
        this(scripts, List.of());
    }

    /**
     * @param scripts
     *            점검 표시가 있는 파일(클래스패스 위치)
     * @param undeclaredScripts
     *            이전 앱과 함께 동작한다는 표시가 없는 파일(클래스패스 위치)
     */
    public MaintenanceRequiredException(List<String> scripts, List<String> undeclaredScripts) {
        super(message(scripts, undeclaredScripts));
        this.scripts = List.copyOf(scripts);
        this.undeclaredScripts = List.copyOf(undeclaredScripts);
    }

    private static String message(List<String> scripts, List<String> undeclaredScripts) {
        List<String> parts = new ArrayList<>();
        if (!scripts.isEmpty() || undeclaredScripts.isEmpty()) {
            parts.add("점검이 필요한 스키마 변경(테이블을 오래 잠그거나 이전 앱과 함께 동작할 수 없는 변경)이 있습니다. 점검 모드에서 "
                    + "--kasl.migrate.allow-maintenance=true로 실행하세요: " + scripts);
        }
        if (!undeclaredScripts.isEmpty()) {
            parts.add("이전 앱과 함께 동작한다는 선언(파일 첫 줄의 " + KaslMigrator.COMPATIBLE_MARKER
                    + " <이유>)이 없는 스키마 변경이 있습니다. 점검 모드로 배포하세요: " + undeclaredScripts);
        }
        return String.join(" / ", parts);
    }

    /**
     * 점검 표시가 있는 파일(클래스패스 위치).
     */
    public List<String> scripts() {
        return scripts;
    }

    /**
     * 이전 앱과 함께 동작한다는 표시가 없는 파일(클래스패스 위치). 그 표시를 요구하지 않는 실행에서는 비어 있다.
     */
    public List<String> undeclaredScripts() {
        return undeclaredScripts;
    }
}
