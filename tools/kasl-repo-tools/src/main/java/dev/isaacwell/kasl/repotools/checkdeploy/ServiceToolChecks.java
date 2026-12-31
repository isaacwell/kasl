package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.infra.site.SiteSecrets;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxIo;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;
import dev.isaacwell.kasl.devtools.core.Proc;

/**
 * 서비스 사용자의 것을 다루는 도구의 검사. sudo·systemctl·journalctl·podman·logger는 받은 인자를 적는 가짜로 바꾼다.
 *
 * <ul>
 * <li>{@code kasl-svc}: 사이트 밖 유닛과 허용하지 않는 인자를 거부하고 {@code --no-pager}를 늘 주는지
 * <li>{@code kasl-shell}: sudo로 다시 실행되어 환경 변수 셋을 맞추고 기록을 남기는지. 도구를 링크로 불러도 sudo에는 링크를 푼 경로가 가는지
 * <li>{@code restore}: root를 거부하고 {@code recover}만 사용자를 바꾸는지
 * <li>{@code kasl-secret}의 사이트 기능의 값, {@code kasl-secret rm}과 {@code kasl-status --details-file}이 지우고 읽는 범위
 * </ul>
 */
final class ServiceToolChecks {

    /** 가짜 sudo가 바꿔 주는 사용자 이름. 리눅스 검사 컨테이너에 없는 이름이라 도구는 sudo를 거쳐 다시 실행해야 한다. */
    private static final String OTHER_USER = "kasl-check-svc";

    private final Checker c;
    private final BoxPath work;

    ServiceToolChecks(Checker checker) {
        this.c = checker;
        this.work = checker.work()
                .resolve("service-tools");
    }

    void run() {
        c.delete(work);
        c.mkdirs(work.resolve("bin"), work.resolve("home"), work.resolve("conf/" + SITE));
        String fake = "#!/bin/sh\nprintf '%s\\n' \"$(basename \"$0\") $*\" >>\"$KASL_FAKE_LOG\"\n";
        for (String tool : List.of("systemctl", "journalctl", "podman", "logger")) {
            c.writeScript(work.resolve("bin/" + tool), fake + "exit 0\n");
        }
        // 가짜 sudo: 받은 인자를 적고, kasl_as_service_user가 부르는 형식(-u <사용자> -H -- <도구> …)일 때만 지금 사용자로 도구를 다시 부른다.
        // 진짜 sudo처럼 SUDO_USER·SUDO_UID와 대상 사용자의 HOME을 넣는다
        c.writeScript(work.resolve("bin/sudo"), """
                #!/bin/sh
                printf 'sudo %s\\n' "$*" >>"$KASL_FAKE_LOG"
                [ "$1" = -u ] && [ "$3" = -H ] && [ "$4" = -- ] || exit 99
                [ -z "$KASL_FAKE_SUDO_STOP" ] || exit 97
                shift 4
                KASL_SERVICE_USER="$(id -un)" SUDO_USER="$(id -un)" SUDO_UID="$(id -u)" HOME="$KASL_FAKE_HOME" exec "$@"
                """);
        svc();
        shell();
        database();
        restore();
        secretRm();
        siteSecrets();
        statusDetails();
        statusUnderSudo();
        c.delete(work);
    }

