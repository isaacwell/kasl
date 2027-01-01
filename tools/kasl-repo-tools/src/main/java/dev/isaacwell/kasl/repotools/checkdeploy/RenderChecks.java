package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.repotools.linuxcheck.BoxIo;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.infra.site.InfraCommand;
import dev.isaacwell.kasl.infra.site.SiteConf;
import dev.isaacwell.kasl.infra.site.ApiCallerNames;
import dev.isaacwell.kasl.infra.site.InboundCallerNames;
import dev.isaacwell.kasl.infra.site.SiteSecrets;
import dev.isaacwell.kasl.newsite.SiteFile;
import dev.isaacwell.kasl.repotools.newsite.RepoSiteTemplate;

/**
 * 견본 사이트의 설정을 채워 보는 검사.
 *
 * <ul>
 * <li>① 견본 사이트의 site.conf를 만듦(새 사이트 생성기)
 * <li>② kasl-render로 Quadlet·Caddy 파일을 채움
 * <li>②-2 선택 모듈의 비밀 값
 * <li>②-3 외부 PostgreSQL
 * <li>②-4 역할별 스위치({@link RoleChecks})
 * <li>②-5 앞단의 업로드 한도
 * <li>②-6 방문자 접속 로그의 보관 기간
 * <li>②-7 아웃바운드 프록시
 * <li>②-8 예전 마스터 키
 * <li>②-9 사이트 기능의 비밀 값
 * <li>②-10 받는 파일의 종류, sudo로 부를 때의 경로 옵션, 유닛에 들어가는 값의 글자
 * <li>②-11 무중단 배포({@link BlueGreenChecks})
 * <li>②-12 사이트의 산출물 폴더와 추가 호스트({@link SiteExtensionChecks})
 * </ul>
 */
final class RenderChecks {

    static final String APP_UNIT = "quadlet/" + SITE + "-app.container";
    private static final String IMAGE_APP = "localhost/" + SITE + ":0.0.0";

    private final Checker c;
    private final BoxPath work;
    private final BoxPath siteConf;
    private final BoxPath setupConf;

    RenderChecks(Checker checker) {
        this.c = checker;
        this.work = checker.work();
        this.siteConf = work.resolve("site/" + SITE + "/deploy/site.conf");
        this.setupConf = work.resolve("etc-kasl/setup.conf");
    }

    void run() {
        fillSiteConf();
        if (!c.linux()) {
            c.skipLinuxOnly("kasl-render와 채운 서버 파일의 검사(②, ②-2, ④, ④-2, ⑤, ⑥의 Caddy 검사, ⑥-2)");
            return;
        }
        render();
        moduleSecrets();
        previousMasterKeys();
        c.step("②-8-1 공개 API의 서버 호출자 (API_CALLERS)");
        callers(ApiCallerNames.KEY, "kasl.security.rate-limit.callers.", ApiCallerNames::problem);
        c.step("②-8-2 외부 서버를 확인하는 비밀 값 (INBOUND_CALLERS)");
        callers(InboundCallerNames.KEY, "kasl.inbound.callers.", InboundCallerNames::problem);
        siteSecrets();
        externalDb();
        new RoleChecks(c).run();
        uploadLimit();
        accessLogRetention();
        outbound();
        callerInput();
        new BlueGreenChecks(c).render();
        new SiteExtensionChecks(c).render();
    }

    /**
     * ②-10 호출자가 준 파일과 값. kasl-render는 운영자가 비밀번호 없이 서비스 사용자로 부르는 도구다. 배포 폴더와 server.conf에서 일반 파일만 읽고(심볼릭 링크를 따라가면 서비스
     * 사용자만 읽을 수 있는 파일의 내용이 결과에 들어간다), sudo로 불렸으면 읽고 쓸 경로를 받지 않으며, 유닛의 다른 줄이나 다른 환경 변수가 될 수 있는 값을 거부한다.
     */
    private void callerInput() {
        c.step("②-10 받는 파일의 종류, sudo로 부를 때의 경로 옵션, 유닛에 들어가는 값");
        BoxPath base = work.resolve("caller-input");
        c.delete(base);
        BoxPath conf = base.resolve("conf/" + SITE);
        BoxPath serverConf = conf.resolve("server.conf");
        BoxPath secret = base.resolve("private/secret");
        c.write(secret, PRIVATE_MARK + "\n");
        BoxPath out = base.resolve("out");
        Runnable reset = () -> {
            c.delete(conf);
            c.delete(out);
            c.mkdirs(conf.resolve("deploy"));
            c.copy(siteConf, conf.resolve("deploy/site.conf"));
            c.copy(work.resolve("site/" + SITE + "/server.conf"), serverConf);
        };
        List<String> toOut = List.of("--out", out.toString());

        // 심볼릭 링크: 설정 파일은 내용이 맞는 파일을 가리켜도 거부한다
        for (String name : List.of("deploy/site.conf", "server.conf", "deploy/maintenance.html", "deploy/down.html")) {
            reset.run();
            BoxPath target = secret;
            if (name.endsWith(".conf")) {
                target = base.resolve("private/copy.conf");
                c.copy(conf.resolve(name), target);
                c.delete(conf.resolve(name));
            }
            c.symlink(conf.resolve(name), target.toString());
            expectCallerRejected(base, name + "이 심볼릭 링크", "일반 파일이 아닙니다", Map.of(), toOut);
        }
        // FIFO: 읽으면 끝나지 않는다
        reset.run();
        c.runQuiet(c.linuxProc("mkfifo", conf.resolve("deploy/down.html")
                .toString()));
        expectCallerRejected(base, "deploy/down.html이 FIFO", "일반 파일이 아닙니다", Map.of(), toOut);

        // sudo로 불렸을 때의 경로 옵션
        reset.run();
        Map<String, String> sudo = Map.of("SUDO_USER", "operator", "SUDO_UID", "20000");
        for (List<String> option : List.of(toOut, List.of("--deploy-dir", conf.resolve("deploy")
                .toString()), List.of("--server-conf", serverConf.toString()))) {
            expectCallerRejected(base, "sudo로 부른 " + option.getFirst(), "sudo로 실행할 때 사용할 수 없습니다", sudo, option);
        }
        // 사이트 이름만 준 호출(사이트 설치와 배포의 안쪽 호출)은 sudo 아래에서도 된다
        if (callerRender(base, sudo, List.of()) != 0 || !c.exists(base.resolve("xdg/containers/systemd/" + SITE
                + "-app.container"))) {
            c.cat(base.resolve("log"));
            c.fail("sudo로 부른 kasl-render <사이트>가 유닛을 만들지 않습니다");
        }

        // 유닛에 들어가는 값: 이미지 이름과 server.conf
        for (String image : List.of(IMAGE_APP + "\n[Service]\nExecStartPre=/bin/true", IMAGE_APP + " x", "-x")) {
            List<String> options = new ArrayList<>(toOut);
            options.addAll(List.of("--image-app", image));
            expectCallerRejected(base, "틀린 --image-app", "이미지 이름의 형식이 올바르지 않습니다", Map.of(), options);
        }
        for (String value : List.of("x EXTRA=1", "x\tEXTRA=1", "x\"", "x'", "x\\", "x%n", "$x", "`x`", "x@SITE@")) {
            reset.run();
            c.setConfValue(serverConf, "R2_AUDIT_BUCKET", value);
            expectCallerRejected(base, "server.conf의 값 " + value, "R2_AUDIT_BUCKET에 사용할 수 없는 글자", Map.of(), toOut);
        }
        reset.run();
        if (callerRender(base, Map.of(), toOut) != 0) {
            c.cat(base.resolve("log"));
            c.fail("일반 파일과 올바른 값인데 kasl-render가 실패했습니다");
        }
        c.delete(base);
        c.say("kasl-render: 심볼릭 링크·FIFO, sudo로 부른 경로 옵션, 유닛의 구조를 바꾸는 값을 거부합니다");
    }

    /** 검사가 서비스 사용자만 읽는 파일 자리에 두는 내용. 결과나 화면에 나오면 안 된다. */
    static final String PRIVATE_MARK = "kasl-check-private-file";

    private void expectCallerRejected(BoxPath base, String what, String message, Map<String, String> env,
            List<String> options) {
        int code = callerRender(base, env, options);
        BoxPath log = base.resolve("log");
        BoxPath out = base.resolve("out");
        boolean leaked = c.contains(log, PRIVATE_MARK) || (c.exists(out) && c.walkFiles(out)
                .stream()
                .anyMatch(file -> c.contains(file, PRIVATE_MARK)));
        if (code == 0 || leaked || !c.contains(log, message)) {
            c.cat(log);
            c.fail("kasl-render: " + what + " → 거부하지 않았거나 까닭을 알리지 않았습니다(종료 코드 " + code
                    + (leaked ? ", 파일 내용이 결과에 나왔습니다" : "") + ")");
        }
    }

