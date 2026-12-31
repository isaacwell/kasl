package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.repotools.linuxcheck.BoxIo;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Sink;

/**
 * ⑩ 서버 명령을 가짜 podman·rclone 등으로 실제로 돌려 보는 검사. 서비스 사용자로 바꾸는 도구는 {@link ServiceToolChecks}가 본다.
 *
 * <ul>
 * <li>{@code kasl-deploy info}·{@code sbom}, {@code kasl-secret set-batch}, {@code kasl-log-preserve}
 * <li>올리기 스크립트: 다시 적용 기록의 객체 이름, 서버 접속기록은 올라간 것이 확인된 것만 지우는지
 * <li>{@code kasl-cmd}의 {@code --dry-run} 해석과 migrate-repair, regenerate-images의 앱 중지 확인과 원본 주소, 실행 중인 작업을 읽지 못했을 때
 * <li>{@code maint}, {@code kasl-install-site}, {@code restore recover} 실패 뒤 정리
 * </ul>
 */
final class ServerCommandChecks {

    static final Pattern OBJECT_NAME = Pattern
            .compile("^\\./[0-9]{4}-[0-9]{2}-[0-9]{2}/[0-9]{6}-[0-9]{6,}-replay-[0-9]{8}-[A-Za-z0-9_-]+\\.jsonl$");
    private static final Pattern SWALLOWED = Pattern.compile("kasl_status_running[^|]*\\|\\|\\s*true");

    private final Checker c;
    private final Path root;
    private final BoxPath work;
    private final boolean root0;
    private String lastUploadErrors = "";

    ServerCommandChecks(Checker checker) {
        this.c = checker;
        this.root = checker.root();
        this.work = checker.work();
        this.root0 = checker.linux() && "0".equals(checker.linuxProc("id", "-u")
                .capture()
                .run()
                .out());
    }

    void run() {
        c.step("⑩ 다시 적용 기록: 업로드하는 객체 이름, 서버 명령의 인자, 복원 실패 뒤 정리");
        if (c.linux()) {
            replayUpload();
            hostUploadConfirm();
            kaslCmd();
            maint();
            if (!root0) {
                hostWatch();
            }
        }
        swallowedRunning();
        if (c.linux()) {
            installSite();
            restore();
            sbom();
            logPreserve();
            deployInfo();
            secretBatch();
            new ServiceToolChecks(c).run();
        }
    }

    /**
     * 서버 정보. {@code kasl-deploy info}가 서버 도구의 버전, 이 서버의 기록(setup.conf), 지금 이미지, site.conf의 sha256을 이름=값 줄로 낸다. 운영자 PC의
     * 화면에 그대로 찍히므로 이름·값의 형식이 틀린 기록 줄은 내보내지 않는다. 기록이 없으면 {@code SETUP=missing}.
     */
    private void deployInfo() {
        BoxPath dir = work.resolve("deploy-info");
        c.delete(dir);
        BoxPath home = dir.resolve("home");
        BoxPath conf = dir.resolve("conf");
        c.mkdirs(home.resolve("share"), conf.resolve(SITE + "/state"), conf.resolve(SITE + "/deploy"));
        c.write(home.resolve("share/VERSION"), "KASL_VERSION=1.4.0\nCOMMIT=0123abc\n");
        BoxPath setup = dir.resolve("setup.conf");
        c.write(setup,
                "# server-setup이 작성한다\nSITE=" + SITE + "\nNAME=prod\nPRODUCTION=yes\nSIZE=standard\nBAD=a;b\n");
        c.write(conf.resolve(SITE + "/state/release.env"), "IMAGE_APP=localhost/" + SITE + ":1.4.0\n");
        c.write(conf.resolve(SITE + "/deploy/site.conf"), "SITE=" + SITE + "\n");
        int present = deployInfoTool(dir, home, conf, setup);
        String presentOut = c.read(dir.resolve("out"));
        int missing = deployInfoTool(dir, home, conf, dir.resolve("none.conf"));
        String missingOut = c.read(dir.resolve("out"));
        boolean ok = present == 0 && presentOut.contains("KASL_VERSION=1.4.0\nCOMMIT=0123abc\nSETUP=present\n")
                && presentOut.contains("SETUP_NAME=prod\n") && presentOut.contains("SETUP_PRODUCTION=yes\n")
                && presentOut.contains("SETUP_SITE=" + SITE + "\n") && !presentOut.contains("SETUP_BAD")
                && presentOut.contains("CURRENT_IMAGE=localhost/" + SITE + ":1.4.0\n")
                && Pattern.compile("(?m)^SITE_CONF_SHA256=[0-9a-f]{64}$")
                        .matcher(presentOut)
                        .find()
                && missing == 0 && missingOut.contains("SETUP=missing\n") && !missingOut.contains("SETUP_");
        if (ok) {
            c.say("kasl-deploy info: 버전, 이 서버의 기록(모양이 틀린 줄은 빼고), 지금 이미지, site.conf의 sha256을 이름=값 줄로 내고, 기록이 없으면 SETUP=missing");
        } else {
            c.say(presentOut);
            c.say(missingOut);
            c.fail("kasl-deploy info: 종료 코드 " + present + "·" + missing + ", 출력이 기대와 다릅니다");
        }
        c.delete(dir);
    }

    private int deployInfoTool(BoxPath dir, BoxPath home, BoxPath conf, BoxPath setup) {
        return c.proc(List.of(c.src("infra/server/tools/kasl-deploy").toString(), "info", SITE))
                .env("KASL_SERVICE_USER", userName())
                .env("KASL_HOME", home.toString())
                .env("KASL_CONF_ROOT", conf.toString())
                .env("KASL_SETUP_CONF", setup.toString())
                .via(c.io(BoxIo.NONE.bothTo(dir.resolve("out"))))
                .run()
                .exitCode();
    }

    /**
     * 비밀 값 여럿 넣기. {@code kasl-secret set-batch}가 줄마다 {@code 이름 base64값}을 받아 값을 풀어(끝의 줄바꿈은 뗀다) podman secret으로 넣는다. 형식이
     * 틀린 줄·같은 이름·빈 값·풀 수 없는 base64가 하나라도 있으면 아무것도 넣지 않는다. 목록에 없는 이름은 set과 같이 알리고 넣는다. podman은 넣은 이름과 값을 적는 가짜로 바꾼다.
     */
    private void secretBatch() {
        BoxPath dir = work.resolve("secret-batch");
        c.delete(dir);
        BoxPath bin = dir.resolve("bin");
        BoxPath created = dir.resolve("created");
        BoxPath conf = dir.resolve("conf");
        c.mkdirs(bin, created, conf.resolve(SITE + "/deploy"));
        c.writeScript(bin.resolve("logger"), "#!/bin/sh\nexit 0\n");
        c.writeScript(bin.resolve("podman"), """
                #!/bin/sh
                # 가짜 podman: secret create의 이름과 표준 입력을 KASL_TEST_CREATED 폴더에 적는다
                if [ "$1 $2" = "secret create" ]; then cat > "$KASL_TEST_CREATED/$4"; exit 0; fi
                if [ "$1 $2" = "secret exists" ]; then exit 1; fi
                exit 0
                """);
        c.copy(work.resolve("site/" + SITE + "/deploy/site.conf"), conf.resolve(SITE + "/deploy/site.conf"));
        // djEtZGIK = "v1-db\n", djItbWln = "v2-mig"
        int good = secretBatchTool(dir, created,
                "spring.datasource.password djEtZGIK\nkasl.migrate.password djItbWln\n");
        BoxPath db = created.resolve(SITE + ".spring.datasource.password");
        BoxPath migrate = created.resolve(SITE + ".kasl.migrate.password");
        boolean stored = good == 0 && c.isFile(db) && c.read(db)
                .equals("v1-db") && c.isFile(migrate)
                && c.read(migrate)
                        .equals("v2-mig");
        if (stored) {
            c.say("kasl-secret set-batch: 줄마다 이름 base64값을 풀어(끝의 줄바꿈은 떼고) podman secret으로 넣습니다");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("kasl-secret set-batch: 종료 코드 " + good + ", 넣은 값이 보낸 값과 다릅니다");
        }
        List<String> rejected = new ArrayList<>();
        String[][] bad = {{"틀린 이름", "spring.datasource.password djEtZGIK\nNot.Name djEtZGIK\n"},
                {"같은 이름", "kasl.migrate.password djEtZGIK\nkasl.migrate.password djEtZGIK\n"},
                {"형식", "kasl.migrate.password djEtZGIK\nkasl.migrate.password\n"},
                {"빈 값", "kasl.migrate.password Cg==\n"}, {"base64가 아님", "kasl.migrate.password ***\n"},
                {"빈 입력", ""}};
        for (int i = 0; i < bad.length; i++) {
            String[] each = bad[i];
            // 경우마다 새 폴더
            BoxPath createdEach = dir.resolve("created-" + i);
            c.mkdirs(createdEach);
            int code = secretBatchTool(dir, createdEach, each[1]);
            boolean none = c.list(createdEach)
                    .isEmpty();
            if (code != 1 || !none) {
                rejected.add(each[0] + "(종료 코드 " + code + (none ? "" : ", 일부를 넣음") + ")");
            }
        }
        if (rejected.isEmpty()) {
            c.say("kasl-secret set-batch: 틀린 이름·같은 이름·틀린 줄·빈 값·풀 수 없는 값·빈 입력이면 하나도 넣지 않고 1로 끝납니다");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("kasl-secret set-batch가 틀린 입력을 받았거나 일부를 넣었습니다: " + String.join(", ", rejected));
        }
        c.delete(dir);
    }

    private int secretBatchTool(BoxPath dir, BoxPath created, String input) {
        BoxPath stdin = created.parent()
                .resolve(created.name() + ".stdin");
        c.write(stdin, input);
        return c.proc(List.of(c.src("infra/server/tools/kasl-secret").toString(), "set-batch", SITE))
                .env(c.pathWith(dir.resolve("bin")))
                .env("KASL_TEST_CREATED", created.toString())
                .env("KASL_SERVICE_USER", userName())
                .env("KASL_CONF_ROOT", dir.resolve("conf")
                        .toString())
                .via(c.io(BoxIo.NONE.stdinFrom(stdin).bothTo(dir.resolve("out"))))
                .run()
                .exitCode();
    }

