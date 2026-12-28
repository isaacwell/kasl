package dev.isaacwell.kasl.db;

import java.util.List;

/**
 * 적용할 스키마 변경에 {@code -- kasl:maintenance-required} 표시가 있는데 실행을 허용하지 않았을 때 던진다.
 *
 * <p>
 * 표시는 "이 변경은 사이트를 멈추고 해야 한다"는 선언이다. 배포 스크립트가 점검 모드 절차로 바꾸고 운영자 확인을 받은 뒤 {@code --kasl.migrate.allow-maintenance=true}로
 * 다시 실행한다. 이 예외가 나면 아무 변경도 적용되지 않은 상태다.
 */
public class MaintenanceRequiredException extends RuntimeException {

    private final transient List<String> scripts;

    /**
     * @param scripts
     *            표시가 있는 파일(클래스패스 위치)
     */
    public MaintenanceRequiredException(List<String> scripts) {
        super("점검이 필요한 스키마 변경이 있습니다. 점검 모드에서 --kasl.migrate.allow-maintenance=true로 실행하세요: " + scripts);
        this.scripts = List.copyOf(scripts);
    }

    /**
     * 표시가 있는 파일(클래스패스 위치).
     */
    public List<String> scripts() {
        return scripts;
    }
}