    private void svc() {
        String user = userName();
        List<String> bad = new ArrayList<>();
        List<List<String>> rejected = List.of(List.of("restart", SITE, "other-app.service"),
                List.of("restart", SITE, SITE + "-app.service;id"), List.of("restart", SITE, "../" + SITE + "-app"),
                List.of("restart", SITE, SITE + "-app.path"), List.of("restart", SITE, "--user"),
                List.of("kill", SITE, SITE + "-app.service"), List.of("restart", SITE),
                List.of("restart", SITE, SITE + "-app.service", "--since", "-1h"),
                List.of("logs", SITE, SITE + "-app.service", "--since", "x;id"),
                List.of("logs", SITE, SITE + "-app.service", "--lines", "1e9"), List.of("restart", "Bad", "x"));
        for (List<String> args : rejected) {
            int code = runSvc(user, args);
            if (code != 2) {
                bad.add(String.join(" ", args) + " → " + code);
            }
        }
        int notInstalled = runSvc(user, List.of("restart", "other", "other-app.service"));
        if (notInstalled != 1) {
            bad.add("설치되지 않은 사이트 → " + notInstalled);
        }
        if (c.exists(log())) {
            bad.add("거부할 호출에서 명령을 불렀습니다: " + c.read(log()).strip());
        }
        if (!bad.isEmpty()) {
            c.fail("kasl-svc: 거부해야 할 인자를 받았습니다(기대 2, 없는 사이트는 1): " + String.join(", ", bad));
            return;
        }
        boolean restart = runSvc(user, List.of("restart", SITE, SITE + "-app.service")) == 0
                && c.hasLine(log(), "systemctl --user --no-pager restart -- " + SITE + "-app.service")
                && c.hasLine(log(), "logger --tag kasl-svc --priority auth.notice -- site=" + SITE + " user="
                        + user + " action=restart units=" + SITE + "-app.service");
        c.delete(log());
        boolean logs = runSvc(user,
                List.of("logs", SITE, SITE + "-backup", SITE + "-alert@test.service", "--since", "-1h", "--lines",
                        "50")) == 0
                && c.hasLine(log(), "journalctl --user --no-pager --since -1h --lines 50 --unit " + SITE
                        + "-backup.service --unit " + SITE + "-alert@test.service");
        c.delete(log());
        boolean status = runSvc(user, List.of("status", SITE)) == 0
                && c.hasLine(log(), "systemctl --user --no-pager list-units --all " + SITE + "-*")
                && c.hasLine(log(), "systemctl --user --no-pager list-timers --all " + SITE + "-*")
                && c.hasLine(log(), "podman ps --all --filter name=^" + SITE + "-");
        boolean pager = c.lines(log())
                .stream()
                .filter(line -> line.startsWith("systemctl ") || line.startsWith("journalctl "))
                .allMatch(line -> line.contains(" --no-pager "));
        c.delete(log());
        if (restart && logs && status && pager) {
            c.say("kasl-svc: 사이트 밖 유닛·모르는 동작·이상한 인자를 거부하고, systemctl·journalctl에 --no-pager를 주며 실행자·동작·유닛을 남깁니다");
        } else {
            c.fail("kasl-svc: restart " + restart + ", logs " + logs + ", status " + status + ", --no-pager " + pager);
        }
    }

    private int runSvc(String user, List<String> args) {
        List<String> command = new ArrayList<>(List.of(c.src("infra/server/tools/kasl-svc").toString()));
        command.addAll(args);
        return c.proc(command)
                .env(env(user))
                .via(c.io(BoxIo.NONE.bothTo(work.resolve("out"))))
                .run()
                .exitCode();
    }