    /**
     * 접속 로그 보전. {@code kasl-log-preserve sync}가 앱의 요청 파일대로 기간·IP에 맞는 줄만 {@code log-preserve/access/<번호>/}에 옮겨 적고,
     * 해제·만료된 보전은 지운다. 앱이 모르는 사본(복원으로 보전이 사라짐)은 지우지 않고 따로 두며, 같은 기간·IP로 다시 등록하면 합친다. 틀린 요청 파일이면 아무것도 지우지 않고 실패로 남긴다.
     * {@code extract}는 더 좁은 기간·IP의 줄만 시각 순으로 낸다.
     */
    private void logPreserve() {
        BoxPath dir = work.resolve("log-preserve");
        c.delete(dir);
        BoxPath site = dir.resolve("srv/" + SITE);
        BoxPath logs = site.resolve("logs/access");
        BoxPath requests = site.resolve("log-preserve/requests");
        BoxPath request = requests.resolve("access-log.json");
        BoxPath store = site.resolve("log-preserve/access");
        c.mkdirs(dir.resolve("bin"), dir.resolve("conf"), logs, requests, site.resolve("status"));
        c.writeScript(dir.resolve("bin/logger"), "#!/bin/sh\nexit 0\n");
        // 2026-11-01T00:00:00Z = 1793491200
        c.write(logs.resolve("access-2026-11-02T00-00-00.000.log"), """
                {"ts":1793491100.5,"visitor_ip":"203.0.113.5","request":{"uri":"/before"}}
                {"ts":1793491300.5,"visitor_ip":"203.0.113.5","request":{"uri":"/in"}}
                {"ts":1793491400.5,"visitor_ip":"198.51.100.7","request":{"uri":"/other-ip"}}
                not json
                """);
        c.write(logs.resolve("access.log"), """
                {"ts":1793836800,"visitor_ip":"203.0.113.5","request":{"uri":"/later"}}
                """);
        c.write(request, "{\"version\":1,\"generatedAt\":\"2026-12-05T01:00:00Z\",\"preservations\":["
                + "{\"id\":12,\"from\":\"2026-11-01T00:00:00Z\",\"to\":\"2026-11-03T00:00:00Z\",\"ip\":\"203.0.113.5\","
                + "\"expiresOn\":\"2027-03-05\"},"
                + "{\"id\":13,\"from\":\"2026-11-01T00:00:00Z\",\"to\":\"2026-11-10T00:00:00Z\",\"ip\":null}],"
                + "\"ended\":[]}\n");
        BoxPath rolledCopy12 = store.resolve("12/access-2026-11-02T00-00-00.000.log.jsonl");
        BoxPath currentCopy12 = store.resolve("12/access.log.jsonl");
        BoxPath currentCopy13 = store.resolve("13/access.log.jsonl");
        int synced = logPreserveTool(dir, "sync", SITE);
        boolean copied = synced == 0 && c.isFile(rolledCopy12) && c.read(rolledCopy12)
                .contains("/in")
                && !c.read(rolledCopy12)
                        .contains("/before")
                && !c.read(rolledCopy12)
                        .contains("/other-ip")
                && !c.exists(currentCopy12)
                && c.isFile(currentCopy13) && c.contains(store.resolve("12/SHA256SUMS"),
                        "access-2026-11-02T00-00-00.000.log.jsonl")
                && c.contains(site.resolve("status/log-preserve.json"), "\"result\": \"ok\"");
        if (copied) {
            c.say("kasl-log-preserve sync: 기간(시작 포함, 끝 제외)·IP에 맞는 줄만 log-preserve/access/<번호>/에 옮겨 적고 해시를 둡니다");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("kasl-log-preserve sync: 종료 코드 " + synced + ", 기간·IP에 맞는 줄만 옮겨 적지 않았습니다");
        }

        int extracted = logPreserveTool(dir, "extract", SITE, "13", "--from", "2026-11-01T09:05:00+09:00", "--to",
                "2026-11-30T00:00:00Z", "--reason", "요청서 2026-1");
        String extractOut = c.read(dir.resolve("out"));
        int noReason = logPreserveTool(dir, "extract", SITE, "13", "--from", "2026-11-01T00:00:00Z", "--to",
                "2026-11-30T00:00:00Z");
        int unknown = logPreserveTool(dir, "extract", SITE, "99", "--from", "2026-11-01T00:00:00Z", "--to",
                "2026-11-30T00:00:00Z", "--reason", "x");
        int control = logPreserveTool(dir, "extract", SITE, "13", "--from", "2026-11-01T00:00:00Z", "--to",
                "2026-11-30T00:00:00Z", "--reason", "a\u001b[2Jb");
        if (control == 2 && extracted == 0 && extractOut.contains("/later") && !extractOut.contains("/in\"")
                && !extractOut.contains("/other-ip") && extractOut.contains("줄 수: 1, sha256: ") && noReason == 2
                && unknown == 1) {
            c.say("kasl-log-preserve extract: 보전한 사본에서 더 좁은 기간의 줄만 내고 줄 수·해시를 알립니다. 사유가 없거나 제어 문자가 있으면 2, 없는 보전이면 1");
        } else {
            c.say(extractOut);
            c.fail("kasl-log-preserve extract: 종료 코드 " + extracted + ", 사유 없음 " + noReason + ", 제어 문자 " + control
                    + ", 없는 보전 " + unknown + " (기대 0 2 2 1)");
        }

        c.write(request, "{\"version\":1,\"preservations\":[{\"id\":\"../x\"}]}\n");
        int broken = logPreserveTool(dir, "sync", SITE);
        boolean kept = broken == 1 && c.isFile(rolledCopy12) && c.isFile(currentCopy13)
                && c.contains(site.resolve("status/log-preserve.json"), "\"result\": \"failed\"");
        // 지우지 않고 옆 이름으로 옮긴다
        c.move(request, requests.resolve("access-log.json.away"));
        int missing = logPreserveTool(dir, "sync", SITE);
        kept = kept && missing == 1 && c.isFile(rolledCopy12);
        if (kept) {
            c.say("kasl-log-preserve sync: 요청 파일이 틀렸거나 없으면 아무것도 지우지 않고 결과 파일에 실패로 남깁니다");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("kasl-log-preserve sync: 틀린 요청 " + broken + ", 없는 요청 " + missing
                    + " (기대 1 1)에서 사본을 지웠거나 실패로 남기지 않았습니다");
        }

        // 요청 파일은 앱 컨테이너가 쓴다. 파이프를 읽으면 끝나지 않는다
        c.runQuiet(c.linuxProc("mkfifo", request.toString()));
        int pipe = logPreserveTool(dir, "sync", SITE);
        boolean pipeFailed = c.contains(site.resolve("status/log-preserve.json"), "\"result\": \"failed\"");
        c.delete(request);
        c.symlink(request, "access-log.json.away");
        int linked = logPreserveTool(dir, "sync", SITE);
        c.delete(request);
        if (pipe == 1 && pipeFailed && linked == 1 && c.isFile(rolledCopy12) && c.isFile(currentCopy13)) {
            c.say("kasl-log-preserve sync: 요청 파일이 링크가 아닌 일반 파일일 때만 읽습니다(파이프에서 멈추지 않습니다)");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("kasl-log-preserve sync: 요청 파일이 파이프 " + pipe + ", 링크 " + linked + " (기대 1 1, 멈추면 124)");
        }

        // 해제한 번호를 적지 않은 요청 파일도 틀린 것이다(해제된 것과 복원으로 사라진 것을 가릴 수 없다)
        c.write(request, "{\"version\":1,\"preservations\":[]}\n");
        int withoutEnded = logPreserveTool(dir, "sync", SITE);
        if (withoutEnded == 1 && c.isFile(rolledCopy12) && c.isFile(currentCopy13)) {
            c.say("kasl-log-preserve sync: 해제한 번호의 목록(ended)이 없는 요청 파일이면 아무것도 지우지 않습니다");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("kasl-log-preserve sync: 해제한 번호의 목록이 없는 요청 " + withoutEnded + " (기대 1)에서 사본을 지웠습니다");
        }

        // 원본이 접속 로그 파기로 사라져도 사본은 남고, 해제·만료된 보전은 지운다
        c.delete(logs.resolve("access-2026-11-02T00-00-00.000.log"));
        BoxPath next = dir.resolve("access-log.next.json");
        c.write(next, "{\"version\":1,\"generatedAt\":\"2026-12-05T02:00:00Z\",\"preservations\":["
                + "{\"id\":12,\"from\":\"2026-11-01T00:00:00Z\",\"to\":\"2026-11-03T00:00:00Z\",\"ip\":\"203.0.113.5\","
                + "\"expiresOn\":\"2027-03-05\"}],\"ended\":[13]}\n");
        c.move(next, request);
        int released = logPreserveTool(dir, "sync", SITE);
        if (released == 0 && c.isFile(rolledCopy12) && !c.exists(store.resolve("13"))) {
            c.say("kasl-log-preserve sync: 원본이 지워진 사본은 남기고, 해제·만료된 보전의 사본은 지웁니다");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("kasl-log-preserve sync: 원본이 지워진 사본을 지웠거나 해제된 보전을 남겼습니다(종료 코드 " + released + ")");
        }
        restoredPreservations(dir, site, request, store);
        c.delete(dir);
    }