    private int callerRender(BoxPath base, Map<String, String> env, List<String> options) {
        c.writeScript(base.resolve("bin/systemctl"), "#!/bin/sh\nexit 0\n");
        List<String> command = new ArrayList<>(
                List.of("timeout", "60", c.src("infra/server/tools/kasl-render").toString(), SITE));
        command.addAll(options);
        return c.proc(command)
                .env(c.pathWith(base.resolve("bin")))
                .env("KASL_CONF_ROOT", base.resolve("conf")
                        .toString())
                .env("XDG_CONFIG_HOME", base.resolve("xdg")
                        .toString())
                .env(env)
                .via(c.io(BoxIo.NONE.bothTo(base.resolve("log"))))
                .run()
                .exitCode();
    }

    /**
     * ②-7 아웃바운드 프록시. 인터넷 있는 egress에는 아웃바운드 프록시와 터널만 붙고 edge는 인터넷이 없다. 앱·작업 컨테이너는 outbound에 붙고, 허용한 이름만 AddHost로 아웃바운드
     * 프록시의 주소로 안다. 고정 포트 목적지는 connect-to로 주소만 바꾼다. 틀린 OUTBOUND_EXTRA와 한 포트에 목적지 둘은 거부한다.
     */
    private void outbound() {
        c.step("②-7 아웃바운드 프록시");
        BoxPath quadlet = work.resolve("out/quadlet");
        for (BoxPath unit : c.list(quadlet)) {
            String name = unit.name();
            if (c.grep(unit, "^Network=" + SITE + "-egress\\.network")
                    && !name.equals(SITE + "-outbound.container")
                    && !name.equals(SITE + "-tunnel.container")) {
                c.fail(name + ": 인터넷 있는 egress에 붙습니다(아웃바운드 프록시와 터널만 붙습니다)");
            }
        }
        expectLines(quadlet.resolve(SITE + "-edge.network"), "Internal=true");
        expectLines(quadlet.resolve(SITE + "-outbound.network"), "Internal=true");
        expectLines(quadlet.resolve(SITE + "-outbound.container"),
                "Network=" + SITE + "-outbound.network:ip=10.90.6.10",
                "Network=" + SITE + "-egress.network", "ReadOnly=true", "DropCapability=all", "NoNewPrivileges=true");
        expectLines(quadlet.resolve(SITE + "-tunnel.container"), "Network=" + SITE + "-egress.network");
        for (String name : List.of("app", "backup", "audit-upload", "alert@")) {
            expectLines(quadlet.resolve(SITE + "-" + name + ".container"), "Network=" + SITE + "-outbound.network");
        }
        // ①의 견본은 비상용 유닛까지 채운다(--emergency): 발급처(ACME)도 허용 목록에 든다
        for (String name : List.of("app", "backup", "audit-upload", "caddy-emergency")) {
            expectLines(quadlet.resolve(SITE + "-" + name + ".container"), "AddHost=api.cloudflare.com:10.90.6.10",
                    "AddHost=account_id.r2.cloudflarestorage.com:10.90.6.10",
                    "AddHost=acme-v02.api.letsencrypt.org:10.90.6.10");
        }
        expectLines(work.resolve("out/" + APP_UNIT),
                "Environment=KASL_OUTBOUND_CONNECTTO=email-smtp.ap-northeast-2.amazonaws.com:587:10.90.6.10:587");
        expectLines(quadlet.resolve(SITE + "-alert@.container"), "Environment=KASL_ALERT_CONNECT_ADDRESS=10.90.6.10");
        BoxPath gate = work.resolve("out/outbound/haproxy.cfg");
        expectLines(gate, "\tbind :443", "\tbind :587",
                "\tserver dest email-smtp.ap-northeast-2.amazonaws.com:587 resolvers dns resolve-prefer ipv4 init-addr none");
        if (!c.grep(gate,
                "^\\ttcp-request content reject unless \\{ var\\(txn\\.sni\\) -m str .*api\\.cloudflare\\.com")) {
            c.fail("아웃바운드 프록시 설정에 허용 목록의 SNI 규칙이 없습니다");
        }

        // ⑥-8이 띄울 견본: 사이트가 더한 이름과 표준이 아닌 SMTP 포트
        BoxPath serverConf = work.resolve("site/" + SITE + "/server.conf");
        String serverBase = c.read(serverConf);
        String siteBase = c.read(siteConf);
        c.write(serverConf, serverBase
                .replace("ALERT_SMTP_HOST=email-smtp.ap-northeast-2.amazonaws.com",
                        "ALERT_SMTP_HOST=smtp.kasl-check.test")
                .replace("ALERT_SMTP_PORT=587", "ALERT_SMTP_PORT=6465"));
        c.append(siteConf, "OUTBOUND_EXTRA=api.kasl-check.test\n");
        if (!renderQuietOut(OUTBOUND_OUT)) {
            c.fail("kasl-render (OUTBOUND_EXTRA)");
        }
        BoxPath extraGate = work.resolve(OUTBOUND_OUT + "/outbound/haproxy.cfg");
        expectLines(extraGate, "backend api.kasl-check.test", "\tbind :6465");
        expectLines(work.resolve(OUTBOUND_OUT + "/" + APP_UNIT), "AddHost=api.kasl-check.test:10.90.6.10",
                "Environment=KASL_OUTBOUND_CONNECTTO=smtp.kasl-check.test:6465:10.90.6.10:6465");
        for (String bad : List.of("*.example.org", "*", "192.0.2.1", "example.org:8443", "Example.org",
                "https://example.org")) {
            c.write(siteConf, siteBase + "OUTBOUND_EXTRA=" + bad + "\n");
            expectRejected("OUTBOUND_EXTRA=" + bad);
        }
        // 한 포트에 목적지 둘(외부 DB가 SMTP와 같은 포트), 443의 고정 목적지
        c.write(siteConf, siteBase);
        c.setConfValue(siteConf, "DB_MODE", "external");
        c.append(siteConf, "DB_BACKUP_KEEP_DAYS=30\n");
        c.write(serverConf, serverBase + "DB_HOST=db.example.org\nDB_PORT=587\nDB_SSLMODE=verify-full\n");
        expectRejected("외부 DB와 SMTP가 같은 포트(587)");
        c.write(serverConf, serverBase + "DB_HOST=db.example.org\nDB_PORT=443\nDB_SSLMODE=verify-full\n");
        expectRejected("외부 DB의 포트가 443");
        c.write(siteConf, siteBase);
        c.write(serverConf, serverBase);
        c.say("바깥 연결: egress에는 아웃바운드 프록시와 터널만, edge·outbound는 인터넷 없음, 허용 이름은 AddHost, 고정 포트는 connect-to");
    }

    /** 아웃바운드 프록시를 테스트할 견본(OUTBOUND_EXTRA, 표준이 아닌 SMTP 포트)의 채운 결과. ⑥-8이 이 아웃바운드 프록시 설정으로 띄운다. */
    static final String OUTBOUND_OUT = "out-outbound";
    /** 외부 PostgreSQL을 쓴 견본의 채운 결과. */
    static final String EXTERNAL_OUT = "out-external";
    /** 외부 PostgreSQL에서 KASL이 덤프하지 않는(DB_DUMP=dba) 견본의 채운 결과. */
    static final String EXTERNAL_DBA_OUT = "out-external-dba";