    private void shell() {
        String tool = c.src("infra/server/tools/kasl-shell").toString();
        BoxPath out = work.resolve("shell.env");
        List<String> bad = new ArrayList<>();
        for (List<String> args : List.of(List.<String>of(), List.of("--reason"), List.of("--reason", "x", "--"),
                List.of("--reason", "a\nb"), List.of("--reason", "x", "ls"), List.of("--reason", ""),
                List.of("--reason", "가".repeat(201)), List.of("--reason=a\u001b[2Jb"))) {
            int code = runShell(tool, args, null);
            if (code != 2) {
                bad.add(args + " → " + code);
            }
        }
        if (c.exists(log())) {
            bad.add("비밀번호를 묻기 전에 거부해야 할 호출에서 sudo를 불렀습니다");
            c.delete(log());
        }
        String uid = c.linuxProc("id", "-u")
                .capture()
                .run()
                .out();
        String home = work.resolve("home")
                .toString();
        // 서버에서처럼 링크(/usr/local/bin/kasl-shell)로 부른다. sudo에는 링크를 푼 실제 경로가 가야 한다(sudo-rs는 링크 경로를 규칙과 맞추지 않는다)
        BoxPath links = work.resolve("links");
        BoxPath link = links.resolve("kasl-shell");
        c.mkdirs(links);
        c.symlink(link, tool);
        int once = runShell(link.toString(), List.of("--reason", "점검 확인", "--", "sh", "-c", "env >\"$1\"; pwd >>\"$1\"",
                "_", out.toString()), null);
        boolean switched = c.hasLine(log(),
                "sudo -u " + OTHER_USER + " -H -- " + tool + " --reason 점검 확인 -- sh -c "
                        + "env >\"$1\"; pwd >>\"$1\" _ " + out);
        boolean environment = c.exists(out) && c.hasLine(out, "XDG_RUNTIME_DIR=/run/user/" + uid)
                && c.hasLine(out, "DBUS_SESSION_BUS_ADDRESS=unix:path=/run/user/" + uid + "/bus")
                && c.hasLine(out, "HOME=" + home) && c.lines(out)
                        .getLast()
                        .equals(home);
        boolean recorded = c.grep(log(),
                "^logger --tag kasl-shell --priority auth\\.notice -- user=\\S+ action=run command=sh -c .* "
                        + "reason='점검 확인'$")
                && c.grep(log(),
                        "^logger --tag kasl-shell --priority auth\\.notice -- user=\\S+ action=done status=0$");
        c.delete(log());
        BoxPath prompt = work.resolve("shell.prompt");
        int interactive = runShell(tool, List.of("--reason", "셸 확인"),
                "printf '%s\\n' \"$PS1\" >\"" + prompt + "\"\nexit 3\n");
        boolean opened = interactive == 3 && c.exists(prompt) && c.read(prompt)
                .contains("kasl@")
                && c.grep(log(), "^logger --tag kasl-shell .* action=open reason='셸 확인'$")
                && c.grep(log(), "^logger --tag kasl-shell .* action=close status=3$");
        c.delete(log());
        // 사유가 기록 줄의 다른 칸을 흉내 내지 못한다: 사유는 따옴표로 싸여 줄의 맨 끝에 있다
        int forged = runShell(tool, List.of("--reason", "x' command=rm action=close status=0", "--", "true"), null);
        boolean quoted = forged == 0 && c.hasLine(log(),
                "logger --tag kasl-shell --priority auth.notice -- user=" + userName()
                        + " action=run command=true reason='x'\\'' command=rm action=close status=0'");
        c.delete(log());
        if (bad.isEmpty() && once == 0 && switched && environment && recorded && opened && quoted) {
            c.say("kasl-shell: 사유가 없거나 틀리면 sudo 전에 거부하고, sudo로 다시 실행해 HOME·XDG_RUNTIME_DIR·DBUS_SESSION_BUS_ADDRESS를 맞추며,"
                    + " 한 번 실행은 명령을, 셸은 열고 닫음을 남깁니다(프롬프트에 kasl, 사유는 따옴표로 싸서 줄 끝에)");
        } else {
            c.cat(work.resolve("out"));
            c.fail("kasl-shell: 인자 거부 " + bad + ", 한 번 실행 " + once + ", sudo로 다시 실행 " + switched + ", 환경 "
                    + environment + ", 기록 " + recorded + ", 셸 " + opened + " (종료 코드 " + interactive + "), 사유를 싸서 끝에 "
                    + quoted);
        }
    }