    /**
     * DB를 백업으로 복원해 앱의 법적 보류가 사라졌을 때: 12번의 사본은 있고 원본 로그는 이미 지워졌다. 복원하면 번호도 되돌아가 새 보전이 같은 12번을 받는다.
     */
    private void restoredPreservations(BoxPath dir, BoxPath site, BoxPath request, BoxPath store) {
        String copyName = "access-2026-11-02T00-00-00.000.log.jsonl";
        String other = "{\"id\":12,\"from\":\"2026-11-05T00:00:00Z\",\"to\":\"2026-11-06T00:00:00Z\",\"ip\":null,"
                + "\"expiresOn\":\"2099-03-05\"}";
        c.write(request, "{\"version\":1,\"preservations\":[" + other + "],\"ended\":[]}\n");
        int lost = logPreserveTool(dir, "sync", SITE);
        List<String> kept = unlinked(store);
        int listed = logPreserveTool(dir, "list", SITE);
        boolean safe = lost == 0 && kept.size() == 1 && c.isFile(store.resolve(kept.getFirst() + "/" + copyName))
                && !c.exists(store.resolve("12/" + copyName))
                && c.contains(site.resolve("status/log-preserve.json"), "\"result\": \"failed\"")
                && listed == 0 && c.read(dir.resolve("out"))
                        .contains("12(보류 없음)");
        // 같은 기간·IP로 다시 등록하면 새 번호로 합친다
        c.write(request, "{\"version\":1,\"preservations\":[" + other
                + ",{\"id\":14,\"from\":\"2026-11-01T00:00:00Z\",\"to\":\"2026-11-03T00:00:00Z\",\"ip\":\"203.0.113.5\","
                + "\"expiresOn\":\"2099-03-05\"}],\"ended\":[]}\n");
        int again = logPreserveTool(dir, "sync", SITE);
        boolean joined = again == 0 && unlinked(store).isEmpty()
                && c.contains(site.resolve("status/log-preserve.json"), "\"result\": \"ok\"")
                && logPreserveTool(dir, "extract", SITE, "14", "--from", "2026-11-01T00:00:00Z", "--to",
                        "2026-11-03T00:00:00Z", "--reason", "다시 등록") == 0
                && c.read(dir.resolve("out"))
                        .contains("/in");
        if (safe && joined) {
            c.say("kasl-log-preserve sync: 앱의 법적 보류에 없는 사본(복원으로 사라진 보전)은 지우거나 새 보전으로 덮지 않고 따로 두며, 다시 등록하면 합칩니다");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("kasl-log-preserve sync: 복원으로 사라진 보전의 사본을 지키지 못했거나(" + safe + ") 다시 등록한 보전에 합치지 못했습니다("
                    + joined + ")");
        }
        // 다시 등록하지 않은 사본은 원래 만료일이 지나면 지운다
        c.write(store.resolve("14/request.json"), "{\"id\":14,\"from\":\"2026-11-01T00:00:00Z\","
                + "\"to\":\"2026-11-03T00:00:00Z\",\"ip\":\"203.0.113.5\",\"expiresOn\":\"2026-01-01\"}\n");
        c.write(request, "{\"version\":1,\"preservations\":[],\"ended\":[12]}\n");
        int expired = logPreserveTool(dir, "sync", SITE);
        if (expired == 0 && unlinked(store).isEmpty() && !c.exists(store.resolve("14"))) {
            c.say("kasl-log-preserve sync: 다시 등록하지 않은 사본은 원래 만료일이 지난 뒤 지웁니다");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("kasl-log-preserve sync: 만료일이 지난 앱에 없는 사본을 남겼습니다(종료 코드 " + expired + ")");
        }
    }

    /** 앱의 법적 보류에 없어 따로 옮겨 둔 사본 폴더의 이름. */
    private List<String> unlinked(BoxPath store) {
        return c.list(store)
                .stream()
                .map(BoxPath::name)
                .filter(name -> name.startsWith("unlinked-"))
                .toList();
    }

    private int logPreserveTool(BoxPath dir, String... args) {
        List<String> command = new ArrayList<>(
                List.of("timeout", "60", c.src("infra/server/tools/kasl-log-preserve").toString()));
        command.addAll(List.of(args));
        return c.proc(command)
                .env(c.pathWith(dir.resolve("bin")))
                .env("KASL_SERVICE_USER", userName())
                .env("KASL_SRV_ROOT", dir.resolve("srv")
                        .toString())
                .env("KASL_CONF_ROOT", dir.resolve("conf")
                        .toString())
                .via(c.io(BoxIo.NONE.bothTo(dir.resolve("out"))))
                .run()
                .exitCode();
    }

    /**
     * 서버의 SBOM. {@code kasl-deploy sbom}이 운영자 PC가 보낸 SBOM을 버전의 배포 기록과 함께 둔다(CycloneDX가 아니거나 모르는 종류는 거부).
     * {@code kasl-sbom find}가 지금 배포된 버전의 SBOM에서 패키지와 버전을 찾는다.
     */
    private void sbom() {
        BoxPath dir = work.resolve("sbom");
        c.delete(dir);
        BoxPath conf = dir.resolve("conf");
        c.mkdirs(conf.resolve(SITE + "/state"));
        BoxPath good = dir.resolve("backend.json");
        c.write(good, "{\"bomFormat\":\"CycloneDX\",\"components\":[{\"group\":\"org.apache.logging.log4j\","
                + "\"name\":\"log4j-core\",\"version\":\"2.17.1\",\"purl\":\"pkg:maven/org.apache.logging.log4j/log4j-core@2.17.1\","
                + "\"licenses\":[{\"license\":{\"id\":\"Apache-2.0\"}}]}]}\n");
        BoxPath bad = dir.resolve("bad.json");
        c.write(bad, "{\"not\":\"sbom\"}\n");
        int stored = sbomTool(dir, good, "kasl-deploy", "sbom", SITE, "1.4.0", "backend");
        int notSbom = sbomTool(dir, bad, "kasl-deploy", "sbom", SITE, "1.4.0", "frontend");
        int badKind = sbomTool(dir, good, "kasl-deploy", "sbom", SITE, "1.4.0", "secrets");
        int badVersion = sbomTool(dir, good, "kasl-deploy", "sbom", SITE, "../x", "backend");
        BoxPath target = conf.resolve(SITE + "/state/sbom/1.4.0/backend.cdx.json");
        if (stored == 0 && c.isFile(target) && notSbom == 1 && badKind == 1 && badVersion == 1
                && !c.exists(conf.resolve(SITE + "/state/sbom/1.4.0/frontend.cdx.json"))) {
            c.say("kasl-deploy sbom: 받은 SBOM을 state/sbom/<버전>/에 두고, CycloneDX가 아니거나 모르는 종류·버전은 거부합니다");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("kasl-deploy sbom: 받기 " + stored + ", CycloneDX 아님 " + notSbom + ", 모르는 종류 " + badKind
                    + ", 틀린 버전 " + badVersion + " (기대 0 1 1 1)");
        }
        c.write(conf.resolve(SITE + "/state/release.env"), "IMAGE_APP=localhost/" + SITE + ":1.4.0\n");
        int found = sbomTool(dir, null, "kasl-sbom", "find", "log4j", "2.17");
        boolean line = c.contains(dir.resolve("out"),
                SITE + "\t1.4.0\tbackend\torg.apache.logging.log4j:log4j-core\t2.17.1\tApache-2.0");
        int other = sbomTool(dir, null, "kasl-sbom", "find", "log4j", "2.170");
        if (found == 0 && line && other == 1) {
            c.say("kasl-sbom find: 지금 배포된 버전의 SBOM에서 패키지와 버전(앞부분)을 찾고, 없으면 1");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("kasl-sbom find: 찾음 " + found + "(줄 " + line + "), 없음 " + other + " (기대 0 true 1)");
        }
        c.delete(dir);
    }

    private int sbomTool(BoxPath dir, @Nullable BoxPath stdin, String tool, String... args) {
        List<String> command = new ArrayList<>(List.of(c.src("infra/server/tools/" + tool).toString()));
        command.addAll(List.of(args));
        BoxIo io = BoxIo.NONE.bothTo(dir.resolve("out"));
        if (stdin != null) {
            io = io.stdinFrom(stdin);
        }
        return c.proc(io, command)
                .env("KASL_SERVICE_USER", userName())
                .env("KASL_CONF_ROOT", dir.resolve("conf")
                        .toString())
                .run()
                .exitCode();
    }

    /** 리눅스 검사 컨테이너에서 본 사용자 이름(서버 스크립트가 보는 것). */
    private String userName() {
        return c.linuxProc("id", "-un")
                .capture()
                .run()
                .out();
    }

    /**
     * 올리기 스크립트를 가짜 rclone(로컬 폴더로 복사)으로 돌려 객체 이름이 앱의 {@code ReplayFiles}가 읽는 형식인지 본다. 올린 그대로 내려받아 읽는 왕복은
     * ReplayFilesTest가 이 스크립트를 실제로 돌려 확인한다.
     */
    private void replayUpload() {
        BoxPath upload = work.resolve("replay-upload");
        c.delete(upload);
        for (String sub : List.of("bin", "data/replay", "data/status", "state", "secrets", "tmp", "remote")) {
            c.mkdirs(upload.resolve(sub));
        }
        c.writeScript(upload.resolve("bin/rclone"),
                """
                        #!/bin/sh
                        mode="" src="" dst=""
                        while [ $# -gt 0 ]; do
                            case "$1" in
                                copyto | copy | check) mode="$1" ;;
                                --retries | --low-level-retries | --stats | --log-level | --include | --exclude | --min-age | --match) shift ;;
                                --*) ;;
                                *) if [ -z "$src" ]; then src="$1"; else dst="$1"; fi ;;
                            esac
                            shift
                        done
                        [ "$mode" = copyto ] || exit 0
                        target="$FAKE_REMOTE/${dst#r2:}"
                        [ ! -e "$target" ] || exit 1
                        mkdir -p "$(dirname "$target")"
                        cp "$src" "$target"
                        """);
        c.write(upload.resolve("secrets/r2-access-key-id"), "test-id\n");
        c.write(upload.resolve("secrets/r2-secret-access-key"), "test-key\n");
        BoxPath record = upload.resolve("data/replay/replay-20261128-demo-app-mh2k9x0a.jsonl");
        c.write(record, "{\"seq\":1}\n{\"seq\":2}\n");
        if (!runUpload(upload)) {
            c.fail("audit-upload.sh 실행(1): " + lastUploadErrors);
        }
        c.append(record, "{\"seq\":3}\n{\"seq\":4");
        if (!runUpload(upload)) {
            c.fail("audit-upload.sh 실행(2): " + lastUploadErrors);
        }
        BoxPath remote = upload.resolve("remote/audit/replay/demo");
        List<String> objects = new ArrayList<>();
        List<String> uploaded = new ArrayList<>();
        if (c.isDirectory(remote)) {
            for (String relative : c.fs()
                    .walk(remote)) {
                objects.add("./" + relative);
                uploaded.addAll(Texts.lines(c.read(remote.resolve(relative))));
            }
        }
        objects.sort(null);
        uploaded.sort(null);
        boolean namesOk = objects.stream()
                .allMatch(object -> OBJECT_NAME.matcher(object)
                        .matches());
        String lines = String.join("", uploaded);
        if (objects.size() == 2 && namesOk && lines.equals("{\"seq\":1}{\"seq\":2}{\"seq\":3}")) {
            c.say("다시 적용 기록: 객체 2개(" + String.join(" ", objects) + "), 끝난 줄만 한 번씩 올라감");
        } else {
            c.fail("다시 적용 기록의 객체 이름이나 내용이 다릅니다: " + String.join(" ", objects) + " / " + lines);
        }
        c.delete(upload);
    }