    /**
     * ②-3 외부 PostgreSQL. {@code DB_MODE=external}로 채우면 DB 유닛과 backend 네트워크가 없고, 앱·스키마 변경·덤프가 server.conf의 주소로 TLS
     * 접속한다(CA는 secret). {@code DB_DUMP=dba}면 덤프 유닛이 없고 백업이 업로드 파일만 올린다. 틀린 값은 거부한다. 사이트의 deploy/에 배포 템플릿이 있으면 읽지 않고
     * 알린다.
     */
    private void externalDb() {
        c.step("②-3 외부 PostgreSQL (DB_MODE=external)");
        BoxPath serverConf = work.resolve("site/" + SITE + "/server.conf");
        String serverBase = c.read(serverConf);
        String siteBase = c.read(siteConf);
        c.setConfValue(siteConf, "DB_MODE", "external");
        c.append(siteConf, "DB_BACKUP_KEEP_DAYS=30\n");
        c.append(serverConf, "DB_HOST=db.example.org\nDB_PORT=6543\nDB_SSLMODE=verify-full\n");
        if (!renderQuietOut(EXTERNAL_OUT)) {
            c.fail("kasl-render (DB_MODE=external)");
        }
        BoxPath quadlet = work.resolve(EXTERNAL_OUT + "/quadlet");
        String url = "Environment=SPRING_DATASOURCE_URL=jdbc:postgresql://db.example.org:6543/" + SITE
                + "?currentSchema=site&sslmode=verify-full&sslrootcert=/run/kasl/db-ca.crt";
        String ca = "Secret=" + SITE + ".db.ca-cert,type=mount,target=/run/kasl/db-ca.crt,mode=0444";
        // 외부 DB에는 아웃바운드 프록시(outbound)로 닿고, 연결할 주소만 아웃바운드 프록시로 바꾼다
        String egress = "Network=" + SITE + "-outbound.network";
        String connectTo = "Environment=KASL_OUTBOUND_CONNECTTO=db.example.org:6543:10.90.6.10:6543";
        expectAbsent(quadlet, SITE + "-db.container", SITE + "-backend.network");
        expectAbsent(work.resolve(EXTERNAL_OUT), "db");
        for (BoxPath unit : c.list(quadlet)) {
            if (c.grep(unit, SITE + "-db\\.service|" + SITE + "-backend\\.network|PGHOST=" + SITE + "-db")) {
                c.fail("외부 DB인데 이 서버의 DB·backend 네트워크를 가리킵니다: " + unit.name());
            }
        }
        for (String name : List.of("app", "migrate")) {
            BoxPath unit = quadlet.resolve(SITE + "-" + name + ".container");
            expectLines(unit, url, ca, egress);
        }
        expectLines(quadlet.resolve(SITE + "-migrate.container"), connectTo);
        // DBA의 백업이 30일이면 파일 백업의 60일이 큰 값이다
        expectLines(quadlet.resolve(SITE + "-app.container"), DEPLOYED_BACKUP_ENV + SiteConf.FILE_BACKUP_DAYS,
                REPLAY_KEEP_ENV + SiteConf.FILE_BACKUP_DAYS);
        if (!c.grep(quadlet.resolve(SITE + "-app.container"),
                "^Environment=KASL_OUTBOUND_CONNECTTO=(.*,)?db\\.example\\.org:6543:10\\.90\\.6\\.10:6543(,.*)?$")) {
            c.fail("외부 DB인데 앱의 kasl.outbound.connect-to에 DB가 없습니다");
        }
        for (String name : List.of("backup-dump", "predeploy-dump")) {
            BoxPath unit = quadlet.resolve(SITE + "-" + name + ".container");
            expectLines(unit, ca, egress, "Environment=PGHOST=db.example.org", "Environment=PGHOSTADDR=10.90.6.10",
                    "Environment=PGPORT=6543",
                    "Environment=PGSSLMODE=verify-full", "Environment=PGSSLROOTCERT=/run/kasl/db-ca.crt",
                    "Environment=PGUSER=backup");
        }
        expectLines(quadlet.resolve(SITE + "-backup.container"), "Environment=KASL_BACKUP_DB=1",
                "Wants=" + SITE + "-backup-dump.service");

        // KASL이 덤프하지 않는 사이트: 덤프 유닛이 없고 백업은 업로드 파일만(KASL_BACKUP_DB=0)
        c.setConfValue(siteConf, "DB_DUMP", "dba");
        if (!renderQuietOut(EXTERNAL_DBA_OUT)) {
            c.fail("kasl-render (DB_MODE=external DB_DUMP=dba)");
        }
        BoxPath dba = work.resolve(EXTERNAL_DBA_OUT + "/quadlet");
        expectAbsent(dba, SITE + "-db.container", SITE + "-backend.network", SITE + "-backup-dump.container",
                SITE + "-predeploy-dump.container");
        BoxPath backup = dba.resolve(SITE + "-backup.container");
        expectLines(backup, "Environment=KASL_BACKUP_DB=0");
        if (c.grep(backup, "backup-dump")) {
            c.fail("DB_DUMP=dba인데 백업 유닛이 덤프 유닛을 기다립니다");
        }
        c.setConfValue(siteConf, "DB_DUMP", "kasl");

        externalDbBackupDays();

        // require: CA 없이(경고와 함께) 채운다
        c.write(serverConf, serverBase + "DB_HOST=192.0.2.10\nDB_SSLMODE=require\n");
        // 덤프 유닛이 다시 생기므로 dba 결과(Quadlet 검사 대상)와 다른 폴더에 채운다
        if (!renderQuietOut("out-unknown")) {
            c.fail("kasl-render (DB_SSLMODE=require)");
        }
        BoxPath app = work.resolve("out-unknown/" + APP_UNIT);
        expectLines(app, "Environment=SPRING_DATASOURCE_URL=jdbc:postgresql://192.0.2.10:5432/" + SITE
                + "?currentSchema=site&sslmode=require");
        if (c.grep(app, "db\\.ca-cert")) {
            c.fail("DB_SSLMODE=require인데 앱 유닛에 CA secret이 있습니다");
        }

        // 거부: 암호화 없는 접속, 주소 없음, 형식이 틀린 주소·포트, 모르는 방식
        c.write(serverConf, serverBase + "DB_HOST=db.example.org\nDB_SSLMODE=disable\n");
        expectRejected("외부 DB에 DB_SSLMODE=disable");
        c.write(serverConf, serverBase + "DB_SSLMODE=verify-full\n");
        expectRejected("외부 DB에 DB_HOST 없음");
        c.write(serverConf, serverBase + "DB_HOST=db.example.org/x?ssl=false\nDB_SSLMODE=verify-full\n");
        expectRejected("DB_HOST에 주소가 아닌 글자");
        c.write(serverConf, serverBase + "DB_HOST=db.example.org\nDB_PORT=70000\nDB_SSLMODE=verify-full\n");
        expectRejected("DB_PORT가 범위 밖");
        c.write(serverConf, serverBase + "DB_HOST=db.example.org\nDB_SSLMODE=verify-full\n");
        c.setConfValue(siteConf, "DB_DUMP", "none");
        expectRejected("모르는 DB_DUMP");
        c.setConfValue(siteConf, "DB_DUMP", "kasl");
        c.setConfValue(siteConf, "DB_MODE", "managed");
        expectRejected("모르는 DB_MODE");
        // 컨테이너 DB인데 외부 주소가 남아 있거나 덤프를 DBA에 맡긴다고 적으면 거부한다(어느 쪽인지 헷갈리지 않게)
        c.write(siteConf, siteBase);
        expectRejected("DB_MODE=container인데 server.conf에 DB_HOST");
        c.write(serverConf, serverBase);
        c.setConfValue(siteConf, "DB_DUMP", "dba");
        expectRejected("DB_MODE=container인데 DB_DUMP=dba");
        c.write(siteConf, siteBase + "DB_BACKUP_KEEP_DAYS=30\n");
        expectRejected("DB_MODE=container인데 DB_BACKUP_KEEP_DAYS");
        c.write(siteConf, siteBase);

        // 역할 이름의 접두어: 앱·스키마 변경 유닛에 접두어와 앱 계정, 덤프 유닛에 backup 계정이 접두어를 붙여 들어간다
        c.setConfValue(siteConf, "DB_ROLE_PREFIX", SITE + "_");
        if (!renderQuietOut("out-role-prefix")) {
            c.fail("kasl-render (DB_ROLE_PREFIX)");
        }
        BoxPath prefixed = work.resolve("out-role-prefix/quadlet");
        expectLines(prefixed.resolve(SITE + "-app.container"),
                "Environment=SPRING_DATASOURCE_USERNAME=" + SITE + "_app",
                "Environment=KASL_DB_ROLEPREFIX=" + SITE + "_");
        expectLines(prefixed.resolve(SITE + "-migrate.container"), "Environment=KASL_DB_ROLEPREFIX=" + SITE + "_");
        for (String name : List.of("backup-dump", "predeploy-dump")) {
            expectLines(prefixed.resolve(SITE + "-" + name + ".container"), "Environment=PGUSER=" + SITE + "_backup");
        }
        dbAccessRules("out", "ops");
        dbAccessRules("out-role-prefix", SITE + "_ops");
        c.setConfValue(siteConf, "DB_ROLE_PREFIX", "Bad-Prefix");
        expectRejected("모양이 틀린 DB_ROLE_PREFIX");
        c.setConfValue(siteConf, "DB_ROLE_PREFIX", "");

        // 사이트의 deploy/에 있는 배포 템플릿은 읽지 않는다: 배포 템플릿은 늘 서버 도구 번들의 것을 쓴다
        BoxPath siteTemplate = work.resolve("site/" + SITE + "/deploy/quadlet/db.container.in");
        c.write(siteTemplate, "[Container]\nImage=@NOT_A_VALUE@\n");
        ProcResult ignored = c.proc(kaslRender("out-unknown"))
                .stdout(Sink.discard())
                .stderr(Sink.capture())
                .run();
        c.delete(work.resolve("site/" + SITE + "/deploy/quadlet"));
        if (!ignored.ok()) {
            c.context()
                    .err()
                    .print(ignored.stderr());
            c.fail("사이트의 deploy/에 있는 배포 템플릿을 읽었습니다");
        } else {
            c.say("사이트의 deploy/에 있는 배포 템플릿: 읽지 않음");
        }
        if (!renderSilently("out-unknown")) {
            c.fail("②-3 뒤 원래 값으로 kasl-render가 되지 않습니다");
        } else {
            c.say("외부 PostgreSQL: 채운 유닛과 거부할 값을 확인함");
        }
    }

