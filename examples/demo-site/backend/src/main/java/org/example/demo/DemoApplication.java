package org.example.demo;

import dev.isaacwell.kasl.core.KaslApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 데모 사이트의 시작점. 보안 설정, 엔티티 스캔, 스키마 변경은 코어의 자동 구성이 하므로 사이트에 따로 두지 않는다.
 */
@SpringBootApplication
public class DemoApplication {

    /**
     * 실행 모드(앱, 스키마 변경, 서버 명령)는 {@code KaslApplication}이 인자를 보고 정한다.
     */
    public static void main(String[] args) {
        KaslApplication.run(DemoApplication.class, args);
    }
}