    /**
     * 서버 접속기록 파일은 올라간 것이 확인된 것만 지운다. 올리기 스크립트를 가짜 rclone으로 두 번 돌린다.
     * <ul>
     * <li>버킷에 닿지 못하는 동안(copy·check 실패): 확인 목록이 비어 있고, 정리({@code kasl_purge_confirmed})가 60일이 지난 파일도 지우지 않는다.
     * <li>닿은 뒤: 버킷에 같은 내용으로 있는 파일만 목록에 오르고, 그 가운데 날수가 지난 것만 지워진다. 버킷과 내용이 다른 파일과 날수가 지나지 않은 파일은 남는다.
     * </ul>
     */
    private void hostUploadConfirm() {
        BoxPath upload = work.resolve("host-upload");
        c.delete(upload);
        for (String sub : List.of("bin", "data/export/host", "data/export/audit", "data/replay", "data/status",
                "state", "secrets", "tmp", "remote")) {
            c.mkdirs(upload.resolve(sub));
        }
        c.writeScript(upload.resolve("bin/rclone"),
                """
                        #!/bin/sh
                        # 가짜 rclone: copy는 폴더의 파일을 로컬 폴더로 옮기고(있는 객체는 덮어쓰지 않습니다), check는 같은 내용으로 있는 이름을 --match 파일에 적습니다
                        mode="" src="" dst="" match=""
                        while [ $# -gt 0 ]; do
                            case "$1" in
                                copyto | copy | check) mode="$1" ;;
                                --match) match="$2"; shift ;;
                                --retries | --low-level-retries | --stats | --log-level | --include | --exclude | --min-age) shift ;;
                                --*) ;;
                                *) if [ -z "$src" ]; then src="$1"; else dst="$1"; fi ;;
                            esac
                            shift
                        done
                        [ ! -e "$FAKE_REMOTE/down" ] || exit 1
                        target="$FAKE_REMOTE/${dst#r2:}"
                        case "$mode" in
                            copy)
                                [ -d "$src" ] || exit 0
                                mkdir -p "$target"
                                for file in "$src"/*; do
                                    [ -f "$file" ] || continue
                                    [ -e "$target/$(basename "$file")" ] || cp "$file" "$target/"
                                done ;;
                            check)
                                missing=0
                                for file in "$src"/*; do
                                    [ -f "$file" ] || continue
                                    if cmp -s "$file" "$target/$(basename "$file")"; then
                                        basename "$file" >>"$match"
                                    else
                                        missing=1
                                    fi
                                done
                                exit "$missing" ;;
                        esac
                        """);
        c.write(upload.resolve("secrets/r2-access-key-id"), "test-id\n");
        c.write(upload.resolve("secrets/r2-secret-access-key"), "test-key\n");
        BoxPath host = upload.resolve("data/export/host");
        for (String name : List.of("access-2026-01-01.jsonl", "access-2026-01-02.jsonl", "access-2026-03-01.jsonl")) {
            c.write(host.resolve(name), "{\"day\":\"" + name + "\"}\n");
        }
        BoxPath confirmed = upload.resolve("state/upload/host-confirmed");
        // 1) 버킷에 닿지 못한다: 올리기는 실패하고, 확인 목록이 비어 있어 오래된 파일도 지워지지 않는다
        c.touch(upload.resolve("remote/down"));
        boolean failed = !runUpload(upload);
        String keptWhileDown = purgeConfirmed(host, confirmed, List.of("access-2026-01-01.jsonl",
                "access-2026-01-02.jsonl"));
        boolean allKept = c.list(host)
                .size() == 3 && c.read(confirmed)
                        .isBlank();
        // 2) 버킷에 닿는다. 하나는 버킷의 내용과 다르게 만든다(올라간 것이 확인되지 않는다)
        c.delete(upload.resolve("remote/down"));
        c.mkdirs(upload.resolve("remote/audit/host/demo"));
        c.write(upload.resolve("remote/audit/host/demo/access-2026-01-02.jsonl"), "{\"other\":true}\n");
        boolean partly = !runUpload(upload);
        String partlyErrors = lastUploadErrors;
        List<String> names = c.lines(confirmed);
        String keptAfter = purgeConfirmed(host, confirmed, List.of("access-2026-01-01.jsonl",
                "access-2026-01-02.jsonl"));
        List<String> left = c.list(host)
                .stream()
                .map(path -> path.name())
                .sorted()
                .toList();
        if (failed && allKept && keptWhileDown.equals("2") && partly
                && names.equals(List.of("access-2026-01-01.jsonl", "access-2026-03-01.jsonl"))
                && keptAfter.equals("1")
                && left.equals(List.of("access-2026-01-02.jsonl", "access-2026-03-01.jsonl"))) {
            c.say("서버 접속기록: 업로드하지 못한 동안에는 지우지 않고, 업로드가 확인된 파일만 날수가 지나면 지웁니다");
        } else {
            c.fail("서버 접속기록의 정리가 확인 목록을 따르지 않습니다: 실패 " + failed + ", 모두 남음 " + allKept + ", 남긴 수 "
                    + keptWhileDown + "/" + keptAfter + ", 목록 " + names + ", 남은 파일 " + left + ", 두 번째 업로드의 오류 출력: "
                    + partlyErrors);
        }
        c.delete(upload);
    }

    /** 주어진 파일을 61일 전 것으로 만들고 {@code kasl_purge_confirmed}(60일)를 돌린다. 남긴 파일의 수(스크립트의 출력)를 돌려준다. */
    private String purgeConfirmed(BoxPath dir, BoxPath list, List<String> old) {
        for (String name : old) {
            BoxPath file = dir.resolve(name);
            if (c.exists(file)) {
                c.proc("touch", "-d", "61 days ago", file.toString())
                        .run();
            }
        }
        return c.proc("bash", "-c",
                "set -euo pipefail; source \"$1\"; kasl_purge_confirmed \"$2\" \"$3\" \"$KASL_EXPORT_HOST_KEEP_DAYS\"",
                "_", c.src("infra/server/lib/common.sh").toString(),
                dir.toString(), list.toString())
                .capture()
                .run()
                .out()
                .strip();
    }

    private boolean runUpload(BoxPath upload) {
        ProcResult result = c.proc("sh", c.src("infra/server/container/audit-upload.sh").toString())
                .env(c.pathWith(upload.resolve("bin")))
                .env("FAKE_REMOTE", upload.resolve("remote")
                        .toString())
                .env("KASL_SITE", "demo")
                .env("KASL_R2_BUCKET", "audit")
                .env("KASL_R2_ENDPOINT", "https://r2.invalid")
                .env("KASL_UPLOAD_DATA_DIR", upload.resolve("data")
                        .toString())
                .env("KASL_UPLOAD_STATE_DIR", upload.resolve("state")
                        .toString())
                .env("KASL_UPLOAD_SECRETS_DIR", upload.resolve("secrets")
                        .toString())
                .env("KASL_UPLOAD_TMP_DIR", upload.resolve("tmp")
                        .toString())
                .stdout(Sink.discard())
                .stderr(Sink.capture())
                .run();
        // 올리기 스크립트의 "실패: <대상>" 줄은 버킷에 닿지 못하게 한 검사에서는 기대한 것이라 화면에 내지 않고, 검사가 실패할 때 메시지에 붙인다
        lastUploadErrors = result.stderr()
                .strip()
                .replace('\n', ' ');
        return result.ok();
    }