    /** DB의 접속 허용표. 줄의 순서까지 본다: 운영자의 역할을 막는 줄이 비밀번호를 받는 줄보다 앞에 있어야 한다. */
    private void dbAccessRules(String out, String opsRole) {
        String operator = "\"/^" + opsRole + "_[a-z0-9_]+$\"";
        expectRules(out, "pg_hba.conf", List.of("local all all peer map=kasl", "host all " + operator + " all reject",
                "host all all 127.0.0.1/32 scram-sha-256", "host all all ::1/128 scram-sha-256",
                "host all all all scram-sha-256"));
        expectRules(out, "pg_ident.conf", List.of("kasl postgres postgres", "kasl nobody " + operator));
        expectLines(work.resolve(out + "/quadlet/" + SITE + "-db.container"),
                "Volume=" + work.resolve("site/" + SITE) + "/rendered/db:/etc/kasl-db:ro");
    }

    private void expectRules(String out, String name, List<String> expected) {
        List<String> actual = c.lines(work.resolve(out + "/db/" + name))
                .stream()
                .map(line -> line.strip()
                        .replaceAll("\\s+", " "))
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .toList();
        if (!actual.equals(expected)) {
            c.fail(out + "/db/" + name + ": 접속 허용표가 기대와 다릅니다: " + actual);
        }
    }

    private void expectAbsent(BoxPath quadlet, String... names) {
        for (String name : names) {
            if (c.exists(quadlet.resolve(name))) {
                c.fail(quadlet.relativeTo(work) + ": 만들지 않아야 할 유닛이 있습니다: " + name);
            }
        }
    }

    private void expectLines(BoxPath unit, String... lines) {
        for (String line : lines) {
            if (c.countLine(unit, line) != 1) {
                c.fail(unit.name() + "에 줄이 한 번 있어야 합니다: " + line);
            }
        }
    }

    /** ① 견본 사이트의 site.conf를 만든다. */
    private void fillSiteConf() {
        c.step("① 견본 사이트의 site.conf를 만듭니다 (새 사이트 생성기)");
        // 사이트를 만드는 것과 같은 생성 코드(kasl-new-site의 SiteGenerator)로 작업 폴더에 템플릿 원본 전체를 채운다. 생성기가 deploy/site.conf를
        // 만든다. 남은 {{ 자리가 있으면 실패한다. 결과는 사이트의 ./kasl ops check site-conf와 같은 코드로 본다.
        // 생성기(Java)는 이 PC의 폴더에 만들고, 서버 파일(deploy/)만 컨테이너의 작업 폴더에 넣는다
        Path rendered = c.hostWork()
                .resolve("rendered");
        Checker.delete(rendered);
        BoxPath deploy = work.resolve("site/" + SITE + "/deploy");
        try {
            List<SiteFile> files = RepoSiteTemplate.generate(c.root(), rendered,
                    RepoSiteTemplate.withSampleChoices(Map.of("site_code", SITE, "site_domain", SITE + ".example.org",
                            "legal_organization_type", "nonprofit", "legal_processor_name", "재단법인 견본")),
                    "0.0.0-check", null);
            c.say("템플릿 원본으로 사이트를 만들었습니다(파일 " + files.size() + "개)");
            // 선택 모듈 목록 파일(사이트의 실행 스크립트가 빌드로 만든다): 템플릿은 선택 모듈이 없다
            Checker.writeLocal(rendered.resolve(InfraCommand.MODULES_FILE), "\n");
            int code = InfraCommand.check(rendered, new PrintStream(OutputStream.nullOutputStream(), true,
                    StandardCharsets.UTF_8));
            if (code != 0) {
                c.fail("생성기가 만든 site.conf를 ops check site-conf가 받지 않습니다");
            }
            c.upload(rendered.resolve("deploy"), deploy);
        } catch (IOException | RuntimeException e) {
            c.say(String.valueOf(e.getMessage()));
            c.fail("새 사이트 생성기 (deploy/site.conf를 만들지 못했습니다)");
            c.mkdirs(deploy);
        }
        Checker.delete(rendered);
        Pattern placeholder = Pattern.compile("\\{\\{");
        boolean left = false;
        List<String> lines = c.lines(siteConf);
        for (int i = 0; i < lines.size(); i++) {
            if (placeholder.matcher(lines.get(i))
                    .find()) {
                c.say((i + 1) + ":" + lines.get(i));
                left = true;
            }
        }
        if (left) {
            c.fail("site.conf에 채우지 못한 자리가 남았습니다");
        }
        for (String expected : List.of("SITE=" + SITE, "SITE_DOMAIN=" + SITE + ".example.org",
                "MEDIA_DOMAIN=media." + SITE + ".example.org", "DEPLOY_STRATEGY=single",
                "BACKUP_STRATEGY=daily", "MODULES=", "UPLOAD_MAX_MIB=" + SiteConf.UPLOAD_MAX_MIB_DEFAULT,
                "ACCESS_LOG_KEEP_DAYS=" + SiteConf.ACCESS_LOG_LEGAL_DAYS)) {
            if (!c.hasLine(siteConf, expected)) {
                c.fail("site.conf에 줄이 없습니다: " + expected);
            }
        }
        if (c.lines(siteConf)
                .stream()
                .anyMatch(line -> line.startsWith("SERVER_SIZE="))) {
            c.fail("site.conf에 SERVER_SIZE가 있습니다(서버 규모는 서버의 setup.conf에 둡니다)");
        }
        c.copy(c.src("infra/server/deploy/server.conf.example"), work.resolve("site/" + SITE + "/server.conf"));
        // 서버 규모는 server-setup이 남긴 서버의 기록(/etc/kasl/setup.conf)에서 읽는다
        c.write(setupConf, "SITE=" + SITE + "\nSIZE=standard\n");
    }

    private List<String> kaslRender(String out, String... extra) {
        List<String> command = new ArrayList<>(
                List.of(c.src("infra/server/tools/kasl-render").toString(), SITE, "--out",
                        work.resolve(out)
                                .toString()));
        command.addAll(List.of(extra));
        command.addAll(List.of("--image-app", IMAGE_APP));
        return command;
    }

    /** ② kasl-render (standard, 비상용 유닛 포함). */
    private void render() {
        c.step("② kasl-render (standard, 비상용 유닛 포함)");
        c.export("KASL_CONF_ROOT", work.resolve("site")
                .toString());
        c.export("KASL_SRV_ROOT", work.resolve("srv")
                .toString());
        c.export("KASL_RENDER_HOME", "/opt/kasl");
        c.export("KASL_SETUP_CONF", setupConf.toString());
        if (!c.runShown(c.proc(kaslRender("out", "--emergency")))) {
            c.fail("kasl-render");
        }
        c.setConfValue(setupConf, "SIZE", "large");
        if (!renderQuietOut("out-large")) {
            c.fail("kasl-render (large)");
        }
        c.setConfValue(setupConf, "SIZE", "standard");
    }

    /** kasl-render로 채운다. 표준 출력은 버리고 오류는 화면에 낸다. */
    private boolean renderQuietOut(String out) {
        ProcResult result = c.proc(kaslRender(out))
                .stdout(Sink.discard())
                .stderr(Sink.capture())
                .run();
        if (!result.stderr()
                .isEmpty()) {
            c.context()
                    .err()
                    .print(result.stderr());
        }
        return result.ok();
    }

    private boolean renderSilently(String out) {
        return c.runQuiet(c.proc(kaslRender(out)));
    }

    private BoxPath unit(String out) {
        return work.resolve(out + "/" + APP_UNIT);
    }

    private static final Set<String> APP_UNIT_NAMES = Set.of(SITE + "-app.container", SITE + "-app-blue.container",
            SITE + "-app-green.container");

    /** 앱이 아닌 Quadlet 유닛에 정규식에 맞는 줄이 있는가. */
    private boolean otherUnitsMention(String out, String regex) {
        return otherUnitsMention(c, work.resolve(out + "/quadlet"), regex);
    }