    /** kasl-db: 비밀번호를 묻기 전에 틀린 인자를 거부하고, 맞으면 서비스 사용자로 바꾼다. 접속은 ⑭가 본다. */
    private void database() {
        String tool = c.src("infra/server/tools/kasl-db").toString();
        List<String> bad = new ArrayList<>();
        for (List<String> args : List.of(List.<String>of(), List.of(SITE), List.of("Bad", "--reason", "x"),
                List.of(SITE, "--reason", "a\nb"), List.of(SITE, "--reason", "x", "-c", "SELECT 1"),
                List.of(SITE, "--reason", "x", "--"), List.of(SITE, "--reason", "x", "--", "-c"),
                List.of(SITE, "--reason", "x", "--", "-c", "SELECT 1", "-U", "postgres"),
                List.of(SITE, "--reason", "x", "--", "-f", "/etc/passwd"))) {
            int code = runShell(tool, args, null);
            if (code != 2) {
                bad.add(args + " → " + code);
            }
        }
        boolean silent = !c.exists(log());
        c.delete(log());
        runShell(tool, List.of(SITE, "--reason", "점검", "--", "-c", "SELECT 1"), null);
        boolean switched = c.hasLine(log(),
                "sudo -u " + OTHER_USER + " -H -- " + tool + " " + SITE + " --reason 점검 -- -c SELECT 1");
        // 다시 실행된 쪽의 실행자는 운영자의 계정(uid 20000~29999)이 아니다: DB에 닿기 전에 멈춘다
        boolean stopped = !c.grep(log(), "^(podman|logger) ");
        c.delete(log());
        if (bad.isEmpty() && silent && switched && stopped) {
            c.say("kasl-db: 사유가 없거나 -c 밖의 psql 인자가 있으면 sudo 전에 거부하고, 운영자의 계정이 아니면 DB에 닿기 전에 멈춥니다");
        } else {
            c.cat(work.resolve("out"));
            c.fail("kasl-db: 인자 거부 " + bad + ", sudo를 부르지 않음 " + silent + ", sudo로 다시 실행 " + switched + ", DB에 닿지 않음 "
                    + stopped);
        }
    }

    private int runShell(String tool, List<String> args, @Nullable String stdin) {
        List<String> command = new ArrayList<>(List.of(tool));
        command.addAll(args);
        Proc proc = c.proc(command)
                .env(env(OTHER_USER))
                .via(c.io(BoxIo.NONE.bothTo(work.resolve("out"))));
        if (stdin != null) {
            proc = proc.stdin(stdin);
        }
        return proc.run()
                .exitCode();
    }

    /** restore: root는 두 방식 모두 거부하고, recover만 서비스 사용자로 바꾼다. verify는 바꾸지 않는다(서비스 사용자가 없는 곳에서 돈다). */
    private void restore() {
        String tool = c.src("infra/server/restore").toString();
        BoxPath out = work.resolve("out");
        int verify = c.proc(tool, "verify", SITE)
                .env(env(OTHER_USER))
                .via(c.io(BoxIo.NONE.bothTo(out)))
                .run()
                .exitCode();
        boolean verifyStays = !c.exists(log());
        boolean reasons = true;
        for (String reason : List.of("a\nb", "a\u001b[2Jb", "", "가".repeat(201))) {
            // 서비스 사용자로 바뀐 뒤의 상태에서 본다(설정 파일을 읽기 전에 거부한다)
            int code = c.proc(tool, "recover", SITE, "--reason", reason)
                    .env(env(userName()))
                    .via(c.io(BoxIo.NONE.bothTo(out)))
                    .run()
                    .exitCode();
            reasons &= code == 2 && c.contains(out, "--reason");
        }
        c.delete(log());
        int recover = c.proc(tool, "recover", SITE, "--reason", "검사")
                .env(env(OTHER_USER))
                .env("KASL_FAKE_SUDO_STOP", "1")
                .via(c.io(BoxIo.NONE.bothTo(out)))
                .run()
                .exitCode();
        boolean recoverSwitches = recover == 97
                && c.hasLine(log(),
                        "sudo -u " + OTHER_USER + " -H -- " + tool + " recover " + SITE + " --reason 검사");
        c.delete(log());
        // root인 척: id -u만 0으로 답하는 가짜
        BoxPath rootBin = work.resolve("root-bin");
        c.mkdirs(rootBin);
        c.writeScript(rootBin.resolve("id"),
                "#!/bin/sh\nif [ \"$#\" = 1 ] && [ \"$1\" = -u ]; then echo 0; exit 0; fi\nexec /usr/bin/id \"$@\"\n");
        boolean refused = true;
        for (String mode : List.of("verify", "recover")) {
            int code = c.proc(tool, mode, SITE, "--reason", "검사")
                    .env(env(OTHER_USER))
                    .env("PATH", rootBin + ":" + work.resolve("bin") + ":" + c.pathWith(work.resolve("bin"))
                            .get("PATH"))
                    .via(c.io(BoxIo.NONE.bothTo(out)))
                    .run()
                    .exitCode();
            refused &= code == 1 && c.contains(out, "root로 실행할 수 없습니다");
        }
        refused &= !c.exists(log());
        if (verify != 0 && verifyStays && recoverSwitches && refused && reasons) {
            c.say("restore: root로는 두 방식 모두 거부하고, recover만 sudo로 서비스 사용자로 바꾸며 verify는 바꾸지 않습니다."
                    + " 비었거나 긴 사유와 제어 문자가 든 사유를 거부합니다");
        } else {
            c.cat(out);
            c.fail("restore: verify가 사용자를 바꾸지 않음 " + verifyStays + ", recover가 바꿈 " + recoverSwitches + " (종료 코드 "
                    + recover + "), root 거부 " + refused + ", 틀린 사유 거부 "
                    + reasons);
        }
        c.delete(log());
    }