    /** kasl-cmd: --dry-run은 값 없는 한 가지 형식만 받고(앱과 같은 규칙), 점검 모드 표시를 앱이 직접 보게 넘긴다. */
    private void kaslCmd() {
        BoxPath cmd = work.resolve("kasl-cmd");
        c.delete(cmd);
        BoxPath srv = cmd.resolve("srv/" + SITE);
        c.mkdirs(cmd.resolve("bin"), cmd.resolve("xdg/containers/systemd"), srv.resolve("status"),
                srv.resolve("maint"));
        for (String unit : List.of(SITE + "-app.container", SITE + "-migrate.container")) {
            c.copy(work.resolve("out/quadlet/" + unit), cmd.resolve("xdg/containers/systemd/" + unit));
        }
        c.writeScript(cmd.resolve("bin/logger"), "#!/bin/sh\nexit 0\n");
        // container exists·rm은 regenerate-images가 겹친 실행을 볼 때 부른다. 있는 컨테이너는 image-container 파일의 내용(running·stopped)이다
        c.writeScript(cmd.resolve("bin/podman"), """
                #!/bin/sh
                state="${KASL_FAKE_PODMAN_ARGS%/*}/image-container"
                case "$1" in
                    container) [ -e "$state" ]; exit $? ;;
                    rm) grep -qx stopped "$state" && rm -f "$state"; exit $? ;;
                esac
                printf "%s\\n" "$@" >"$KASL_FAKE_PODMAN_ARGS"
                """);
        c.writeScript(cmd.resolve("bin/systemctl"), """
                #!/bin/sh
                # 유닛마다의 상태 파일이 있으면 그것을, 없으면 함께 사용하는 상태를 답한다
                for unit; do :; done
                state="${KASL_FAKE_PODMAN_ARGS%/*}/app-state"
                if [ -e "$state-$unit" ]; then state="$state-$unit"; fi
                cat "$state"
                """);
        BoxPath args = cmd.resolve("podman.args");
        BoxPath marker = srv.resolve("maint/on");
        String since = "--since=2026-11-28T00:00:00Z";

        expectCmd(cmd, "replay", 2, "--dry-run=false", since, "--dry-run=false", "--reason=x");
        expectCmd(cmd, "replay", 2, "--dry-run --dry-run=false", since, "--dry-run", "--dry-run=false", "--reason=x");
        expectCmd(cmd, "replay", 2, "--dry-run=true", since, "--dry-run=true", "--reason=x");
        for (String reason : List.of("a\nb", "a\u001b[2Jb", "a\u009b2Jb", "", "가".repeat(201))) {
            expectCmd(cmd, "list-commands", 2, "틀린 사유", "--reason=" + reason);
        }
        // 앱의 설정(점이 든 이름)과 이름이 없는 인자: 설정에는 파일 경로가 들어가 앱이 서버 명령과 상관없는 파일을 읽게 할 수 있다
        for (String extra : List.of("--spring.main.banner-mode=console", "--kasl.ops=replay", "--DEBUG", "-x", "word",
                "@file")) {
            expectCmd(cmd, "list-commands", 2, "서버 명령의 인자가 아닌 " + extra, extra);
        }
        expectCmd(cmd, "replay", 1, "점검 모드 밖의 적용", since, "--reason=x");
        if (c.exists(args)) {
            c.fail("kasl-cmd: 거부해야 할 호출에서 컨테이너를 실행했습니다. podman 인자: " + c.describe(args));
        }
        expectCmd(cmd, "replay", 0, "--dry-run", since, "--dry-run", "--reason=x");
        if (!c.hasLine(args, "KASL_MAINTENANCE_MARKER=/data/maint/on")) {
            c.fail("kasl-cmd: 점검 표시 파일의 경로를 앱에 넘기지 않습니다. podman 인자: " + c.describe(args));
        }
        // replay와 확인 링크 명령이 표시 파일 설정 하나를 함께 쓴다. 앱이 모르는 이름은 환경 변수로 주면 조용히 무시된다.
        // 앱 유닛의 KASL_REPLAY_DIR과 외부 DB 사이트의 KASL_REPLAY_KEEPDAYS는 kasl-cmd가 그대로 넘긴다
        if (c.grep(args, "^KASL_REPLAY_(?!(?:DIR|KEEPDAYS)=)")) {
            c.fail("kasl-cmd: 앱이 모르는 KASL_REPLAY_* 환경 변수를 넘깁니다. podman 인자: " + c.describe(args));
        }
        if (!c.hasLine(args, srv.resolve("maint") + ":/data/maint:ro")) {
            c.fail("kasl-cmd: 점검 모드 폴더를 읽기 전용으로 붙이지 않습니다. podman 인자: " + c.describe(args));
        }
        expectCmd(cmd, "list-commands", 0, "200자 사유", "--reason=" + "가".repeat(200));
        expectCmd(cmd, "list-commands", 0, "사유 없음");
        c.touch(marker);
        expectCmd(cmd, "replay", 0, "점검 모드 안의 적용", since, "--reason=x");
        c.say("kasl-cmd replay: --dry-run 모양 3가지 거부, 점검 모드 밖 적용 거부, 표시 파일을 앱에 넘김. 제어 문자가 있거나 비었거나 200자를 넘는 사유 거부");
        // migrate-repair: 스키마 변경 유닛(migrator 비밀 값)으로 --kasl.mode=migrate-repair를 띄우고, 점검 모드 밖의 적용은 거부한다
        c.delete(marker);
        expectCmd(cmd, "migrate-repair", 2, "--dry-run=false", "--dry-run=false", "--reason=x");
        expectCmd(cmd, "migrate-repair", 1, "점검 모드 밖의 적용", "--reason=x");
        if (c.exists(args)) {
            c.fail("kasl-cmd migrate-repair: 거부해야 할 호출에서 컨테이너를 실행했습니다. podman 인자: " + c.describe(args));
        }
        expectCmd(cmd, "migrate-repair", 0, "--dry-run", "--dry-run", "--reason=x");
        if (!c.hasLine(args, "--kasl.mode=migrate-repair")) {
            c.fail("kasl-cmd migrate-repair: --kasl.mode=migrate-repair로 실행하지 않습니다. podman 인자: "
                    + c.describe(args));
        }
        if (c.grep(args, "^--kasl\\.ops=")) {
            c.fail("kasl-cmd migrate-repair: 서버 명령(--kasl.ops)으로 실행했습니다. podman 인자: " + c.describe(args));
        }
        if (!c.grep(args, "kasl.migrate.password")) {
            c.fail("kasl-cmd migrate-repair: 스키마 변경 유닛의 migrator 비밀 값을 붙이지 않았습니다. podman 인자: "
                    + c.describe(args));
        }
        if (!c.hasLine(args, "KASL_MAINTENANCE_MARKER=/data/maint/on")) {
            c.fail("kasl-cmd migrate-repair: 점검 표시 파일의 경로를 앱에 넘기지 않습니다. podman 인자: " + c.describe(args));
        }
        c.touch(marker);
        expectCmd(cmd, "migrate-repair", 0, "점검 모드 안의 적용", "--reason=x");
        c.say("kasl-cmd migrate-repair: 스키마 변경 유닛으로 띄움, 점검 모드 밖 적용 거부, 값을 붙인 --dry-run 거부");
        regenerateImages(cmd, args);
        blueGreenCmd(cmd, args);
        // status/를 읽지 못하면(kasl_status_running의 종료 코드 3) 예약 작업이 도는지 알 수 없으므로 "없다"로 읽지 않고 멈춘다
        if (!root0) {
            c.chmod(srv.resolve("status"), "000");
            expectCmd(cmd, "replay", 1, "status 폴더를 읽지 못함", since, "--dry-run", "--reason=x");
            c.chmod(srv.resolve("status"), "750");
            if (c.exists(args)) {
                c.fail("kasl-cmd: status 폴더를 읽지 못했는데 컨테이너를 실행했습니다. podman 인자: " + c.describe(args));
            }
            if (!c.contains(cmd.resolve("out"), "status 폴더를 읽지 못해")) {
                c.fail("kasl-cmd: status 폴더를 읽지 못한 까닭을 알리지 않습니다");
            }
            c.say("kasl-cmd: status 폴더를 읽지 못하면 예약 작업을 알 수 없다며 멈춥니다");
        }
        c.delete(cmd);
    }

    /**
     * regenerate-images. 앱이 멈춘 것이 확인될 때만 실행하고, 이미지 처리기가 원본을 앱이 아니라 이 명령의 컨테이너에서 가져가게 한다: 컨테이너 이름, 앱에 주는 원본 주소, imaging
     * 유닛의 허용 출처가 같은 이름이어야 한다. 앱의 이름은 쓰지 않는다(두 컨테이너가 한 이름을 가지면 원본 요청이 엇갈린다).
     */
    private void regenerateImages(BoxPath cmd, BoxPath args) {
        String name = "regenerate-images";
        String container = SITE + "-cmd-images";
        BoxPath appState = cmd.resolve("app-state");
        BoxPath imageContainer = cmd.resolve("image-container");
        // 빈 값은 systemctl이 상태를 답하지 못한 것이다
        for (String state : List.of("active", "activating", "reloading", "deactivating", "")) {
            c.write(appState, state.isEmpty() ? "" : state + "\n");
            expectCmd(cmd, name, 1, "앱의 상태 \"" + state + "\"", "--slot=hero", "--reason=x");
            if (c.exists(args)) {
                c.fail("kasl-cmd " + name + ": 앱이 멈춘 것을 확인하지 못했는데(상태 \"" + state + "\") 컨테이너를 실행했습니다");
            }
            if (!state.isEmpty() && !c.contains(cmd.resolve("out"), "kasl-svc stop " + SITE)) {
                c.fail("kasl-cmd " + name + ": 앱을 멈추는 방법을 알리지 않습니다");
            }
        }
        // 다른 명령은 앱의 상태를 묻지 않고, 원본 주소와 컨테이너 이름을 바꾸지 않는다
        c.write(appState, "active\n");
        expectCmd(cmd, "list-commands", 0, "앱 실행 중");
        if (c.contains(args, container)) {
            c.fail("kasl-cmd list-commands: 이미지 명령의 컨테이너 이름을 씁니다. podman 인자: " + c.describe(args));
        }

        c.write(appState, "inactive\n");
        c.write(imageContainer, "running\n");
        expectCmd(cmd, name, 1, "이미 실행 중", "--slot=hero", "--reason=x");
        if (c.exists(args)) {
            c.fail("kasl-cmd " + name + ": 이미 실행 중인데 컨테이너를 실행했습니다. podman 인자: " + c.describe(args));
        }
        c.write(imageContainer, "stopped\n");
        for (String state : List.of("inactive", "failed")) {
            c.write(appState, state + "\n");
            expectCmd(cmd, name, 0, "앱의 상태 \"" + state + "\"", "--slot=hero", "--reason=x");
            if (!c.hasLine(args, container)) {
                c.fail("kasl-cmd " + name + ": 컨테이너 이름이 " + container + "가 아닙니다. podman 인자: " + c.describe(args));
            }
            if (!c.hasLine(args, "KASL_IMAGING_SOURCEBASEURL=http://" + container + ":8081")
                    || c.contains(args, "http://" + SITE + "-app:")) {
                c.fail("kasl-cmd " + name + ": 이미지 처리기가 원본을 이 컨테이너에서 가져가게 하지 않습니다. podman 인자: "
                        + c.describe(args));
            }
            if (c.grep(args, "^(--publish|-p|--network-alias)")) {
                c.fail("kasl-cmd " + name + ": 포트를 밖에 열거나 다른 이름을 받습니다. podman 인자: " + c.describe(args));
            }
        }
        if (!c.hasLine(work.resolve("out/quadlet/" + SITE + "-imaging.container"),
                "Environment=IMGPROXY_ALLOWED_SOURCES=http://" + SITE + "-app:8081/src/,http://" + container
                        + ":8081/src/")) {
            c.fail(SITE + "-imaging.container: 허용 출처가 앱과 " + container + " 둘이 아닙니다");
        }
        c.say("kasl-cmd " + name + ": 앱이 멈춘 것을 확인해야 실행, 겹친 실행 거부, 원본 주소·컨테이너 이름·imaging의 허용 출처가 같음");
    }

    /** 무중단 배포: 요청을 받는 색의 유닛으로 실행하고, regenerate-images는 두 색이 모두 중지되어야 실행한다. */
    private void blueGreenCmd(BoxPath cmd, BoxPath args) {
        BoxPath state = cmd.resolve("conf/" + SITE + "/state");
        BoxPath units = cmd.resolve("xdg/containers/systemd");
        c.mkdirs(state.resolve("slot"));
        for (String color : List.of("blue", "green")) {
            c.write(units.resolve(SITE + "-app-" + color + ".container"), "Image=localhost/" + SITE + ":" + color
                    + "\nEnvironment=KASL_IMAGING_SOURCEBASEURL=http://" + SITE + "-app-" + color + ":8081\n");
        }
        c.write(state.resolve("slot-images.env"), "IMAGE_BLUE=a:1\nIMAGE_GREEN=a:2\n");
        expectCmd(cmd, "list-commands", 0, "표시 파일이 없는 무중단 배포");
        boolean blue = c.hasLine(args, "localhost/" + SITE + ":blue");
        c.touch(state.resolve("slot/active-green"));
        expectCmd(cmd, "list-commands", 0, "green이 요청을 받는 무중단 배포");
        if (!blue || !c.hasLine(args, "localhost/" + SITE + ":green")) {
            c.fail("kasl-cmd: 요청을 받는 색의 유닛으로 실행하지 않습니다. podman 인자: " + c.describe(args));
        }
        BoxPath blueState = cmd.resolve("app-state-" + SITE + "-app-blue.service");
        c.write(cmd.resolve("app-state"), "inactive\n");
        c.write(blueState, "active\n");
        expectCmd(cmd, "regenerate-images", 1, "다른 색이 실행 중", "--slot=hero", "--reason=x");
        if (c.exists(args) || !c.contains(cmd.resolve("out"), "kasl-svc stop " + SITE + " " + SITE
                + "-app-blue.service " + SITE + "-app-green.service")) {
            c.fail("kasl-cmd regenerate-images: 다른 색이 실행 중인데 실행했거나 두 색을 중지하는 방법을 알리지 않습니다");
        }
        c.delete(blueState);
        expectCmd(cmd, "regenerate-images", 0, "두 색이 모두 중지됨", "--slot=hero", "--reason=x");
        if (!c.hasLine(args, "KASL_IMAGING_SOURCEBASEURL=http://" + SITE + "-cmd-images:8081")) {
            c.fail("kasl-cmd regenerate-images: 무중단 배포에서 원본 주소를 변경하지 않습니다. podman 인자: " + c.describe(args));
        }
        c.delete(cmd.resolve("conf"));
        c.say("kasl-cmd: 무중단 배포이면 요청을 받는 색의 유닛으로 실행하고, regenerate-images는 두 색이 모두 중지되어야 실행합니다");
    }