    /** 무중단 배포이면 색 유닛 둘이 모두 앱이다. */
    static boolean otherUnitsMention(Checker c, BoxPath quadlet, String regex) {
        for (BoxPath path : c.list(quadlet)) {
            if (!APP_UNIT_NAMES.contains(path.name()) && c.isFile(path) && c.grep(path, regex)) {
                return true;
            }
        }
        return false;
    }

    static String secretLine(String name) {
        return "Secret=" + SITE + "." + name + ",type=mount,target=/run/kasl/secrets/" + name
                + ",uid=10001,gid=10001,mode=0400";
    }

    /** ②-8 예전 마스터 키. site.conf에 적은 라벨마다 앱 유닛에만 Secret= 줄이 하나씩 들어간다. */
    private void previousMasterKeys() {
        c.step("②-8 예전 마스터 키 (PREVIOUS_MASTER_KEYS)");
        String prefix = "kasl.security.previous-master-keys.";
        if (c.countLine(unit("out"), secretLine("kasl.security.master-key")) != 1
                || c.grep(unit("out"), "previous-master-keys")) {
            c.fail("예전 키를 적지 않은 사이트의 앱 유닛에 마스터 키의 Secret= 줄이 하나가 아니거나 예전 키의 줄이 있습니다");
        }
        c.setConfValue(siteConf, "PREVIOUS_MASTER_KEYS", "20261224 b");
        if (!renderQuietOut("out-master")) {
            c.fail("kasl-render (PREVIOUS_MASTER_KEYS=20261224 b)");
        }
        if (c.countLine(unit("out-master"), secretLine(prefix + "20261224")) == 1
                && c.countLine(unit("out-master"), secretLine(prefix + "b")) == 1
                && !otherUnitsMention("out-master", "kasl\\.security\\.")) {
            c.say("PREVIOUS_MASTER_KEYS=20261224 b: 앱 유닛에만 두 예전 키의 Secret= 줄이 있습니다");
        } else {
            c.fail("예전 마스터 키의 Secret= 줄이 라벨마다 하나씩이 아니거나 앱이 아닌 유닛에 있습니다");
        }
        c.setConfValue(siteConf, "PREVIOUS_MASTER_KEYS", "2026-12");
        expectRejected("쓸 수 없는 예전 키 라벨");
        c.setConfValue(siteConf, "PREVIOUS_MASTER_KEYS", "a a");
        expectRejected("겹치는 예전 키 라벨");
        c.setConfValue(siteConf, "PREVIOUS_MASTER_KEYS", "");
    }

    /**
     * ②-8-1 공개 API의 서버 호출자와 ②-8-2 외부 서버를 확인하는 비밀 값. site.conf에 적은 이름마다 앱 유닛에만 Secret= 줄이 하나씩, 교체 중인 이름은 이전 값의 줄도 들어간다.
     * 서버(common.sh)와 운영자 PC({@link ApiCallerNames}, {@link InboundCallerNames})가 같은 값에 같은 판정과 문구를 낸다.
     */
    private void callers(String key, String prefix, BiFunction<String, String, @Nullable String> problem) {
        String rotatingKey = key + "_ROTATING";
        String out = "out-" + key;
        String pattern = prefix.replace(".", "\\.");
        if (c.grep(unit("out"), pattern)) {
            c.fail(key + "에 이름을 적지 않은 사이트의 앱 유닛에 호출자의 Secret= 줄이 있습니다");
        }
        long before = c.count(unit("out"), "^Secret=");
        c.setConfValue(siteConf, key, "partner second");
        c.setConfValue(siteConf, rotatingKey, "partner");
        if (!renderQuietOut(out)) {
            c.fail("kasl-render (" + key + ")");
        }
        BoxPath app = unit(out);
        if (c.countLine(app, secretLine(prefix + "partner.secret")) == 1
                && c.countLine(app, secretLine(prefix + "partner.previous-secret")) == 1
                && c.countLine(app, secretLine(prefix + "second.secret")) == 1
                && c.count(app, "^Secret=") == before + 3
                && !otherUnitsMention(out, pattern)) {
            c.say(key + ": 이름마다 앱 유닛에만 Secret= 줄이 있고, 교체 중인 이름만 이전 값의 줄이 있습니다");
        } else {
            c.fail(key + "의 Secret= 줄이 이름마다 앱 유닛에만 하나씩 있지 않습니다");
        }
        c.setConfValue(siteConf, key, "second");
        expectRejected(key + "에 없는 이름의 교체");
        c.setConfValue(siteConf, key, "");
        c.setConfValue(siteConf, rotatingKey, "");
        String longName = "a".repeat(30);
        List<List<String>> values = List.of(List.of("", ""), List.of(" a  b2 ", " b2 "), List.of("a", "a"),
                List.of("a b", "c"), List.of("a a", ""), List.of("a", "a a"), List.of("A", ""), List.of("a-b", ""),
                List.of("a.b", ""), List.of("a,b", ""), List.of("a\tb", ""), List.of("a\nSecret=x", ""),
                List.of("a", "*"), List.of("키", ""), List.of(longName, longName), List.of(longName + "a", ""),
                List.of("", "a"));
        int different = 0;
        for (List<String> value : values) {
            ProcResult result = c
                    .proc("bash", "-c", "source \"$1\"; kasl_api_callers_problem \"$2\" \"$3\" \"$4\"", "api-callers",
                            c.src("infra/server/lib/common.sh")
                                    .toString(),
                            value.get(0), value.get(1), key)
                    .capture()
                    .run();
            String java = problem.apply(value.get(0), value.get(1));
            String server = result.out()
                    .strip();
            if (result.ok() != (java == null) || !server.equals(java == null ? "" : java)) {
                different++;
                c.fail(key + "의 판정이 서버(common.sh: " + server + ")와 운영자 PC(" + java + ")에서 다릅니다");
            }
        }
        if (different == 0) {
            c.say(key + ": 서버와 운영자 PC의 판정과 문구가 같습니다(값 " + values.size() + "개)");
        }
    }

    /**
     * ②-9 사이트 기능의 비밀 값. site.conf의 SITE_SECRETS에 적은 이름마다 앱 유닛에만 Secret= 줄이 하나씩 들어간다. 틀린 형식, 겹치는 이름, KASL·Spring Boot·서버
     * 작업이 쓰는 이름은 거부하고, 서버(common.sh)와 운영자 PC({@link SiteSecrets})가 같은 값에 같은 판정과 문구를 낸다.
     */
    private void siteSecrets() {
        c.step("②-9 사이트 기능의 비밀 값 (SITE_SECRETS)");
        long before = c.count(unit("out"), "^Secret=");
        c.setConfValue(siteConf, SiteSecrets.KEY, "site.sms.api-key  pay2.secret-key");
        if (!renderQuietOut("out-site-secrets")) {
            c.fail("kasl-render (SITE_SECRETS)");
        }
        BoxPath app = unit("out-site-secrets");
        if (c.countLine(app, secretLine("site.sms.api-key")) == 1
                && c.countLine(app, secretLine("pay2.secret-key")) == 1
                && c.count(app, "^Secret=") == before + 2
                && !otherUnitsMention("out-site-secrets", "site\\.sms\\.|pay2\\.")) {
            c.say("SITE_SECRETS: 적은 이름마다 앱 유닛에만 Secret= 줄이 하나씩 있습니다(스키마 변경·백업 등 다른 유닛에는 없음)");
        } else {
            c.fail("SITE_SECRETS의 Secret= 줄이 이름마다 앱 유닛에만 하나씩 있지 않습니다");
        }
        for (String bad : List.of("backup.restic-password", "site.sms.api-key,type=env",
                "site.sms.api-key site.sms.api-key")) {
            c.setConfValue(siteConf, SiteSecrets.KEY, bad);
            expectRejected("SITE_SECRETS=" + bad);
            expectOnlyError("site.conf의 " + SiteSecrets.problem(bad));
        }
        c.setConfValue(siteConf, SiteSecrets.KEY, "");

        String longName = "site." + "a".repeat(SiteSecrets.MAX_LENGTH - 5);
        List<String> values = new ArrayList<>(List.of("", "  ", "site.sms.api-key", " site.a  b2.c ", "a.b",
                "site.a site.a",
                "site", "site.", ".site", "site..a", "-site.a", "site-.a", "site.-a", "site.a-", "2site.a", "Site.a",
                "site.a_b", "site.a,site.b", "site.a=b", "site.a\tsite.b", "site.a\nSecret=x", "site.a\r", "site.%n",
                "*",
                "site.*", "site.$HOME", "site.@SITE@", "site.키", "site.é", "../site.a", "site.a/b", "my-site.a",
                "kasl.migrate.password", "k-asl.migrate.password", "s-pring.datasource.url", "dbx.a", longName,
                longName + "a", String.join(" ", names(SiteSecrets.MAX)),
                String.join(" ", names(SiteSecrets.MAX + 1))));
        for (String first : SiteSecrets.RESERVED) {
            values.add(first + ".a");
        }
        int different = 0;
        for (String value : values) {
            ProcResult result = c.proc("bash", "-c", "source \"$1\"; kasl_site_secrets_problem \"$2\"", "site-secrets",
                    c.src("infra/server/lib/common.sh")
                            .toString(),
                    value)
                    .capture()
                    .run();
            String java = SiteSecrets.problem(value);
            String server = result.out()
                    .strip();
            if (result.ok() != (java == null) || !server.equals(java == null ? "" : java)) {
                different++;
                c.fail("SITE_SECRETS의 판정이 서버(common.sh: " + server + ")와 운영자 PC(SiteSecrets: " + java + ")에서 다릅니다");
            }
        }
        if (different == 0) {
            c.say("SITE_SECRETS: 서버와 운영자 PC의 판정과 문구가 같습니다(값 " + values.size() + "개)");
        }
    }