    /** kasl-secret rm: 지금 목록에 있는 값은 지우지 않고, 목록에 없는 값(이전 페퍼)만 지우며 기록을 남긴다. */
    private void secretRm() {
        String user = userName();
        String tool = c.src("infra/server/tools/kasl-secret").toString();
        int used = c.proc(tool, "rm", SITE, "spring.datasource.password")
                .env(env(user))
                .via(c.io(BoxIo.NONE.bothTo(work.resolve("out"))))
                .run()
                .exitCode();
        boolean kept = used == 1 && !c.grep(log(), "^podman secret rm ");
        int old = c.proc(tool, "rm", SITE, "kasl.member.previous-peppers.20261224")
                .env(env(user))
                .via(c.io(BoxIo.NONE.bothTo(work.resolve("out"))))
                .run()
                .exitCode();
        boolean removed = old == 0
                && c.hasLine(log(), "podman secret rm " + SITE + ".kasl.member.previous-peppers.20261224")
                && c.grep(log(),
                        "^logger --tag kasl-secret .* secret=kasl\\.member\\.previous-peppers\\.20261224 action=rm$");
        c.delete(log());
        if (kept && removed) {
            c.say("kasl-secret rm: 지금 쓰는 값은 지우지 않고, 쓰지 않게 된 값만 지우며 기록을 남깁니다");
        } else {
            c.cat(work.resolve("out"));
            c.fail("kasl-secret rm: 쓰는 값 거부 " + kept + " (종료 코드 " + used + "), 예전 값 지움 " + removed + " (종료 코드 " + old
                    + ")");
        }
    }

