package dev.isaacwell.kasl.devtools.site.services;

import java.util.ArrayList;
import java.util.List;

/**
 * 상태 파일의 내용. 개발 PC에서 앱에 그대로 줄 수 있는 환경 변수다. 다른 명령이 키로 읽고 사람이 비교하므로 키의 이름과 줄의 순서를 유지한다.
 *
 * @param site
 *            사이트 코드
 * @param dbPort
 *            DB의 호스트 포트
 * @param appPassword
 *            앱 역할(app)의 비밀번호. 부트스트랩 SQL을 넣지 않았으면 빈 값
 * @param migratorPassword
 *            스키마 변경 역할(migrator)의 비밀번호
 * @param imagingPort
 *            imgproxy의 호스트 포트
 * @param sourcePort
 *            앱이 imgproxy에 원본을 주는 포트(앱이 나중에 연다)
 * @param mail
 *            메일 수신(mailpit)의 포트
 * @param dbSuperuserPassword
 *            DB 관리자(postgres)의 비밀번호
 */
record StateFile(String site, String dbPort, String appPassword, String migratorPassword, String imagingPort,
        String sourcePort, MailPorts mail, String dbSuperuserPassword) {

    /** 메일 수신의 호스트 포트. */
    record MailPorts(String smtp, String ui) {
    }

    List<String> lines() {
        List<String> lines = new ArrayList<>();
        lines.add("# 개발용 컨테이너(start --no-app, start, dev)가 만든 파일. 개발 PC에서 앱에 주는 환경 변수다. 저장소에 추가하지 않는다.");
        lines.add("KASL_ENVIRONMENT=development");
        lines.add("SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:" + dbPort + "/" + site + "?currentSchema=site");
        lines.add("SPRING_DATASOURCE_USERNAME=app");
        lines.add("SPRING_DATASOURCE_PASSWORD=" + appPassword);
        lines.add("KASL_MIGRATE_PASSWORD=" + migratorPassword);
        lines.add("KASL_IMAGING_BASEURL=http://127.0.0.1:" + imagingPort);
        lines.add("KASL_IMAGING_SOURCEPORT=" + sourcePort);
        lines.add("KASL_IMAGING_SOURCEBASEURL=http://host.containers.internal:" + sourcePort);
        // 앱은 운영과 같이 SMTP로 보낸다. 메일 수신(mailpit)이 받아 화면으로 보이고 밖으로 내보내지 않는다
        lines.add("SPRING_MAIL_HOST=127.0.0.1");
        lines.add("SPRING_MAIL_PORT=" + mail.smtp());
        lines.add("KASL_DEV_MAIL_UI=http://127.0.0.1:" + mail.ui());
        lines.add("KASL_DEV_DB_PORT=" + dbPort);
        lines.add("KASL_DEV_DB_SUPERUSER_PASSWORD=" + dbSuperuserPassword);
        return lines;
    }
}