    private static List<String> names(int count) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            names.add("site.n" + i);
        }
        return names;
    }

    /** ②-2 선택 모듈의 비밀 값. */
    private void moduleSecrets() {
        c.step("②-2 선택 모듈의 비밀 값");
        // 모듈을 켜지 않은 사이트: 선택 모듈의 secret을 요구하지 않는다
        if (c.grep(unit("out"), "kasl\\.member\\.")) {
            c.fail("모듈을 켜지 않았는데 앱 유닛에 회원 모듈의 Secret= 줄이 있습니다");
        } else {
            c.say("MODULES 없음: 앱 유닛에 선택 모듈의 secret 없음 (Secret= " + c.count(unit("out"), "^Secret=")
                    + "줄)");
        }
        // 회원 모듈을 켠 사이트: 페퍼가 들어간다. 예전 페퍼의 라벨을 적으면 그 secret도 들어간다
        c.setConfValue(siteConf, "MODULES", "board member");
        c.setConfValue(siteConf, "MEMBER_PREVIOUS_PEPPERS", "20261224");
        if (!renderQuietOut("out-member")) {
            c.fail("kasl-render (MODULES=board member)");
        }
        for (String name : List.of("kasl.member.password-pepper", "kasl.member.previous-peppers.20261224")) {
            if (c.countLine(unit("out-member"), secretLine(name)) == 1) {
                c.say("MODULES=board member: " + name);
            } else {
                c.fail("회원 모듈을 켰는데 앱 유닛에 Secret= 줄이 없습니다(또는 여러 번 있습니다): " + name);
            }
        }
        // 회원 모듈의 secret은 앱에만 준다(스키마 변경·백업 컨테이너에는 없다)
        if (otherUnitsMention("out-member", "kasl\\.member\\.")) {
            c.fail("앱이 아닌 유닛에 회원 모듈의 secret이 있습니다");
        }
        c.setConfValue(siteConf, "MEMBER_PREVIOUS_PEPPERS", "2026-12-24");
        expectRejected("모양이 틀린 예전 페퍼의 라벨");
        // 까닭이 되는 오류 하나만 나온다: 뒤에 "알 수 없는 모듈"이 덧붙으면 운영자가 엉뚱한 곳을 고친다
        expectOnlyError("MEMBER_PREVIOUS_PEPPERS에는 예전 키의 라벨");
        c.setConfValue(siteConf, "MEMBER_PREVIOUS_PEPPERS", "a a");
        expectRejected("겹친 예전 페퍼의 라벨");
        c.setConfValue(siteConf, "MEMBER_PREVIOUS_PEPPERS", "");
        // 본인인증 업체를 연동한 사이트만 그 키가 들어간다. 연동하지 않은 회원 사이트에 요구하면 kasl-secret list가 늘 "없음"이 된다
        String identity = secretLine("kasl.member.identity.di-hmac-key");
        boolean withoutIdentity = c.countLine(unit("out-member"), identity) == 0;
        c.setConfValue(siteConf, "MEMBER_IDENTITY", "yes");
        if (!renderQuietOut("out-identity")) {
            c.fail("kasl-render (MEMBER_IDENTITY=yes)");
        }
        if (withoutIdentity && c.countLine(unit("out-identity"), identity) == 1
                && !otherUnitsMention("out-identity", "kasl\\.member\\.")) {
            c.say("MEMBER_IDENTITY=yes: kasl.member.identity.di-hmac-key (비우면 없음)");
        } else {
            c.fail("본인인증 키의 Secret= 줄이 MEMBER_IDENTITY=yes인 사이트의 앱 유닛에만 하나 있지 않습니다");
        }
        c.setConfValue(siteConf, "MEMBER_IDENTITY", "true");
        expectRejected("모르는 MEMBER_IDENTITY 값");
        c.setConfValue(siteConf, "MEMBER_IDENTITY", "");
        // AI 모듈을 켠 사이트: 공급자를 적으면 그 공급자의 관리자 키가 들어가고, AI_KEYS의 키가 더해진다. 공급자를 비우면(AI가 꺼진
        // 사이트) 들어가지 않는다
        c.setConfValue(siteConf, "MODULES", "ai");
        c.setConfValue(siteConf, "MEMBER_PREVIOUS_PEPPERS", "");
        if (!renderQuietOut("out-ai")) {
            c.fail("kasl-render (MODULES=ai, 공급자 없음)");
        }
        if (c.grep(unit("out-ai"), "kasl\\.ai\\.")) {
            c.fail("AI_PROVIDER를 비웠는데 앱 유닛에 AI 모듈의 Secret= 줄이 있습니다");
        } else {
            c.say("MODULES=ai, AI_PROVIDER 없음: 앱 유닛에 AI 모듈의 secret 없음");
        }
        c.setConfValue(siteConf, "AI_PROVIDER", "anthropic");
        if (!renderQuietOut("out-ai")) {
            c.fail("kasl-render (MODULES=ai AI_PROVIDER=anthropic)");
        }
        String admin = secretLine("kasl.ai.anthropic.api-key.admin");
        if (c.countLine(unit("out-ai"), admin) == 1 && c.count(unit("out-ai"), "kasl\\.ai\\.") == 1) {
            c.say("MODULES=ai AI_PROVIDER=anthropic: kasl.ai.anthropic.api-key.admin");
        } else {
            c.fail("AI 모듈을 켰는데 앱 유닛의 Secret= 줄이 관리자 키 하나가 아닙니다");
        }
        if (otherUnitsMention("out-ai", "kasl\\.ai\\.")) {
            c.fail("앱이 아닌 유닛에 AI 모듈의 secret이 있습니다");
        }
        // 방문자 AI를 켠 사이트: AI_KEYS에 visitor를 적으면 방문자 키가 따로 들어간다
        c.setConfValue(siteConf, "AI_KEYS", "visitor");
        if (!renderQuietOut("out-ai")) {
            c.fail("kasl-render (AI_KEYS=visitor)");
        }
        String visitor = secretLine("kasl.ai.anthropic.api-key.visitor");
        if (c.countLine(unit("out-ai"), admin) == 1 && c.countLine(unit("out-ai"), visitor) == 1
                && c.count(unit("out-ai"), "kasl\\.ai\\.") == 2) {
            c.say("MODULES=ai AI_PROVIDER=anthropic AI_KEYS=visitor: 관리자 키와 방문자 키");
        } else {
            c.fail("AI_KEYS=visitor인데 앱 유닛의 Secret= 줄이 관리자 키와 방문자 키가 아닙니다");
        }
        c.setConfValue(siteConf, "AI_KEYS", "visiter");
        expectRejected("모르는 AI 키 이름");
        c.setConfValue(siteConf, "AI_KEYS", "");
        c.setConfValue(siteConf, "AI_PROVIDER", "claude");
        expectRejected("모르는 AI 공급자 이름");
        c.setConfValue(siteConf, "AI_PROVIDER", "");
        // 모르는 모듈 이름은 채우지 않고 실패한다(오타로 secret이 빠진 채 배포되지 않게)
        c.setConfValue(siteConf, "MODULES", "membre");
        expectRejected("모르는 모듈 이름");
        c.setConfValue(siteConf, "MODULES", "");
        c.setConfValue(siteConf, "MEMBER_PREVIOUS_PEPPERS", "");
        // kasl-secret이 쓰는 목록도 kasl-render와 같은 곳(common.sh)에서 나온다
        String member = moduleSecretNames("member", "20261224 b");
        if (member
                .equals("kasl.member.password-pepper kasl.member.previous-peppers.20261224 "
                        + "kasl.member.previous-peppers.b ")) {
            c.say("kasl-secret 목록(회원 모듈): " + member);
        } else {
            c.fail("kasl_module_secrets member: " + member);
        }
        String verified = moduleSecretNames("member", "", "", "", "yes");
        if (verified.equals("kasl.member.password-pepper kasl.member.identity.di-hmac-key ")) {
            c.say("kasl-secret 목록(본인인증을 연동한 회원 모듈): " + verified);
        } else {
            c.fail("kasl_module_secrets member(본인인증): " + verified);
        }
        String ai = moduleSecretNames("ai", "", "openai", "visitor member");
        if (ai.equals("kasl.ai.openai.api-key.admin kasl.ai.openai.api-key.visitor kasl.ai.openai.api-key.member ")) {
            c.say("kasl-secret 목록(AI 모듈): " + ai);
        } else {
            c.fail("kasl_module_secrets ai: " + ai);
        }
        // 주문·결제 모듈은 아는 이름이고 비밀 값이 없다(결제대행 업체의 키는 SITE_SECRETS)
        c.setConfValue(siteConf, "MODULES", "member commerce");
        if (renderQuietOut("out-commerce")) {
            c.say("MODULES=member commerce: 모듈의 비밀 값 없이 만들어짐");
        } else {
            c.fail("kasl-render (MODULES=member commerce)");
        }
        c.setConfValue(siteConf, "MODULES", "");
    }

    /**
     * ②-5 앞단의 업로드 한도. site.conf의 UPLOAD_MAX_MIB가 두 Caddyfile의 {@code @upload} {@code max_size}로 들어가고, 줄이 없으면 기본 27이며,
     * 정수 1~100 밖은 거부한다. 운영자 PC의 ops check site-conf(kasl-infra-tools의 SiteConf)와 서버의 common.sh가 같은 기본값·상한을 쓰는지,
     * SiteConf가 아는 앱의 요청 한도 기본값이 코어의 것과 같은지도 본다.
     */
    private void uploadLimit() {
        c.step("②-5 앞단의 업로드 한도 (UPLOAD_MAX_MIB)");
        String base = c.read(siteConf);
        c.setConfValue(siteConf, "UPLOAD_MAX_MIB", "50");
        if (!renderQuietOut("out-upload")) {
            c.fail("kasl-render (UPLOAD_MAX_MIB=50)");
        }
        expectUploadLimit("out-upload", "50MiB");
        // UPLOAD_MAX_MIB 줄이 없으면 기본값이다
        c.write(siteConf, base.replaceAll("(?m)^UPLOAD_MAX_MIB=.*\n", ""));
        if (!renderQuietOut("out-upload")) {
            c.fail("kasl-render (UPLOAD_MAX_MIB 없음)");
        }
        expectUploadLimit("out-upload", SiteConf.UPLOAD_MAX_MIB_DEFAULT + "MiB");
        c.write(siteConf, base);
        for (String bad : List.of("abc", "0", "101", "027", "27MiB", "-1")) {
            c.setConfValue(siteConf, "UPLOAD_MAX_MIB", bad);
            expectRejected("UPLOAD_MAX_MIB=" + bad);
        }
        c.write(siteConf, base);
        Path common = c.root()
                .resolve("infra/server/lib/common.sh");
        if (!Checker.hasLine(common, "KASL_UPLOAD_MAX_MIB_DEFAULT=" + SiteConf.UPLOAD_MAX_MIB_DEFAULT)
                || !Checker.hasLine(common, "KASL_UPLOAD_MAX_MIB_LIMIT=" + SiteConf.UPLOAD_MAX_MIB_LIMIT)) {
            c.fail("common.sh의 업로드 한도 기본값·상한이 ops check site-conf(SiteConf)와 다릅니다");
        }
        Path defaults = c.root()
                .resolve(
                        "backend/kasl-core/src/main/java/dev/isaacwell/kasl/autoconfigure/internal/KaslDefaultsEnvironmentPostProcessor.java");
        if (!Checker.contains(defaults, "Map.entry(\"" + SiteConf.APP_MAX_REQUEST_SIZE_KEY + "\", \""
                + SiteConf.APP_MAX_REQUEST_SIZE_DEFAULT + "\")")) {
            c.fail("ops check site-conf가 아는 앱의 요청 한도 기본값(" + SiteConf.APP_MAX_REQUEST_SIZE_DEFAULT
                    + ")이 코어의 기본값과 다릅니다");
        }
        c.say("UPLOAD_MAX_MIB: 두 Caddyfile의 @upload max_size로 들어감, 없으면 " + SiteConf.UPLOAD_MAX_MIB_DEFAULT
                + ", 1~" + SiteConf.UPLOAD_MAX_MIB_LIMIT + " 밖은 거부. ops check site-conf·common.sh·코어의 기본값이 같습니다");
    }

    /** 앱에 주는 "지운 데이터가 백업에 남는 날수"의 환경 변수: 앱의 kasl.legal.backup-retention-days와 다르면 앱이 시작하지 않는다. */
    static final String DEPLOYED_BACKUP_ENV = "Environment=KASL_LEGAL_DEPLOYEDBACKUPKEEPDAYS=";

    /** 앱에 주는 "다시 적용 기록을 두는 날수"의 환경 변수: DB를 되돌릴 수 있는 기간보다 짧으면 지운 개인정보가 되살아난다. */
    static final String REPLAY_KEEP_ENV = "Environment=KASL_REPLAY_KEEPDAYS=";

    /**
     * 외부 PostgreSQL의 백업 날수. 앱 유닛은 DBA의 날수와 파일 백업의 날수 가운데 큰 값을 받고, 파일 백업도 운영 주체가 맡으면(그 날수를 모르므로) 받지 않는다. 컨테이너 DB의 앱 유닛에는
     * 없다. 외부 DB인데 값이 없거나 범위 밖이면 거부한다. {@code site.conf}가 외부 DB이고 {@code DB_BACKUP_KEEP_DAYS} 줄이 있을 때 부른다.
     */
    private void externalDbBackupDays() {
        String base = c.read(siteConf);
        c.setConfValue(siteConf, "DB_BACKUP_KEEP_DAYS", "90");
        if (!renderQuietOut("out-unknown")) {
            c.fail("kasl-render (DB_BACKUP_KEEP_DAYS=90)");
        }
        expectLines(work.resolve("out-unknown/" + APP_UNIT), DEPLOYED_BACKUP_ENV + "90", REPLAY_KEEP_ENV + "90");
        c.setConfValue(siteConf, "BACKUP", "external");
        if (!renderQuietOut("out-unknown")) {
            c.fail("kasl-render (DB_MODE=external BACKUP=external)");
        }
        // 파일 백업을 운영 주체가 맡아도 DB를 되돌릴 수 있는 기간은 DBA의 날수다
        expectLines(work.resolve("out-unknown/" + APP_UNIT), REPLAY_KEEP_ENV + "90");
        if (c.grep(work.resolve("out/" + APP_UNIT), "^" + REPLAY_KEEP_ENV)) {
            c.fail("컨테이너 DB인데 앱 유닛에 다시 적용 기록의 날수가 있습니다(앱의 기본값을 씁니다)");
        }
        for (String out : List.of("out-unknown", "out")) {
            if (c.grep(work.resolve(out + "/" + APP_UNIT), "^" + DEPLOYED_BACKUP_ENV)) {
                c.fail(out + ": 이 서버가 백업 날수를 모르거나 외부 DB가 아닌데 앱 유닛에 백업 날수가 있습니다");
            }
        }
        c.write(siteConf, base.replaceAll("(?m)^DB_BACKUP_KEEP_DAYS=.*\n", ""));
        expectRejected("외부 DB에 DB_BACKUP_KEEP_DAYS 없음");
        for (String bad : List.of("abc", "3651", "030", "-1")) {
            c.write(siteConf, base);
            c.setConfValue(siteConf, "DB_BACKUP_KEEP_DAYS", bad);
            expectRejected("DB_BACKUP_KEEP_DAYS=" + bad);
        }
        c.write(siteConf, base);
        Path common = c.root()
                .resolve("infra/server/lib/common.sh");
        Path compliance = c.root()
                .resolve("backend/kasl-core/src/main/java/dev/isaacwell/kasl/compliance/ComplianceDefaults.java");
        if (!Checker.hasLine(common, "KASL_FILE_BACKUP_DAYS=" + SiteConf.FILE_BACKUP_DAYS)
                || !Checker.hasLine(common, "KASL_BACKUP_MAX_DAYS=" + SiteConf.BACKUP_MAX_DAYS)
                || !Checker.contains(compliance, "BACKUP_RETENTION_MAX_DAYS = " + SiteConf.FILE_BACKUP_DAYS + ";")) {
            c.fail("파일 백업의 날수나 상한이 common.sh·ops check site-conf(SiteConf)·앱(ComplianceDefaults)에서 다릅니다");
        }
        c.say("외부 DB의 백업 날수: DBA의 날수와 " + SiteConf.FILE_BACKUP_DAYS + "일 가운데 큰 값이 앱에 들어감(처리방침 대조, 다시 적용 기록), 없거나 0~"
                + SiteConf.BACKUP_MAX_DAYS + " 밖은 거부");
    }

    /** Caddy가 남기는 로그 파일 수의 하한: 기간보다 파일 수가 먼저 닿지 않게 크게 둔다. */
    static final int ACCESS_LOG_KEEP_FILES_MIN = 10_000;

    /** 앱에 주는 "서버가 지우는 날수"의 환경 변수: 앱의 kasl.legal.access-log-keep-days와 다르면 앱이 시작하지 않는다. */
    static final String DEPLOYED_ACCESS_LOG_ENV = "Environment=KASL_LEGAL_DEPLOYEDACCESSLOGKEEPDAYS=";

    /**
     * ②-6 방문자 접속 로그의 보관 기간. 날수는 사이트마다 site.conf의 {@code ACCESS_LOG_KEEP_DAYS} 한 곳에 있다.
     * <ul>
     * <li>두 Caddyfile의 {@code roll_keep_for}가 그 날수(시간)이고 앱 유닛이 같은 날수를 받는다(앱의 값과 다르면 앱이 시작하지 않는다). 파일
     * 수({@code roll_keep})가 기간보다 먼저 닿지 않는다.
     * <li>줄이 없거나 1~3650 밖이면 거부한다.
     * <li>내보내기와 server-check가 site.conf의 값을 쓴다(날수를 따로 적지 않는다).
     * <li>common.sh의 법정 하한·상한이 ops check site-conf(SiteConf)와 같다.
     * </ul>
     */
    private void accessLogRetention() {
        c.step("②-6 방문자 접속 로그의 보관 기간");
        Path server = c.root()
                .resolve("infra/server");
        int days = SiteConf.ACCESS_LOG_LEGAL_DAYS;
        expectAccessLogDays("out", days);
        String base = c.read(siteConf);
        c.setConfValue(siteConf, "ACCESS_LOG_KEEP_DAYS", "60");
        if (!renderQuietOut("out-access-log")) {
            c.fail("kasl-render (ACCESS_LOG_KEEP_DAYS=60)");
        }
        expectAccessLogDays("out-access-log", 60);
        // 기본값이 없다: 처리방침에 적힌 날수와 같은 값을 생성기가 적는다
        c.write(siteConf, base.replaceAll("(?m)^ACCESS_LOG_KEEP_DAYS=.*\n", ""));
        expectRejected("ACCESS_LOG_KEEP_DAYS 없음");
        c.write(siteConf, base);
        for (String bad : List.of("abc", "0", "3651", "093", "60d", "-1")) {
            c.setConfValue(siteConf, "ACCESS_LOG_KEEP_DAYS", bad);
            expectRejected("ACCESS_LOG_KEEP_DAYS=" + bad);
        }
        c.write(siteConf, base);
        Path common = server.resolve("lib/common.sh");
        if (!Checker.hasLine(common, "KASL_ACCESS_LOG_LEGAL_DAYS=" + SiteConf.ACCESS_LOG_LEGAL_DAYS)
                || !Checker.hasLine(common, "KASL_ACCESS_LOG_MAX_DAYS=" + SiteConf.ACCESS_LOG_MAX_DAYS)) {
            c.fail("common.sh의 접속 로그 법정 하한·상한이 ops check site-conf(SiteConf)와 다릅니다");
        }
        if (!Checker.contains(server.resolve("host/kasl-access-record-export"), "kasl_site_access_log_days")
                || !Checker.contains(server.resolve("server/server-check"), "db[ACCESS_LOG_KEEP_DAYS]")) {
            c.fail("내보내기나 server-check가 site.conf의 ACCESS_LOG_KEEP_DAYS를 쓰지 않습니다");
        }
        for (String script : List.of("host/kasl-access-record-export", "server/server-check")) {
            if (Checker.grep(server.resolve(script), "-mtime \\+?[0-9]")) {
                c.fail(script + ": 보관 날수를 site.conf의 값으로 쓰지 않고 따로 적었습니다");
            }
        }
        c.say("방문자 접속 로그: site.conf의 날수(기본 견본 " + days + "일, roll_keep_for " + days * 24
                + "h)가 두 Caddyfile과 앱에 들어감, 없거나 1~" + SiteConf.ACCESS_LOG_MAX_DAYS
                + " 밖은 거부, 내보내기·server-check가 같은 값을 씀");
    }

    private void expectAccessLogDays(String out, int days) {
        for (String name : List.of("Caddyfile", "Caddyfile.emergency")) {
            BoxPath file = work.resolve(out + "/caddy/" + name);
            if (c.count(file, "^\\s*roll_keep_for " + days * 24 + "h$") != 1
                    || c.count(file, "^\\s*roll_keep_for ") != 1) {
                c.fail(out + "/caddy/" + name + ": roll_keep_for가 " + days * 24 + "h(" + days + "일)가 아닙니다");
            }
            if (c.count(file, "^\\s*roll_size [0-9]+MiB$") != 1) {
                c.fail(out + "/caddy/" + name + ": roll_size를 적지 않았습니다");
            }
            List<String> keep = c.matching(file, "^\\s*roll_keep [0-9]+$");
            if (keep.size() != 1 || Integer.parseInt(keep.getFirst()
                    .strip()
                    .substring("roll_keep ".length())) < ACCESS_LOG_KEEP_FILES_MIN) {
                c.fail(out + "/caddy/" + name + ": roll_keep(파일 수)이 기간보다 먼저 닿을 수 있습니다(" + ACCESS_LOG_KEEP_FILES_MIN
                        + " 이상이어야 합니다)");
            }
        }
        if (!c.hasLine(work.resolve(out + "/quadlet/" + SITE + "-app.container"),
                DEPLOYED_ACCESS_LOG_ENV + days)) {
            c.fail(out + ": 앱 유닛에 서버가 지우는 날수(" + DEPLOYED_ACCESS_LOG_ENV + days + ")가 없습니다");
        }
    }

    private void expectUploadLimit(String out, String expected) {
        for (String name : List.of("Caddyfile", "Caddyfile.emergency")) {
            BoxPath file = work.resolve(out + "/caddy/" + name);
            if (c.count(file, "^\\s*max_size " + Pattern.quote(expected) + "$") != 1) {
                c.fail(out + "/caddy/" + name + ": @upload의 max_size가 " + expected + "가 아닙니다");
            }
        }
    }

    private void expectRejected(String what) {
        if (renderSilently("out-unknown")) {
            c.fail(what + "인데 kasl-render가 성공했습니다");
        } else {
            c.say(what + ": kasl-render가 거부함");
        }
    }

    /** kasl-render가 실패하면서 까닭이 되는 오류 하나만 낸다. */
    private void expectOnlyError(String expected) {
        ProcResult result = c.proc(kaslRender("out-unknown"))
                .stdout(Sink.discard())
                .stderr(Sink.capture())
                .run();
        List<String> errors = Texts.lines(result.stderr())
                .stream()
                .filter(line -> line.startsWith("오류:"))
                .toList();
        if (!result.ok() && errors.size() == 1 && errors.getFirst()
                .contains(expected)) {
            c.say("kasl-render의 오류가 하나뿐임: " + expected);
        } else {
            c.fail("kasl-render의 오류가 \"" + expected + "\" 하나가 아닙니다: " + errors);
        }
    }

    /** common.sh의 {@code kasl_module_secrets}가 내는 비밀 값의 이름들(빈칸으로 이음). */
    private String moduleSecretNames(String... args) {
        List<String> command = new ArrayList<>(
                List.of("bash", "-c", "set -uo pipefail; source \"$1\"; shift; kasl_module_secrets \"$@\"", "_",
                        c.src("infra/server/lib/common.sh").toString()));
        command.addAll(List.of(args));
        ProcResult result = c.proc(command)
                .capture()
                .run();
        if (!result.stderr()
                .isEmpty()) {
            c.context()
                    .err()
                    .print(result.stderr());
        }
        StringBuilder names = new StringBuilder();
        for (String line : Texts.lines(result.stdout())) {
            int bar = line.indexOf('|');
            names.append(bar < 0 ? line : line.substring(0, bar))
                    .append(' ');
        }
        return names.toString();
    }
}