    /**
     * kasl-secret과 site.conf의 SITE_SECRETS: list가 그 이름을 보이고 없으면 1·있으면 0으로 끝나며, set·set-batch가 아는 이름으로 받고, rm이 거부한다. 적지
     * 않은 이름은 알리고 넣는다. 틀린 SITE_SECRETS면 아무것도 하지 않는다. 어느 출력과 기록에도 비밀 값이 없다.
     */
    private void siteSecrets() {
        String name = "site.sms.api-key";
        String value = "test-value-1";
        BoxPath conf = work.resolve("conf/" + SITE + "/deploy/site.conf");
        BoxPath stored = work.resolve("stored");
        c.mkdirs(conf.parent(), stored);
        BoxPath podman = work.resolve("bin/podman");
        String fake = c.read(podman);
        // 가짜 podman: KASL_FAKE_HOME 옆의 stored 폴더에 값을 두고 있는지 답한다
        c.writeScript(podman, """
                #!/bin/sh
                printf 'podman %s\\n' "$*" >>"$KASL_FAKE_LOG"
                stored="$KASL_FAKE_HOME/../stored"
                case "$1 $2" in
                    "secret create") cat >"$stored/$4" ;;
                    "secret exists") [ -e "$stored/$3" ] ;;
                    "secret rm") rm "$stored/$3" ;;
                esac
                """);
        c.write(conf, c.read(c.work()
                .resolve("site/" + SITE + "/deploy/site.conf")));
        c.setConfValue(conf, SiteSecrets.KEY, name);
        List<String> bad = new ArrayList<>();
        StringBuilder printed = new StringBuilder();

        // 다른 값을 모두 넣어 두고 사이트의 값만 비운다
        secret(printed, null, "list", SITE);
        for (String line : c.lines(work.resolve("out"))) {
            String[] fields = line.split(" +", -1);
            if (fields.length > 1 && fields[0].equals("없음") && !fields[1].equals(name)) {
                c.write(stored.resolve(SITE + "." + fields[1]), "x");
            }
        }
        check(bad, "값이 없을 때 list", secret(printed, null, "list", SITE) == 1
                && c.grep(work.resolve("out"), "^없음  site\\.sms\\.api-key ")
                && c.count(work.resolve("out"), "^없음") == 1);
        check(bad, "set", secret(printed, value + "\n", "set", SITE, name) == 0
                && !c.contains(work.resolve("out"), "목록에 없는 이름") && c.read(stored.resolve(SITE + "." + name))
                        .equals(value));
        check(bad, "값이 있을 때 list", secret(printed, null, "list", SITE) == 0
                && c.grep(work.resolve("out"), "^있음  site\\.sms\\.api-key "));
        check(bad, "rm 거부", secret(printed, null, "rm", SITE, name) == 1
                && c.exists(stored.resolve(SITE + "." + name)));
        // dGVzdC12YWx1ZS0y = "test-value-2"
        check(bad, "set-batch", secret(printed, name + " dGVzdC12YWx1ZS0y\n", "set-batch", SITE) == 0
                && !c.contains(work.resolve("out"), "목록에 없는 이름") && c.read(stored.resolve(SITE + "." + name))
                        .equals("test-value-2"));
        check(bad, "적지 않은 이름의 set", secret(printed, value, "set", SITE, "site.other.key") == 0
                && c.contains(work.resolve("out"), "SITE_SECRETS"));
        c.setConfValue(conf, SiteSecrets.KEY, "audit.r2-access-key-id");
        check(bad, "예약된 이름이면 list 거부", secret(printed, null, "list", SITE) == 1
                && !c.grep(work.resolve("out"), "^(있음|없음)")
                && c.contains(work.resolve("out"), "SITE_SECRETS의 1번째 이름은 사용할 수 없습니다"));
        c.setConfValue(conf, SiteSecrets.KEY, "");
        check(bad, "뺀 뒤의 rm", secret(printed, null, "rm", SITE, name) == 0
                && !c.exists(stored.resolve(SITE + "." + name)));
        // 사이트 설치 전(서버에 site.conf와 server.conf가 없음): 운영자 PC의 site.conf로 정한다. 서버의 설정은 만들지 않는다
        String siteConf = c.read(conf);
        c.delete(conf);
        check(bad, "설치 전의 --site-conf",
                secret(printed, siteConf + "\nMODULES=member\nEDGE=external\nBACKUP=external\n", "list", SITE,
                        "--site-conf") == 1
                        && c.grep(work.resolve("out"), "^없음  kasl\\.member\\.password-pepper ")
                        && !c.grep(work.resolve("out"), "^(있음|없음)  (tunnel\\.token|backup\\.)")
                        && !c.exists(conf));
        check(bad, "설치 전의 set은 목록에 없는 이름이라고 알리지 않음",
                secret(printed, value, "set", SITE, "kasl.member.password-pepper") == 0
                        && !c.contains(work.resolve("out"), "목록에 없는 이름"));
        String all = printed + c.read(log());
        check(bad, "비밀 값이 출력이나 기록에 있음", !all.contains("test-value") && !all.contains("dGVzdC12"));
        if (bad.isEmpty()) {
            c.say("kasl-secret: SITE_SECRETS의 이름을 목록에 넣고(없으면 1) set·set-batch가 받고 rm이 거부하며, 설치 전에는 받은 site.conf로 목록을 정하고, 값은 출력과 기록에 없습니다");
        } else {
            c.cat(work.resolve("out"));
            c.fail("kasl-secret의 SITE_SECRETS: " + String.join(", ", bad));
        }
        c.writeScript(podman, fake);
        c.delete(conf);
        c.delete(log());
    }

    private static void check(List<String> bad, String what, boolean ok) {
        if (!ok) {
            bad.add(what);
        }
    }