    /** kasl-host-watch: 무중단 배포이면 요청을 받는 색의 재시작 횟수를 보고, 전환하면 이전 색의 문제를 해결된 것으로 알린다. */
    private void hostWatch() {
        BoxPath dir = work.resolve("host-watch");
        c.delete(dir);
        BoxPath conf = dir.resolve("conf/" + SITE);
        c.mkdirs(dir.resolve("bin"), dir.resolve("srv/" + SITE + "/status"), dir.resolve("reboot"),
                conf.resolve("deploy"), conf.resolve("state/slot"));
        c.copy(siteFile("deploy/site.conf"), conf.resolve("deploy/site.conf"));
        c.copy(siteFile("server.conf"), conf.resolve("server.conf"));
        c.write(conf.resolve("state/slot-images.env"), "IMAGE_BLUE=a:1\nIMAGE_GREEN=a:2\n");
        c.touch(conf.resolve("state/slot/active-green"));
        c.writeScript(dir.resolve("bin/systemctl"), """
                #!/bin/sh
                printf '%s\\n' "$*" >>"$KASL_FAKE_LOG"
                case "$*" in *NRestarts*-app*) cat "$KASL_FAKE_RESTARTS" ;; *NRestarts*) echo 0 ;; esac
                """);
        BoxPath log = dir.resolve("log");
        c.write(dir.resolve("restarts"), "0\n");
        int first = runHostWatch(dir);
        c.write(dir.resolve("restarts"), "5\n");
        int second = runHostWatch(dir);
        boolean loop = c.contains(log, "restart-loop-" + SITE + "-app-green.service");
        boolean other = c.contains(log, SITE + "-app-blue.service") || c.contains(log, " " + SITE + "-app.service");
        c.delete(conf.resolve("state/slot/active-green"));
        int third = runHostWatch(dir);
        boolean resolved = c.contains(log, "restart-ok-" + SITE + "-app-green.service");
        boolean carried = c.contains(log, "restart-loop-" + SITE + "-app-blue.service");
        if (first + second + third == 0 && loop && !other && resolved && !carried) {
            c.say("kasl-host-watch: 요청을 받는 색의 재시작 반복을 알리고, 전환하면 이전 색의 문제를 해결된 것으로 알립니다");
        } else {
            c.cat(log);
            c.cat(dir.resolve("out"));
            c.fail("kasl-host-watch: 무중단 배포의 앱을 색에 맞게 보지 않습니다");
        }
        c.delete(dir);
    }

    private BoxPath siteFile(String name) {
        return work.resolve("site/" + SITE + "/" + name);
    }

    private int runHostWatch(BoxPath dir) {
        return c.proc(c.src("infra/server/tools/kasl-host-watch")
                .toString(), SITE)
                .env(c.pathWith(dir.resolve("bin")))
                .env("KASL_SRV_ROOT", dir.resolve("srv")
                        .toString())
                .env("KASL_CONF_ROOT", dir.resolve("conf")
                        .toString())
                .env("KASL_REBOOT_STATE_DIR", dir.resolve("reboot")
                        .toString())
                .env("KASL_FAKE_LOG", dir.resolve("log")
                        .toString())
                .env("KASL_FAKE_RESTARTS", dir.resolve("restarts")
                        .toString())
                .via(c.io(BoxIo.NONE.bothTo(dir.resolve("out"))))
                .run()
                .exitCode();
    }