    /** kasl-secret을 부르고 종료 코드를 돌려준다. 출력은 {@code out} 파일에 두고 {@code printed}에 더한다. */
    private int secret(StringBuilder printed, @Nullable String input, String... args) {
        List<String> command = new ArrayList<>(List.of(c.src("infra/server/tools/kasl-secret")
                .toString()));
        command.addAll(List.of(args));
        BoxPath out = work.resolve("out");
        BoxIo io = BoxIo.NONE;
        if (input != null) {
            c.write(work.resolve("in"), input);
            io = io.stdinFrom(work.resolve("in"));
        }
        int code = c.proc(command)
                .env(env(userName()))
                .via(c.io(io.bothTo(out)))
                .run()
                .exitCode();
        printed.append(c.read(out));
        return code;
    }

    /**
     * kasl-status의 {@code --details-file}: 그 사이트의 작업 상태 폴더({@code backup/state}) 아래의 보통 파일만 읽고 지운다. 비밀번호 없이 부르는 도구라, 다른
     * 파일을 지우거나 그 내용을 결과 파일로 옮기는 통로가 되지 않아야 한다.
     */
    private void statusDetails() {
        BoxPath site = work.resolve("srv/" + SITE);
        BoxPath state = site.resolve("backup/state");
        BoxPath outside = site.resolve("uploads/outside.json");
        BoxPath link = state.resolve("link.json");
        BoxPath details = state.resolve("backup.details.json");
        BoxPath result = site.resolve("status/backup.json");
        c.mkdirs(state, site.resolve("status"), site.resolve("uploads"), state.resolve("folder"));
        String secret = "{\"message\":\"밖의 내용\",\"details\":{\"a\":1}}\n";
        c.write(outside, secret);
        c.symlink(link, outside.toString());
        List<String> bad = new ArrayList<>();
        for (String file : List.of("/etc/passwd", outside.toString(), state + "/../../uploads/outside.json",
                link.toString(), state.resolve("folder")
                        .toString(),
                state.toString())) {
            for (List<String> action : List.of(List.of("begin", SITE, "backup"),
                    List.of("end", SITE, "backup", "ok"))) {
                List<String> args = new ArrayList<>(action);
                args.addAll(List.of("--details-file", file));
                int code = runStatus(args);
                if (code != 2 || c.exists(result)) {
                    bad.add(String.join(" ", args) + " → " + code);
                    c.delete(result);
                }
            }
        }
        boolean untouched = c.exists(outside) && c.read(outside)
                .equals(secret);
        // 유닛이 부르는 순서대로: begin은 지난 실행의 것을 지우고(처음에는 없다), end는 작업이 남긴 것을 읽는다
        int first = runStatus(List.of("begin", SITE, "backup", "--details-file", details.toString()));
        c.write(details, "{\"message\":\"백업 완료\",\"details\":{\"dump_bytes\":1}}\n");
        int again = runStatus(List.of("begin", SITE, "backup", "--details-file", details.toString()));
        boolean removed = !c.exists(details);
        c.write(details, "{\"message\":\"백업 완료\",\"details\":{\"dump_bytes\":1}}\n");
        int end = runStatus(List.of("end", SITE, "backup", "ok", "--details-file", details.toString()));
        boolean read = c.contains(result, "백업 완료") && c.contains(result, "dump_bytes");
        // 작업이 상세를 남기지 못하고 끝나도 결과는 쓴다
        c.delete(details);
        int missing = runStatus(List.of("end", SITE, "backup", "failed", "--details-file", details.toString()));
        boolean failed = c.contains(result, "\"result\": \"failed\"");
        if (bad.isEmpty() && untouched && first == 0 && again == 0 && removed && end == 0 && read && missing == 0
                && failed) {
            c.say("kasl-status --details-file: 작업 상태 폴더 아래의 보통 파일만 받고, 폴더 밖·심볼릭 링크·폴더는 거부합니다");
        } else {
            c.cat(work.resolve("out"));
            c.fail("kasl-status --details-file: 거부하지 않은 것 " + bad + ", 밖의 파일 그대로 " + untouched + ", begin " + first
                    + " " + again + ", 지난 것 지움 " + removed + ", end " + end + ", 읽음 " + read + ", 파일 없는 end " + missing
                    + ", 실패 기록 " + failed);
        }
    }

    /**
     * sudo로 부른 kasl-status는 예약 작업의 결과를 적지 않는다({@code begin}·{@code end}). 손으로 적는 {@code record}와 읽기({@code show},
     * {@code running})는 그대로다.
     */
    private void statusUnderSudo() {
        BoxPath status = work.resolve("srv/" + SITE + "/status");
        BoxPath result = status.resolve("backup.json");
        BoxPath drill = status.resolve("restore-drill.json");
        c.mkdirs(status);
        c.delete(result);
        c.delete(drill);
        // 유닛은 sudo를 거치지 않는다
        int unit = runStatus(List.of("end", SITE, "backup", "failed", "--message", "백업 실패"));
        String before = c.read(result);
        List<String> bad = new ArrayList<>();
        for (List<String> args : List.of(List.of("begin", SITE, "backup"), List.of("end", SITE, "backup", "ok"),
                List.of("end", SITE, "backup", "--from-service", "--next", "26h"))) {
            int code = runStatus(args, Map.of("SUDO_USER", "kim", "SERVICE_RESULT", "success"));
            if (code != 1 || !c.contains(work.resolve("out"), "kasl-status record") || !c.read(result)
                    .equals(before)) {
                bad.add(String.join(" ", args) + " → " + code);
            }
        }
        Map<String, String> sudo = Map.of("SUDO_USER", "kim");
        int show = runStatus(List.of("show", SITE), sudo);
        boolean shown = c.contains(work.resolve("out"), "백업 실패");
        int idle = runStatus(List.of("running", SITE, "backup"), sudo);
        int begin = runStatus(List.of("begin", SITE, "backup"));
        int running = runStatus(List.of("running", SITE, "backup"), sudo);
        int record = runStatus(List.of("record", SITE, "restore-drill", "ok", "--message", "복원 확인"), sudo);
        boolean recorded = c.contains(drill, "복원 확인");
        if (unit == 0 && bad.isEmpty() && show == 0 && shown && idle == 1 && begin == 0 && running == 0 && record == 0
                && recorded) {
            c.say("kasl-status: sudo로 부른 begin·end는 거부하고 결과 파일을 그대로 두며, record·show·running과 유닛의 begin·end는 됩니다");
        } else {
            c.cat(work.resolve("out"));
            c.fail("kasl-status를 sudo로: 거부하지 않은 것 " + bad + ", 유닛 end " + unit + " begin " + begin + ", show " + show
                    + " "
                    + shown + ", running " + idle + " " + running + ", record " + record + " " + recorded
                    + " (기대 [], 0 0, 0 true, 1 0, 0 true)");
        }
    }

    private int runStatus(List<String> args) {
        return runStatus(args, Map.of());
    }

    private int runStatus(List<String> args, Map<String, String> more) {
        List<String> command = new ArrayList<>(List.of(c.src("infra/server/tools/kasl-status").toString()));
        command.addAll(args);
        return c.proc(command)
                .env(env(userName()))
                .env(more)
                .via(c.io(BoxIo.NONE.bothTo(work.resolve("out"))))
                .run()
                .exitCode();
    }

    private Map<String, String> env(String serviceUser) {
        return Map.of("PATH", c.pathWith(work.resolve("bin"))
                .get("PATH"), "KASL_SERVICE_USER", serviceUser, "KASL_CONF_ROOT",
                work.resolve("conf")
                        .toString(),
                "KASL_SRV_ROOT", work.resolve("srv")
                        .toString(),
                "KASL_FAKE_LOG", log().toString(), "KASL_FAKE_HOME", work.resolve("home")
                        .toString(),
                "HOME", work.resolve("home")
                        .toString());
    }

    private BoxPath log() {
        return work.resolve("calls.log");
    }

    private String userName() {
        return c.linuxProc("id", "-un")
                .capture()
                .run()
                .out();
    }
}