    /**
     * maint. 켤 때 표시 파일보다 먼저 점검 안내(notice.html)를 쓰고, {@code --until}(한국 시간)·{@code --reason}을 일정 자리에 넣는다. 사유는 HTML로
     * 이스케이프한다. 틀린 시각·지난 시각·긴 사유는 아무것도 만들지 않고 거부한다. 켜져 있을 때 다시 켜면 회차는 그대로 두고, 인자가 있을 때만 안내를 바꾼다. 끄면 둘 다 지운다.
     */
    private void maint() {
        BoxPath dir = work.resolve("maint");
        c.delete(dir);
        BoxPath maint = dir.resolve("srv/" + SITE + "/maint");
        c.mkdirs(dir.resolve("bin"), maint, dir.resolve("conf/" + SITE));
        c.writeScript(dir.resolve("bin/logger"), "#!/bin/sh\nexit 0\n");
        BoxPath marker = maint.resolve("on");
        BoxPath notice = maint.resolve("notice.html");
        ZonedDateTime planned = ZonedDateTime.now(ZoneId.of("Asia/Seoul"))
                .plusDays(1)
                .withSecond(0)
                .withNano(0);
        String until = planned.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
        String datetime = "datetime=\"" + planned.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"))
                + "+09:00\"";

        int bad = runMaint(dir, "on", "--until", "2026-13-01T03:00");
        int past = runMaint(dir, "on", "--until", "2020-01-01 03:00");
        int far = runMaint(dir, "on", "--until",
                planned.plusDays(10)
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        int longReason = runMaint(dir, "on", "--reason", "가".repeat(101));
        int newline = runMaint(dir, "on", "--reason", "a\nb");
        int offWithUntil = runMaint(dir, "off", "--until", until);
        boolean nothing = !c.exists(marker) && !c.exists(notice);
        if (bad == 2 && past == 2 && far == 2 && longReason == 2 && newline == 2 && offWithUntil == 2 && nothing) {
            c.say("maint: 틀린 시각·지난 시각·7일 넘는 시각·100자 넘는 사유·줄바꿈을 거부하고 아무것도 만들지 않습니다");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("maint 인자 검사: " + bad + " " + past + " " + far + " " + longReason + " " + newline + " "
                    + offWithUntil + " (기대 모두 2), 만든 파일 없음 " + nothing);
        }

        int on = runMaint(dir, "on", "--until", until.replace('T', ' '), "--reason", "DB <업그레이드> & \"정리\"");
        // --until을 주면 끝 시각 경고가 없다
        boolean noWarning = !c.contains(dir.resolve("out"), "--until로");
        String page = c.exists(notice) ? c.read(notice) : "";
        String round = c.exists(marker) ? c.read(marker) : "";
        boolean scheduled = on == 0 && !round.isBlank() && page.contains("<h1>사이트 점검 중입니다</h1>")
                && page.contains("<p>점검 내용: DB &lt;업그레이드&gt; &amp; &quot;정리&quot;</p>")
                && page.contains("<time id=\"kasl-until\" " + datetime + ">")
                && page.contains("<p id=\"kasl-overrun\" hidden>") && page.contains("<script>(function(){")
                && !page.contains("<!-- kasl:schedule -->") && !page.contains("<업그레이드>");
        int again = runMaint(dir, "on");
        boolean kept = again == 0 && c.read(marker)
                .equals(round) && c.read(notice)
                        .equals(page);
        int update = runMaint(dir, "on", "--reason", "서버 이전");
        String updated = c.read(notice);
        boolean changed = update == 0 && c.read(marker)
                .equals(round) && updated.contains("<p>점검 내용: 서버 이전</p>") && !updated.contains("kasl-until");
        int off = runMaint(dir, "off");
        boolean cleared = off == 0 && !c.exists(marker) && !c.exists(notice);
        int plain = runMaint(dir, "on");
        // --until 없이 켜면 관리자 화면의 끝 시각과 맞추라고 알린다
        boolean warned = c.contains(dir.resolve("out"), "경고: 끝 예정 시각 없이")
                && c.contains(dir.resolve("out"), "--until로");
        String generic = c.exists(notice) ? c.read(notice) : "";
        boolean plainOk = plain == 0 && c.exists(marker) && generic.contains("<h1>사이트 점검 중입니다</h1>")
                && !generic.contains("kasl-schedule\">") && !generic.contains("<!-- kasl:schedule -->");
        runMaint(dir, "off");
        // 사이트가 고친 안내(kasl-render가 rendered/caddy/에 둔 것)에 일정 자리가 없으면 알리고 그대로 쓴다
        BoxPath renderedDir = dir.resolve("conf/" + SITE + "/rendered/caddy");
        BoxPath rendered = renderedDir.resolve("maintenance.html");
        c.write(rendered, "<!doctype html><html lang=\"ko\"><title>x</title><h1>사이트 디자인</h1></html>\n");
        int custom = runMaint(dir, "on", "--until", until);
        boolean customOk = custom == 0 && c.read(notice)
                .contains("<h1>사이트 디자인</h1>") && c.contains(dir.resolve("out"), "일정 자리");
        runMaint(dir, "off");
        if (scheduled && kept && changed && cleared && plainOk && customOk && noWarning && warned) {
            c.say("maint: 끝 예정 시각·사유를 안내에 넣고(HTML로 바꿈), 켜진 동안 회차를 지키고, 끄면 안내도 지웁니다. 일반 문구와 사이트의 안내도 씁니다."
                    + " --until 없이 켜면 관리자 화면의 끝 시각과 맞추라고 경고합니다");
        } else {
            c.cat(dir.resolve("out"));
            c.fail("maint 안내: 일정 " + scheduled + ", 다시 켜도 그대로 " + kept + ", 안내만 바꿈 " + changed + ", 끄면 지움 "
                    + cleared + ", 일반 문구 " + plainOk + ", 사이트의 안내 " + customOk + ", --until 있으면 경고 없음 "
                    + noWarning + ", 없으면 경고 " + warned);
        }
        c.delete(dir);
    }

    private int runMaint(BoxPath dir, String action, String... args) {
        List<String> command = new ArrayList<>(List.of(c.src("infra/server/tools/maint").toString(), action, SITE));
        command.addAll(List.of(args));
        return c.proc(command)
                .env(c.pathWith(dir.resolve("bin")))
                .env("KASL_SERVICE_USER", userName())
                .env("KASL_SRV_ROOT", dir.resolve("srv")
                        .toString())
                .env("KASL_CONF_ROOT", dir.resolve("conf")
                        .toString())
                .via(c.io(BoxIo.NONE.bothTo(dir.resolve("out"))))
                .run()
                .exitCode();
    }

    private void expectCmd(BoxPath cmd, String name, int expected, String label, String... args) {
        c.delete(cmd.resolve("podman.args"));
        List<String> command = new ArrayList<>(List.of(c.src("infra/server/tools/kasl-cmd").toString(), SITE, name));
        command.addAll(List.of(args));
        BoxPath out = cmd.resolve("out");
        int code = c.proc(command)
                .env(c.pathWith(cmd.resolve("bin")))
                .env("KASL_SERVICE_USER", userName())
                .env("XDG_CONFIG_HOME", cmd.resolve("xdg")
                        .toString())
                .env("KASL_SRV_ROOT", cmd.resolve("srv")
                        .toString())
                .env("KASL_CONF_ROOT", cmd.resolve("conf")
                        .toString())
                .env("KASL_FAKE_PODMAN_ARGS", cmd.resolve("podman.args")
                        .toString())
                .via(c.io(BoxIo.NONE.bothTo(out)))
                .run()
                .exitCode();
        if (code != expected) {
            c.cat(out);
            c.fail("kasl-cmd " + name + " " + label + ": 종료 코드 " + code + " (기대 " + expected + ")");
        }
    }

    /** 실행 중인 작업을 묻는 곳이 "읽지 못함"(종료 코드 3)을 "없다"로 삼키지 않는지 (common.sh의 kasl_status_running). */
    private void swallowedRunning() {
        List<Path> files = new ArrayList<>();
        files.addAll(Checker.list(root.resolve("infra/server/tools")));
        files.addAll(Checker.list(root.resolve("infra/server/host")));
        files.add(root.resolve("infra/server/restore"));
        List<String> found = new ArrayList<>();
        for (Path file : files) {
            if (!Files.isRegularFile(file)) {
                continue;
            }
            List<String> lines = Checker.lines(file);
            for (int i = 0; i < lines.size(); i++) {
                if (SWALLOWED.matcher(lines.get(i))
                        .find()) {
                    found.add(file + ":" + (i + 1) + ":" + lines.get(i));
                }
            }
        }
        if (!found.isEmpty()) {
            found.forEach(c::say);
            c.fail("kasl_status_running의 실패를 || true로 삼키는 곳이 있습니다(읽지 못함을 실행 중 없음으로 읽습니다)");
        } else {
            c.say("kasl_status_running의 \"읽지 못함\"을 삼키는 호출이 없습니다");
        }
    }

    /**
     * kasl-install-site. 상대 경로는 서비스 사용자로 다시 실행하기 전에 절대 경로로 바꾼다(다시 실행하면 현재 폴더가 그 사용자의 홈으로 바뀐다). 서비스 사용자가 열 수 없는 배포 폴더는
     * 까닭을 알리고 아무것도 복사하지 않는다. 다른 서버의 정보인 {@code deploy/servers}는 서버에 남기지 않는다. 여기서는 비밀 값 확인(3단계)에서 멈추게 한다.
     */
    private void installSite() {
        BoxPath inst = work.resolve("install-site");
        c.delete(inst);
        c.mkdirs(inst.resolve("home"), inst.resolve("kasl/share"), inst.resolve("kasl/tools"),
                inst.resolve("kasl/deploy"),
                inst.resolve("conf"),
                inst.resolve("up/deploy/servers"), inst.resolve("up/locked/deploy"));
        for (String sub : List.of("uploads", "db", "backup", "logs/access", "status", "data", "replay", "export/audit",
                "export/host", "maint")) {
            c.mkdirs(inst.resolve("srv/" + SITE + "/" + sub));
        }
        c.write(inst.resolve("kasl/share/bootstrap.sql"), "");
        c.write(inst.resolve("up/deploy/site.conf"), "SITE=" + SITE + "\n");
        c.copy(inst.resolve("up/deploy/site.conf"), inst.resolve("up/locked/deploy/site.conf"));
        c.write(inst.resolve("up/deploy/servers/other.conf"), "SSH_HOST=10.88.9.1\n");
        c.write(inst.resolve("kasl/deploy/app.env.example"), "");
        c.write(inst.resolve("up/server.conf"), "R2_BACKUP_BUCKET=x\n");
        c.writeScript(inst.resolve("kasl/tools/kasl-secret"), "#!/bin/sh\nexit 1\n");
        runInstall(inst, "--deploy-dir", "deploy", "--server-conf", "./server.conf");
        BoxPath conf = inst.resolve("conf/" + SITE);
        if (c.sameContent(inst.resolve("up/deploy/site.conf"), conf.resolve("deploy/site.conf"))
                && c.sameContent(inst.resolve("up/server.conf"), conf.resolve("server.conf"))) {
            c.say("kasl-install-site: 상대 경로(deploy, ./server.conf)를 홈으로 옮겨 간 뒤에도 같은 파일로 읽습니다");
        } else {
            c.cat(inst.resolve("out"));
            c.fail("kasl-install-site: 상대 경로로 준 배포 폴더·server.conf를 읽지 못했습니다");
        }
        if (c.exists(conf.resolve("deploy/servers"))) {
            c.fail("kasl-install-site: 운영자 PC의 서버 파일(deploy/servers)을 서버에 남겼습니다");
        } else {
            c.say("kasl-install-site: 운영자 PC의 서버 파일(deploy/servers)은 서버에 남기지 않습니다");
        }
        if (!root0) {
            c.delete(conf.resolve("deploy"));
            c.chmod(inst.resolve("up/locked"), "000");
            int code = runInstall(inst, "--deploy-dir", "locked/deploy");
            c.chmod(inst.resolve("up/locked"), "750");
            if (code != 0 && !c.exists(conf.resolve("deploy")) && c.contains(inst.resolve("out"),
                    "열 수 없는 곳에 있습니다")) {
                c.say("kasl-install-site: 서비스 사용자가 열 수 없는 배포 폴더는 까닭을 알리고 멈춥니다");
            } else {
                c.cat(inst.resolve("out"));
                c.fail("kasl-install-site: 열 수 없는 배포 폴더를 알리지 않았습니다(종료 코드 " + code + ")");
            }
        }
        installSiteFileKinds(inst);
        installSiteBackupTarget(inst);
        c.delete(inst);
    }

    /**
     * kasl-install-site가 받는 파일의 종류. 서비스 사용자의 권한으로 복사하므로 심볼릭 링크를 따라가면 그 사용자만 읽을 수 있는 파일이 배포 설정에 들어간다. 원본이 아니라 옮긴 사본을 보므로
     * 복사하는 순간에 바꿔도 걸린다. 거부하면 지금 쓰는 배포 설정은 그대로다.
     */
    private void installSiteFileKinds(BoxPath inst) {
        BoxPath up = inst.resolve("up");
        BoxPath conf = inst.resolve("conf/" + SITE);
        BoxPath secret = inst.resolve("private/secret");
        c.write(secret, RenderChecks.PRIVATE_MARK + "\n");
        runInstall(inst, "--deploy-dir", "deploy", "--server-conf", "server.conf");
        BoxPath page = up.resolve("deploy/maintenance.html");

        c.symlink(page, secret.toString());
        expectInstallRejected(inst, "심볼릭 링크가 든 배포 폴더", "--deploy-dir", "deploy");
        c.delete(page);
        c.symlink(up.resolve("deploy/more"), inst.resolve("private")
                .toString());
        expectInstallRejected(inst, "폴더를 가리키는 링크가 든 배포 폴더", "--deploy-dir", "deploy");
        c.delete(up.resolve("deploy/more"));
        c.runQuiet(c.linuxProc("mkfifo", page.toString()));
        expectInstallRejected(inst, "FIFO가 든 배포 폴더", "--deploy-dir", "deploy");
        c.delete(page);
        c.symlink(up.resolve("linked"), up.resolve("deploy")
                .toString());
        expectInstallRejected(inst, "링크인 배포 폴더", "--deploy-dir", "linked/");
        c.symlink(up.resolve("linked.conf"), secret.toString());
        expectInstallRejected(inst, "링크인 server.conf", "--server-conf", "linked.conf");
        expectInstallRejected(inst, "장치 파일인 server.conf", "--server-conf", "/dev/null");
        // 검사와 복사 사이의 바꿔치기: 복사하기 직전에 링크로 바꾸는 가짜 cp
        c.write(page, "<!-- kasl:schedule -->\n");
        c.writeScript(inst.resolve("bin/cp"), "#!/bin/sh\nln -sfn '" + secret + "' '" + page
                + "'\nexec /usr/bin/cp \"$@\"\n");
        expectInstallRejected(inst, "복사하기 직전에 링크로 바뀐 파일", "--deploy-dir", "deploy");
        c.delete(inst.resolve("bin/cp"));

        // 사이트가 고친 안내 화면(일반 파일)은 그대로 옮긴다
        c.delete(page);
        c.write(page, "<!-- kasl:schedule -->\n");
        runInstall(inst, "--deploy-dir", "deploy/", "--server-conf", "server.conf");
        if (!c.sameContent(page, conf.resolve("deploy/maintenance.html"))
                || !"600".equals(c.mode(conf.resolve("server.conf")))) {
            c.cat(inst.resolve("out"));
            c.fail("kasl-install-site: 일반 파일인 안내 화면을 옮기지 않았거나 server.conf의 권한이 0600이 아닙니다");
        }
        c.say("kasl-install-site: 심볼릭 링크·FIFO·장치 파일을 거부하고 지금 쓰는 배포 설정을 그대로 둡니다");
    }

    /**
     * kasl-install-site에 준 server.conf의 백업 저장소가 지금 값과 다르면 알린다. 저장소를 교체한 뒤 옛 사본으로 설치하면 백업이 이전 저장소로 되돌아간다. 같은 값이면 알리지 않고,
     * 지금 파일에 틀린 줄이 있어도 새 파일로 바꾼다.
     */
    private void installSiteBackupTarget(BoxPath inst) {
        BoxPath given = inst.resolve("up/server.conf");
        BoxPath current = inst.resolve("conf/" + SITE + "/server.conf");
        BoxPath out = inst.resolve("out");
        c.write(given, "R2_BACKUP_BUCKET=x\nRESTIC_REPO_PREFIX=repo-new\n");
        runInstall(inst, "--deploy-dir", "deploy", "--server-conf", "server.conf");
        runInstall(inst, "--deploy-dir", "deploy", "--server-conf", "server.conf");
        boolean quiet = !c.contains(out, "백업 저장소가 변경됩니다");
        c.write(current, "틀린 줄\nR2_BACKUP_BUCKET=x\nRESTIC_REPO_PREFIX=repo-new\n");
        c.write(given, "R2_BACKUP_BUCKET=x\nRESTIC_REPO_PREFIX=repo-old\n");
        runInstall(inst, "--deploy-dir", "deploy", "--server-conf", "server.conf");
        if (!quiet || !c.contains(out, "RESTIC_REPO_PREFIX: repo-new → repo-old") || !c.sameContent(given, current)) {
            c.cat(out);
            c.fail("kasl-install-site: 백업 저장소가 바뀌는 server.conf를 알리지 않았거나, 같은 값인데 알렸거나, 새 파일로 바꾸지 않았습니다");
        }
        c.say("kasl-install-site: server.conf의 백업 저장소가 지금 값과 다르면 바꾸기 전에 알립니다");
    }

    private void expectInstallRejected(BoxPath inst, String what, String... args) {
        BoxPath conf = inst.resolve("conf/" + SITE);
        int code = runInstall(inst, args);
        BoxPath out = inst.resolve("out");
        boolean leaked = c.contains(out, RenderChecks.PRIVATE_MARK) || c.walkFiles(conf)
                .stream()
                .anyMatch(file -> c.contains(file, RenderChecks.PRIVATE_MARK));
        boolean kept = c.exists(conf.resolve("deploy/site.conf")) && !c.exists(conf.resolve("deploy/maintenance.html"))
                && c.sameContent(inst.resolve("up/server.conf"), conf.resolve("server.conf"))
                && !c.exists(conf.resolve("deploy.new")) && !c.exists(conf.resolve("server.conf.new"));
        if (code == 0 || leaked || !kept || !c.contains(out, "일반 파일")) {
            c.cat(out);
            c.fail("kasl-install-site: " + what + " → 거부하지 않았거나, 까닭을 알리지 않았거나, 배포 설정이 바뀌었습니다(종료 코드 "
                    + code + (leaked ? ", 파일 내용이 옮겨졌습니다" : "") + ")");
        }
    }

    private int runInstall(BoxPath inst, String... args) {
        List<String> command = new ArrayList<>(List.of(c.src("infra/server/tools/kasl-install-site").toString(), SITE));
        command.addAll(List.of(args));
        return c.proc(BoxIo.NONE.in(inst.resolve("up"))
                .bothTo(inst.resolve("out")), command)
                .env(c.pathWith(inst.resolve("bin")))
                .env("HOME", inst.resolve("home")
                        .toString())
                .env("KASL_HOME", inst.resolve("kasl")
                        .toString())
                .env("KASL_SERVICE_USER", userName())
                .env("KASL_SRV_ROOT", inst.resolve("srv")
                        .toString())
                .env("KASL_CONF_ROOT", inst.resolve("conf")
                        .toString())
                .run()
                .exitCode();
    }

    /** restore recover: 중간에 실패하면 꺼낸 덤프·파일 사본을 남기지 않고 지금 상태를 알린다. */
    private void restore() {
        BoxPath rest = work.resolve("restore");
        c.delete(rest);
        c.mkdirs(rest.resolve("bin"), rest.resolve("srv/" + SITE));
        c.writeScript(rest.resolve("bin/podman"), """
                #!/bin/sh
                # 가짜 podman: secret은 있다고 답하고(물어본 이름을 남긴다), restic 복원은 덤프를 꺼내다가 실패한 것처럼 합니다
                case "$1" in
                    secret) printf '%s\\n' "$*" >>"$KASL_FAKE_CALLS" ;;
                    run)
                        printf '%s\\n' "$*" >>"$KASL_FAKE_CALLS"
                        case "$*" in *' --interactive '*) cat >"$KASL_FAKE_CALLS.stdin" ;; esac
                        mkdir -p "$KASL_FAKE_RESTORE_DATA/data/db"
                        printf 'personal data\\n' >"$KASL_FAKE_RESTORE_DATA/data/db/partial.dump"
                        exit 1
                        ;;
                esac
                exit 0
                """);
        // 아웃바운드 프록시는 떠 있다고 답한다: 없으면 백업을 꺼내기 전에 멈춘다
        c.writeScript(rest.resolve("bin/systemctl"), "#!/bin/sh\nexit 0\n");
        BoxPath data = rest.resolve("srv/" + SITE + "/backup/restore/data");
        BoxPath out = rest.resolve("out");
        BoxPath calls = rest.resolve("calls");
        int code = recover(rest, data, "", out, calls);
        if (code != 0 && !c.exists(data) && c.contains(out, "단계에서 실패했습니다")) {
            c.say("restore recover: 실패 뒤 중간 산출물을 지우고 상태를 알림");
        } else {
            c.cat(out);
            c.fail("restore recover: 실패 뒤 중간 산출물이 남았거나 안내가 없습니다(종료 코드 " + code + ")");
        }
        oldRepository(rest, data);
        restoreStopsBothApps(rest);
        c.delete(rest);
    }

    /** 이전 저장소에서 꺼낼 때: 접두어와 암호를 그 실행에만 쓰고, 암호는 인자·출력·기록에 나오지 않는다. */
    private void oldRepository(BoxPath rest, BoxPath data) {
        BoxPath out = rest.resolve("old-out");
        BoxPath calls = rest.resolve("old-calls");
        BoxPath empty = rest.resolve("empty-out");
        String typed = "typed-at-the-prompt";
        recover(rest, data, typed + "\n", out, calls, "--repo-prefix", "repo-old", "--ask-restic-password");
        boolean used = c.contains(calls, "/repo-old ") && c.contains(calls, "RESTIC_PASSWORD_FILE=/tmp/restic-password")
                && c.lines(rest.resolve("old-calls.stdin"))
                        .equals(List.of(typed));
        boolean hidden = !c.contains(calls, typed) && !c.contains(out, typed)
                && !c.contains(calls, SITE + ".backup.restic-password");
        int withoutPassword = recover(rest, data, "", empty, rest.resolve("empty-calls"), "--ask-restic-password");
        if (used && hidden && withoutPassword != 0 && c.contains(empty, "restic 암호를 받지 못했습니다")) {
            c.say("restore recover: 이전 저장소의 접두어와 암호를 그 실행에만 쓰고, 암호를 인자와 출력에 남기지 않습니다");
        } else {
            c.cat(out);
            c.cat(empty);
            c.fail("restore recover: 이전 저장소의 접두어·암호를 쓰지 않았거나 암호가 인자·출력에 나왔습니다");
        }
    }

    private int recover(BoxPath rest, BoxPath data, String input, BoxPath out, BoxPath calls, String... options) {
        List<String> command = new ArrayList<>(
                List.of(c.src("infra/server/restore").toString(), "recover", SITE, "--reason", "검사"));
        command.addAll(List.of(options));
        return c.proc(command.toArray(String[]::new))
                .env(c.pathWith(rest.resolve("bin")))
                .env("KASL_SERVICE_USER", userName())
                .env("KASL_SRV_ROOT", rest.resolve("srv")
                        .toString())
                .env("KASL_FAKE_RESTORE_DATA", data.toString())
                .env("KASL_FAKE_CALLS", calls.toString())
                .stdin(input)
                .via(c.io(BoxIo.NONE.bothTo(out)))
                .run()
                .exitCode();
    }

    /** restore recover: 무중단 배포이면 DB를 비우기 전에 두 색을 모두 중지한다. 복원 전 덤프를 실패시켜 DB를 비우기 직전에 끝낸다. */
    private void restoreStopsBothApps(BoxPath rest) {
        BoxPath state = rest.resolve("conf/" + SITE + "/state");
        c.mkdirs(state, rest.resolve("srv/" + SITE + "/maint"), rest.resolve("conf/" + SITE + "/deploy"));
        for (String name : List.of("deploy/site.conf", "server.conf")) {
            c.copy(siteFile(name), rest.resolve("conf/" + SITE + "/" + name));
        }
        c.write(state.resolve("slot-images.env"), "IMAGE_BLUE=a:1\nIMAGE_GREEN=a:2\n");
        c.writeScript(rest.resolve("bin/podman"), """
                #!/bin/sh
                case "$1" in
                    run)
                        mkdir -p "$KASL_FAKE_RESTORE_DATA/data/db"
                        : >"$KASL_FAKE_RESTORE_DATA/data/db/@SITE@-1.dump"
                        ;;
                    exec) echo 1 ;;
                esac
                exit 0
                """.replace("@SITE@", SITE));
        c.writeScript(rest.resolve("bin/logger"), "#!/bin/sh\nexit 0\n");
        c.writeScript(rest.resolve("bin/systemctl"), """
                #!/bin/sh
                printf '%s\\n' "$*" >>"$KASL_FAKE_LOG"
                case "$*" in *predeploy-dump*) exit 1 ;; esac
                """);
        BoxPath log = rest.resolve("systemctl.log");
        BoxPath out = rest.resolve("out");
        int code = c.proc(c.src("infra/server/restore").toString(), "recover", SITE, "--reason", "검사")
                .env(c.pathWith(rest.resolve("bin")))
                .env("KASL_SERVICE_USER", userName())
                .env("KASL_SRV_ROOT", rest.resolve("srv")
                        .toString())
                .env("KASL_CONF_ROOT", rest.resolve("conf")
                        .toString())
                .env("KASL_FAKE_LOG", log.toString())
                .env("KASL_FAKE_RESTORE_DATA", rest.resolve("srv/" + SITE + "/backup/restore/data")
                        .toString())
                .via(c.io(BoxIo.NONE.bothTo(out)))
                .run()
                .exitCode();
        if (code != 0 && c.contains(out, "복원 전 덤프에 실패했습니다")
                && c.hasLine(log, "--user stop " + SITE + "-app-blue.service")
                && c.hasLine(log, "--user stop " + SITE + "-app-green.service")) {
            c.say("restore recover: 무중단 배포이면 DB를 비우기 전에 두 색의 앱을 모두 중지합니다");
        } else {
            c.cat(out);
            c.fail("restore recover: 무중단 배포의 두 앱을 모두 중지하지 않습니다(종료 코드 " + code + ")");
        }
    }
}
