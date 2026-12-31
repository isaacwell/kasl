package dev.isaacwell.kasl.repotools.checkdeploy;

import static dev.isaacwell.kasl.repotools.checkdeploy.Checker.SITE;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.repotools.linuxcheck.BoxPath;

/**
 * ⑪ {@code server-setup}과 {@code server-check}를 처음부터 끝까지 돌려 본다.
 *
 * <p>
 * 두 스크립트는 root로 {@code /etc}와 {@code /opt/kasl}에 쓰므로, 리눅스 검사 이미지로 띄우고 지우는 컨테이너 안에서 (컨테이너의) root로 돌린다. 네트워크가 없고, 호스트를
 * 바꾸는 명령(apt-get, systemctl, nft 등)은 가짜다. {@code sshd -t}의 결과는 파일로 정하고, 설정을 어떻게 읽었는지({@code sshd -T})와 {@code sudo -l}은
 * 진짜로 본다.
 * <ul>
 * <li>{@code server-setup}: 끝의 안내에 서버 별칭이 나오는지, sshd 설정이 검사에서 떨어지면 처음 설치면 지우고 다시 설치면 이전 파일로 되돌리는지
 * <li>{@code server-setup}: 들어올 수 있는 root 작업 운영자가 없으면 무엇도 바꾸기 전에 멈추는지, 그 운영자가 자기 계정으로 실행했을 때만 SSH를 좁히고 클라우드의 기본 계정을
 * 정리하는지, 다른 설정 파일이 KASL의 sshd 설정을 이기면 되돌리는지
 * <li>{@code server-setup}: 비상 접속(Lightsail)은 CA 파일이 있을 때만 넣고, 0.1.1에서 업그레이드해도 보안 키 운영자의 접속이 유지되는지, OTP를 확인하는 PAM 설정이
 * 다르면 되돌리는지, 첫 운영자가 OTP 방식이면 접속을 좁히기 전에 등록하는지
 * <li>{@code server-check}: 배포 설정이 있을 때, 없을 때, {@code /etc/kasl/setup.conf}에 틀린 줄이 있을 때 모두 마지막 절까지 가서 건수를 찍는지(중간에 멈추면 그
 * 뒤의 문제가 보이지 않는다)
 * </ul>
 */
final class ServerSetupChecks {

    /** 컨테이너 이름 접두어. */
    static final String CONTAINER_PREFIX = "kasl-dev-serversetup-";

    static final Pattern SUMMARY = Pattern.compile("^문제 [0-9]+건, 경고 [0-9]+건$");
    private static final String SSHD_CONF = "/etc/ssh/sshd_config.d/10-kasl.conf";

    /** 아무 일도 하지 않고 성공하는 가짜 명령. */
    private static final List<String> SILENT = List.of("apt-config", "systemctl", "systemd-tmpfiles", "nft",
            "ip", "ss", "wg", "swapon", "mkswap", "timedatectl", "sysctl", "freshclam",
            "clamdscan", "chronyc", "journalctl");

    /**
     * 컨테이너 안에서 도는 순서. 단계마다 출력을 {@code /lab/out/<단계>.log}, 종료 코드를 {@code .code}, 그때의 sshd 설정을 {@code .sshd}에 남긴다.
     */
    private static final String SCENARIO = """
            #!/bin/bash
            set -u
            export PATH="/lab/bin:$PATH"
            groupadd clamav
            useradd --system --gid clamav clamav
            mkdir -p /etc/ssh/sshd_config.d /etc/sudoers.d
            step() {
                local name="$1"
                shift
                "$@" >"/lab/out/$name.log" 2>&1
                printf '%s\\n' "$?" >"/lab/out/$name.code"
                if [ -e @SSHD_CONF@ ]; then cp @SSHD_CONF@ "/lab/out/$name.sshd"; fi
            }
            setup() {
                /src/server/server-setup --site @SITE@ --name prod-1 --production yes --size standard "$@"
            }
            ssh-keygen -A >/dev/null
            mkdir -p /run/sshd /home/ubuntu/.ssh
            id ubuntu >/dev/null 2>&1 || useradd --create-home ubuntu
            echo key >/home/ubuntu/.ssh/authorized_keys
            files() { find /etc /opt /usr/local -type f -exec sha256sum {} + | sort | sha256sum; }
            # 지원하지 않는 운영체제(os-release는 /usr/lib의 파일을 가리키는 링크)
            real_os="$(readlink -f /etc/os-release)"
            cp "$real_os" /lab/os-release
            sed -i 's/^VERSION_ID=.*/VERSION_ID="24.04"/' "$real_os"
            before="$(files)"
            step old-os setup --provider lightsail --wg-address 10.88.3.1
            if [ "$before" = "$(files)" ] && [ ! -e /lab/apt-called ]; then echo same >/lab/out/old-os.same; fi
            cat /lab/os-release >"$real_os"
            before="$(files)"
            step no-admin setup --provider lightsail --wg-address 10.88.3.1
            if [ "$before" = "$(files)" ]; then echo same >/lab/out/no-admin.same; fi
            # 생성 스크립트(user-data.sh)가 만든 첫 운영자
            groupadd kasl-operator
            groupadd kasl-admin
            useradd --uid 20000 --user-group --groups kasl-operator,kasl-admin kim
            echo kim:lab-password | chpasswd
            mkdir -p /etc/ssh/kasl-keys /etc/wireguard /var/lib/kasl-operators
            echo 'sk-ssh-ed25519@openssh.com AAAA kim' >/etc/ssh/kasl-keys/kim
            printf '[Interface]\nPrivateKey = lab\n\n[Peer]\n# operator: kim\nPublicKey = lab\nAllowedIPs = 10.88.3.2/32\n' \
                >/etc/wireguard/wg0.conf
            echo '{"at":"2026-12-01T00:00:00Z","action":"add","account":"kim","person":"","access":"root"}' \
                >/var/lib/kasl-operators/history.jsonl
            echo 0 >/lab/sshd-exit
            before="$(files)"
            echo 51999 >/lab/wg-port
            step other-port setup --provider lightsail --wg-address 10.88.3.1
            if [ "$before" = "$(files)" ]; then echo same >/lab/out/other-port.same; fi
            rm /lab/wg-port
            # 시작 스크립트가 중간에 실패한 서버. 끝까지 실행한 표시가 있으면(이전 버전도 남긴다) 예전 이유 파일이 있어도 막지 않는다
            echo lab-reason >/root/kasl-user-data-error.txt
            before="$(files)"
            step unfinished setup --provider lightsail --wg-address 10.88.3.1
            if [ "$before" = "$(files)" ]; then echo same >/lab/out/unfinished.same; fi
            echo key >/root/kasl-wireguard-public-key.txt
            export SUDO_USER=ubuntu SUDO_UID="$(id -u ubuntu)"
            step by-ubuntu setup --provider lightsail --wg-address 10.88.3.1
            if [ -s /home/ubuntu/.ssh/authorized_keys ]; then echo kept >/lab/out/by-ubuntu.key; fi
            # sudo로는 그 운영자이지만 접속은 비상 계정이나 WireGuard 밖에서 온 것이면 확인된 것이 아니다
            export SUDO_USER=kim SUDO_UID=20000
            echo 'rescue 203.0.113.9' >/lab/session
            step by-su setup --provider lightsail --wg-address 10.88.3.1
            echo 'kim 203.0.113.9' >/lab/session
            step by-public setup --provider lightsail --wg-address 10.88.3.1
            if [ -s /home/ubuntu/.ssh/authorized_keys ]; then echo kept >/lab/out/by-public.key; fi
            echo 'kim 10.88.3.2' >/lab/session
            echo 1 >/lab/sshd-exit
            step first-bad-sshd setup --provider lightsail --wg-address 10.88.3.1
            echo 0 >/lab/sshd-exit
            step setup setup --provider lightsail --wg-address 10.88.3.1
            if [ -s /home/ubuntu/.ssh/authorized_keys ]; then echo kept >/lab/out/setup.key; fi
            grep -E '^(UID_MAX|GID_MAX)' /etc/login.defs >/lab/out/setup.defs
            id -u rescue kasl >/lab/out/setup.uids
            grep -cF kasl-idle-timeout.sh /etc/bash.bashrc >/lab/out/setup.idle
            echo 'AuthorizedKeysFile .ssh/authorized_keys' >/etc/ssh/sshd_config.d/05-other.conf
            step overridden setup --provider lightsail --wg-address 10.88.5.1
            echo 'AcceptEnv *_ENV' >/etc/ssh/sshd_config.d/05-other.conf
            step accept-env setup --provider lightsail --wg-address 10.88.5.1
            rm /etc/ssh/sshd_config.d/05-other.conf
            echo 1 >/lab/sshd-exit
            step again-bad-sshd setup --provider lightsail --wg-address 10.88.4.1
            echo 0 >/lab/sshd-exit
            # 0.1.1의 설정에서 올린다: OTP의 그룹과 PAM 파일이 없고 기록에 접속 방식이 없다. 이번에는 Lightsail의 CA 파일이 있다
            cat /lab/sshd-0.1.1.conf >@SSHD_CONF@
            groupdel kasl-otp
            groupdel kasl-otp-pending
            rm -rf /etc/pam.d/kasl-sshd-otp /usr/lib/pam.d/kasl-sshd-otp /var/lib/kasl-operators/otp
            ssh-keygen -q -t rsa -N '' -f /lab/lightsail-ca
            install -m 0644 /lab/lightsail-ca.pub /etc/ssh/lightsail_instance_ca.pub
            # 스냅샷으로 만든 서버에는 같은 줄이 두 번 있다. ubuntu의 그룹은 Lightsail 이미지의 것
            for _ in 1 2; do printf '\nTrustedUserCAKeys /etc/ssh/lightsail_instance_ca.pub\n' >>/etc/ssh/sshd_config; done
            groupadd --force lxd
            usermod --groups adm,cdrom,sudo,dip,lxd ubuntu
            step upgrade setup --provider lightsail --wg-address 10.88.3.1
            /usr/sbin/sshd -T -C user=kim,host=x,addr=10.88.3.2 |
                grep -E '^(allowgroups|authenticationmethods|pubkeyacceptedalgorithms|authorizedkeysfile|trustedusercakeys) ' |
                sort >/lab/out/upgrade.effective
            id -Gn ubuntu >/lab/out/upgrade.ubuntu
            step ec2 setup --provider ec2 --wg-address 10.88.3.1
            step lightsail setup --provider lightsail --wg-address 10.88.3.1
            step check-without-conf /opt/kasl/server/server-check @SITE@
            install -d -o kasl -g kasl ~kasl/.config ~kasl/.config/kasl
            cp -R /lab/conf ~kasl/.config/kasl/@SITE@
            chown -R kasl:kasl ~kasl/.config/kasl
            step check /opt/kasl/server/server-check @SITE@
            # 설치한 날: 밤에 도는 작업의 결과가 없는 것은 첫 실행 전이라 문제가 아니다. 예정 시각이 지났으면 문제다
            wants=/etc/systemd/system/timers.target.wants
            mkdir -p "$wants"
            ln -s ../kasl-malware-scan@.timer "$wants/kasl-malware-scan@@SITE@.timer"
            ln -s ../kasl-access-record-export@.timer "$wants/kasl-access-record-export@@SITE@.timer"
            touch -h -d '3 days ago' "$wants/kasl-access-record-export@@SITE@.timer"
            step check-first-day /opt/kasl/server/server-check @SITE@
            # EC2의 비상 접속: 에이전트가 멈췄고 인스턴스 메타데이터에 닿지 않고, rescue의 비밀번호는 있다
            echo 'rescue:lab-only' | chpasswd
            sed -i 's/^PROVIDER=.*/PROVIDER=ec2/' /etc/kasl/setup.conf
            echo 3 >/lab/unit-exit
            step check-ec2 /opt/kasl/server/server-check @SITE@
            rm /lab/unit-exit
            sed -i 's/^PROVIDER=.*/PROVIDER=lightsail/' /etc/kasl/setup.conf
            # 무중단 배포로 전환을 마친 사이트. 가짜 systemctl은 두 색 모두 멈춘 것으로 답한다
            state=~kasl/.config/kasl/@SITE@/state
            install -d -o kasl -g kasl "$state" "$state/slot"
            printf 'IMAGE_BLUE=a:1\nIMAGE_GREEN=a:2\n' >"$state/slot-images.env"
            : >"$state/slot/active-green"
            chown -R kasl:kasl "$state"
            step check-blue-green /opt/kasl/server/server-check @SITE@
            rm -r "$state/slot" "$state/slot-images.env"
            # 다른 파일이 먼저 정하면 KASL의 값이 걸리지 않는다
            sed -i '1i readonly TMOUT=99999' /etc/bash.bashrc
            step check-idle /opt/kasl/server/server-check @SITE@
            sed -i 1d /etc/bash.bashrc
            echo 'EGRESS_EXTRA_PORTS 8443' >>/etc/kasl/setup.conf
            step check-bad-record /opt/kasl/server/server-check @SITE@
            sed -i '$d' /etc/kasl/setup.conf
            # 첫 운영자가 OTP 방식인 새 서버: 시작 스크립트부터 다시 한다
            userdel kim
            rm -f @SSHD_CONF@ /etc/wireguard/wg0.conf /etc/ssh/kasl-keys/kim /var/lib/kasl-operators/history.jsonl
            ssh-keygen -q -t ed25519 -N '' -C '' -f /lab/min
            wg_key="$(/usr/bin/wg genkey | /usr/bin/wg pubkey)"
            sed -e 's|^FIRST_OPERATOR=.*|FIRST_OPERATOR="min"|' -e "s|^FIRST_OPERATOR_SSH_KEY=.*|FIRST_OPERATOR_SSH_KEY=\\"$(cat /lab/min.pub)\\"|" \
                -e "s|^FIRST_OPERATOR_WG_KEY=.*|FIRST_OPERATOR_WG_KEY=\\"$wg_key\\"|" -e 's|^SERVER_NUMBER=.*|SERVER_NUMBER="3"|' \
                /src/server/user-data.sh >/lab/user-data.sh
            step otp-user-data bash /lab/user-data.sh
            id -nG min >/lab/out/otp-user-data.groups
            export SUDO_USER=min SUDO_UID="$(id -u min)"
            echo 'min 10.88.3.2' >/lab/session
            before="$(files)"
            step otp-no-terminal setup --provider lightsail --wg-address 10.88.3.1
            if [ "$before" = "$(files)" ]; then echo same >/lab/out/otp-no-terminal.same; fi
            printf '#!/bin/bash\nexec /src/server/server-setup --site @SITE@ --name prod-1 --production yes --size standard "$@"\n' >/lab/otp-setup.sh
            step otp-first python3 /lab/drive.py /lab/out/otp-first.screen \
                'bash /lab/otp-setup.sh --provider lightsail --wg-address 10.88.3.1' 'Enter를' '' 'k\\): ' k '키 .*(\n|.)*k\\): ' \
                '!grep -aoE "([A-Z2-7]{4} ){8}" | tail -n 1 | tr -d " \n" | oathtool --totp --base32 -'
            id -nG min >/lab/out/otp-first.groups
            # OTP를 확인하는 PAM 설정이 설치한 것과 다르면 sshd 설정을 되돌린다
            touch /lab/pam-broken
            rm /etc/pam.d/kasl-sshd-otp
            step otp-bad-pam setup --provider lightsail --wg-address 10.88.4.1
            rm /lab/pam-broken
            # 이 PC의 사용자가 지울 수 있게 둔다
            chmod -R a+rwX /lab/out
            """;

    /** 0.1.1의 server-setup이 Lightsail 서버에 쓴 sshd 설정(주석은 뺐다). */
    private static final String SSHD_0_1_1 = """
            PermitRootLogin no
            PasswordAuthentication no
            KbdInteractiveAuthentication no
            PubkeyAuthentication yes
            PubkeyAcceptedAlgorithms sk-ssh-ed25519@openssh.com,sk-ssh-ed25519-cert-v01@openssh.com
            AuthenticationMethods publickey
            AuthorizedKeysFile /etc/ssh/kasl-keys/%u
            AuthorizedKeysCommand none
            AllowAgentForwarding no
            AllowTcpForwarding no
            X11Forwarding no
            PermitTunnel no
            MaxAuthTries 3
            LoginGraceTime 30
            LogLevel VERBOSE
            AllowGroups rescue

            Match Address 10.88.3.0/24
                AllowGroups kasl-operator
            """;

    private final Checker c;
    private final BoxPath lab;

    ServerSetupChecks(Checker checker) {
        this.c = checker;
        this.lab = checker.work()
                .resolve("server-setup");
    }

    void run() {
        c.step("⑪ server-setup과 server-check를 끝까지 실행해 보기 (가짜 systemctl 등)");
        if (!c.linux()) {
            c.skipLinuxOnly("server-setup과 server-check를 끝까지 실행해 보기(⑪)");
            return;
        }
        prepare();
        ProcResult result = start();
        if (!result.ok()) {
            c.print(result);
            c.fail("server-setup을 돌려 볼 컨테이너가 실패했습니다");
            return;
        }
        setupChecks();
        serverCheck("check-without-conf", "배포 설정이 없습니다");
        serverCheck("check", "모든 역할이 권장 인프라입니다");
        serverCheck("check-first-day", "[알림] 전체 검사: 아직 실행하지 않았습니다. 첫 실행 예정: ");
        serverCheck("check-first-day", "[문제] 서버 접속기록 내보내기: 결과 파일이 없거나 읽을 수 없습니다");
        serverCheck("check", "[문제] 비상 계정 rescue의 비밀번호가 없습니다");
        serverCheck("check", "[확인] sshd: WireGuard 밖에서는 ubuntu만 인증서로 받고, 셸 대신 su - rescue를 실행합니다");
        serverCheck("check", "[확인] sshd: 보안 키 방식의 운영자는 보안 키만 받습니다");
        serverCheck("check-ec2", "[확인] 비상 계정 rescue의 비밀번호가 있습니다");
        serverCheck("check-ec2", "[문제] SSM 에이전트가 실행 중이 아닙니다");
        serverCheck("check-ec2", "[경고] 인스턴스 역할을 확인하지 못했습니다");
        serverCheck("check-blue-green", "무중단 배포: green 앱이 방문자의 요청을 받습니다");
        serverCheck("check-blue-green", SITE + "-app-blue.service: 중지됨");
        serverCheck("check-idle", "사용하지 않는 접속을 끊는 설정이 셸에 적용되지 않습니다");
        serverCheck("check-bad-record", "/etc/kasl/setup.conf 의 바깥 연결 값을 읽지 못했습니다");
    }

    private void prepare() {
        c.delete(lab);
        BoxPath bin = lab.resolve("bin");
        c.mkdirs(bin, lab.resolve("out"), lab.resolve("conf/deploy"));
        for (String name : SILENT) {
            c.writeScript(bin.resolve(name), "#!/bin/sh\nexit 0\n");
        }
        c.writeScript(bin.resolve("apt-get"), "#!/bin/sh\ntouch /lab/apt-called\n");
        // 유닛 파일의 내용을 답하고, 실행 중인지는 파일로 정한 종료 코드로 답한다
        c.writeScript(bin.resolve("systemctl"), """
                #!/bin/sh
                [ "$1" != is-active ] || [ ! -e /lab/unit-exit ] || exit "$(cat /lab/unit-exit)"
                [ "$1" = cat ] || exit 0
                cat "/etc/systemd/system/$(printf '%s' "$2" | sed 's/@.*[.]/@./')"
                """);
        // WireGuard가 듣는 포트는 파일로 정한다(없으면 답하지 않는다)
        c.writeScript(bin.resolve("wg"),
                "#!/bin/sh\n[ \"$3\" != listen-port ] || [ ! -e /lab/wg-port ] || cat /lab/wg-port\nexit 0\n");
        // 로그인 세션의 계정과 접속해 온 주소는 파일로 정한다
        c.writeScript(bin.resolve("loginctl"), """
                #!/bin/sh
                [ "$1" = show-session ] && [ -e /lab/session ] || exit 0
                read -r name host </lab/session
                printf 'Name=%s\\nRemoteHost=%s\\n' "$name" "$host"
                """);
        c.writeScript(bin.resolve("fallocate"), "#!/bin/sh\nfor last; do :; done\n: >\"$last\"\n");
        c.writeScript(bin.resolve("podman"), "#!/bin/sh\necho 'podman version 5.7.0'\n");
        c.writeScript(bin.resolve("sshd"),
                "#!/bin/sh\n[ \"$1\" = -t ] || exec /usr/sbin/sshd \"$@\"\nexit \"$(cat /lab/sshd-exit)\"\n");
        // OTP의 PAM 설정이 다른 내용으로 설치된 상황을 만든다
        c.writeScript(bin.resolve("install"), """
                #!/bin/sh
                for last; do :; done
                case "$last" in
                    */pam.d/kasl-sshd-otp) [ ! -e /lab/pam-broken ] || { echo broken >"$last" && exit 0; } ;;
                esac
                exec /usr/bin/install "$@"
                """);
        // server-check가 쓰는 두 형식: sudo -u <사용자> -H <명령…>, sudo -l -U <사용자>
        c.writeScript(bin.resolve("sudo"), """
                #!/bin/sh
                [ "$1" = -l ] && exec /usr/bin/sudo "$@"
                [ "$1" = -u ] || exit 1
                user="$2"
                shift 3
                exec setpriv --reuid "$(id -u "$user")" --regid "$(id -g "$user")" --clear-groups -- "$@"
                """);
        c.copy(c.src(OperatorChecks.DRIVE), lab.resolve("drive.py"));
        c.writeScript(lab.resolve("sshd-0.1.1.conf"), SSHD_0_1_1);
        BoxPath site = c.work()
                .resolve("site/" + SITE);
        c.copy(site.resolve("deploy/site.conf"), lab.resolve("conf/deploy/site.conf"));
        c.copy(site.resolve("server.conf"), lab.resolve("conf/server.conf"));
        c.writeScript(lab.resolve("scenario.sh"), SCENARIO.replace("@SITE@", SITE)
                .replace("@SSHD_CONF@", SSHD_CONF));
    }

    private ProcResult start() {
        List<String> args = new ArrayList<>(List.of("run", "--rm", "--name", CONTAINER_PREFIX + RunId.current(),
                "--network", "none", "--security-opt", "label=disable"));
        args.addAll(c.mountArgs(lab, "/lab", false));
        args.addAll(c.mountArgs(c.src("infra/server"), "/src", true));
        args.addAll(List.of(c.linuxImage(), "bash", "/lab/scenario.sh"));
        return c.podman(args)
                .capture()
                .mergeStderr()
                .run();
    }

    private void setupChecks() {
        operatorChecks();
        loginChecks();
        // 여러 번 설치한 뒤다. 한 줄만 있어야 하고, 로그인 셸과 로그인 셸이 아닌 셸 모두에 15분이 걸려야 한다
        if (c.lines(out("setup", "idle"))
                .equals(List.of("1")) && c.contains(log("check"), "서버의 셸: 15분 동안 입력이 없으면 닫힙니다")) {
            c.say("server-setup: 쓰지 않는 셸을 15분 뒤 닫는 설정을 한 번만 넣고, server-check가 실행한 두 가지 셸에 적용됩니다");
        } else {
            problem("check", "쓰지 않는 셸을 닫는 설정이 없거나 여러 번 들어갔거나 셸에 걸리지 않습니다");
        }
        BoxPath firstConf = out("first-bad-sshd", "sshd");
        if (code("first-bad-sshd").equals("1") && !c.exists(firstConf)
                && c.contains(log("first-bad-sshd"), SSHD_CONF + " 를 삭제했습니다")) {
            c.say("server-setup: 처음 설치에서 sshd 설정이 틀리면 그 파일을 지우고 멈춥니다");
        } else {
            problem("first-bad-sshd", "처음 설치에서 틀린 sshd 설정을 남겼거나 안내가 다릅니다");
        }
        if (code("setup").equals("0") && c.contains(log("setup"), "서버 prod-1,")
                && c.contains(log("setup"), "./kasl ops push secrets prod-1")
                && c.contains(log("setup"), "./kasl ops deploy prod-1 ")) {
            c.say("server-setup: 끝까지 실행되고 안내에 서버 별칭이 나옵니다");
        } else {
            problem("setup", "끝까지 실행되지 않았거나 끝의 안내에 서버 별칭이 없습니다");
        }
        if (code("again-bad-sshd").equals("1") && c.contains(log("again-bad-sshd"), "이전 내용으로 되돌렸습니다")
                && c.contains(out("setup", "sshd"), "10.88.3.")
                && c.sameContent(out("setup", "sshd"), out("again-bad-sshd", "sshd"))) {
            c.say("server-setup: 다시 설치할 때 sshd 설정이 틀리면 이전 파일로 되돌리고 멈춥니다");
        } else {
            problem("again-bad-sshd", "sshd 설정이 틀렸는데 이전 파일로 되돌리지 않았습니다");
        }
    }

    /** 접속을 좁히는 조건: 들어올 수 있는 운영자가 있는지, 그 사람이 실행했는지, 좁힌 설정이 실제로 그 뜻인지. */
    private void operatorChecks() {
        if (code("old-os").equals("1") && c.exists(out("old-os", "same"))
                && c.contains(log("old-os"), "현재 버전: ubuntu 24.04, 필요한 버전: ubuntu 26.04")) {
            c.say("server-setup: 지원하지 않는 운영체제면 패키지를 설치하기 전에 현재 버전과 필요한 버전을 알리고 멈춥니다");
        } else {
            problem("old-os", "지원하지 않는 운영체제인데 멈추지 않았거나 서버를 변경했습니다");
        }
        if (code("no-admin").equals("1") && c.exists(out("no-admin", "same"))
                && c.contains(log("no-admin"), "root 작업 운영자가 없습니다. 아무것도 변경하지 않았습니다")) {
            c.say("server-setup: 들어올 수 있는 root 작업 운영자가 없으면 무엇도 바꾸기 전에 멈춥니다");
        } else {
            problem("no-admin", "운영자가 없는데 멈추지 않았거나 파일을 바꿨습니다");
        }
        if (code("other-port").equals("1") && c.exists(out("other-port", "same"))
                && c.contains(log("other-port"), "WG_PORT=51999 을 입력하고")) {
            c.say("server-setup: WireGuard가 듣는 포트와 --wg-port가 다르면 무엇도 바꾸기 전에 멈춥니다");
        } else {
            problem("other-port", "WireGuard의 포트가 다른데 멈추지 않았거나 파일을 바꿨습니다");
        }
        if (code("unfinished").equals("1") && c.exists(out("unfinished", "same"))
                && c.contains(log("unfinished"), "lab-reason")) {
            c.say("server-setup: 시작 스크립트가 중간에 실패한 서버에서는 이유를 표시하고 무엇도 바꾸기 전에 멈춥니다");
        } else {
            problem("unfinished", "시작 스크립트가 실패한 서버인데 멈추지 않았거나 파일을 바꿨습니다");
        }
        if (code("by-ubuntu").equals("0") && !c.exists(out("by-ubuntu", "sshd")) && c.exists(out("by-ubuntu", "key"))
                && c.contains(log("by-ubuntu"), "SSH 접속을 좁히지 않았습니다")) {
            c.say("server-setup: 기본 계정으로 실행하면 SSH를 좁히지 않고 기본 계정도 남깁니다");
        } else {
            problem("by-ubuntu", "운영자의 접속이 확인되지 않았는데 기본 접속을 없앴습니다");
        }
        if (code("by-su").equals("0") && code("by-public").equals("0") && !c.exists(out("by-su", "sshd"))
                && !c.exists(out("by-public", "sshd")) && c.exists(out("by-public", "key"))
                && c.contains(log("by-su"), "지금 접속은 rescue(으)로 로그인한 것이라")
                && c.contains(log("by-public"), "WireGuard(10.88.3.0/24)가 아니라 203.0.113.9에서 온 것이라")) {
            c.say("server-setup: 운영자의 계정이어도 WireGuard로 그 계정에 로그인한 접속이 아니면 이유를 알리고 SSH를 좁히지 않습니다");
        } else {
            problem("by-public", "WireGuard로 들어올 수 있는지 모르는 접속에서 SSH를 좁혔거나 이유를 알리지 않았습니다");
        }
        BoxPath conf = out("setup", "sshd");
        if (!c.exists(out("setup", "key")) && c.hasLine(conf, "AllowGroups kasl-no-login")
                && c.hasLine(conf, "    AllowGroups kasl-operator")
                && c.lines(out("setup", "defs"))
                        .equals(List.of("UID_MAX 19999", "GID_MAX 19999"))
                && c.lines(out("setup", "uids"))
                        .stream()
                        .allMatch(uid -> Integer.parseInt(uid) < 20000)) {
            c.say("server-setup: 운영자가 실행하면 SSH를 좁히고 기본 계정의 키를 지우며, 다른 계정은 운영자의 uid 범위 밖에 만듭니다");
        } else {
            problem("setup", "SSH를 좁히지 않았거나 기본 계정이 남았거나 다른 계정이 운영자의 uid 범위에 있습니다");
        }
        if (code("overridden").equals("1") && c.sameContent(conf, out("overridden", "sshd"))
                && c.contains(log("overridden"), "이전 내용으로 되돌렸습니다")) {
            c.say("server-setup: 다른 파일이 KASL의 sshd 설정을 이기면 이전 파일로 되돌리고 멈춥니다");
        } else {
            problem("overridden", "운영자가 들어올 수 없는 sshd 설정을 남겼습니다");
        }
        if (code("accept-env").equals("1") && c.sameContent(conf, out("accept-env", "sshd"))
                && c.contains(log("accept-env"), "acceptenv *_ENV")) {
            c.say("server-setup: 클라이언트가 BASH_ENV를 보낼 수 있는 sshd 설정이면 되돌리고 멈춥니다");
        } else {
            problem("accept-env", "클라이언트의 환경 변수로 등록 화면을 건너뛸 수 있는 설정을 남겼습니다");
        }
    }

    /** 접속 방식과 비상 접속: 예전 설정에서 올리기, 클라우드별 차이, 첫 운영자의 OTP 등록, PAM 설정의 검사. */
    private void loginChecks() {
        String emergency = "Match User ubuntu Address *,!10.88.3.0/24";
        if (!c.contains(out("setup", "sshd"), "Match User ubuntu")
                && c.contains(log("setup"), "CA 파일(/etc/ssh/lightsail_instance_ca.pub)을 읽을 수 없어")
                && c.hasLine(out("upgrade", "sshd"), emergency)
                && !c.contains(out("ec2", "sshd"), "Match User ubuntu")
                && c.hasLine(out("ec2", "sshd"), "PubkeyAcceptedAlgorithms sk-ssh-ed25519@openssh.com")
                && c.hasLine(out("ec2", "sshd"), "ListenAddress 10.88.3.1")) {
            c.say("server-setup: 비상 접속은 Lightsail이고 CA 파일이 있을 때만 넣고, EC2는 보안 키만 받습니다");
        } else {
            problem("upgrade", "비상 접속의 설정이 클라우드나 CA 파일의 유무와 맞지 않습니다");
        }
        if (code("upgrade").equals("0") && c.lines(out("upgrade", "effective"))
                .equals(List.of("allowgroups kasl-operator", "authenticationmethods publickey",
                        "authorizedkeysfile /etc/ssh/kasl-keys/%u",
                        "pubkeyacceptedalgorithms sk-ssh-ed25519@openssh.com", "trustedusercakeys none"))
                && c.lines(out("upgrade", "ubuntu"))
                        .equals(List.of("ubuntu"))) {
            c.say("server-setup: 0.1.1에서 업그레이드해도 보안 키 운영자의 접속이 유지됩니다");
        } else {
            problem("upgrade", "0.1.1에서 업그레이드한 뒤 보안 키 운영자의 유효 설정이 다릅니다");
        }
        if (code("otp-no-terminal").equals("1") && c.exists(out("otp-no-terminal", "same"))
                && c.contains(log("otp-no-terminal"), "OTP를 등록하지 않아 서버 설정을 시작하지 않았습니다")
                && c.lines(out("otp-user-data", "groups"))
                        .equals(List.of("min kasl-operator kasl-admin kasl-otp kasl-otp-pending"))) {
            c.say("server-setup: OTP 방식의 첫 운영자가 등록하지 않으면 무엇도 바꾸기 전에 멈춥니다");
        } else {
            problem("otp-no-terminal", "OTP를 등록하지 않았는데 멈추지 않았거나 서버를 변경했습니다");
        }
        if (code("otp-first").equals("0") && c.lines(out("otp-first", "groups"))
                .equals(List.of("min kasl-operator kasl-admin kasl-otp"))
                && c.contains(out("otp-first", "screen"), "새 터미널에서 ssh min@10.88.3.1 로 접속해 키와 OTP로")
                && c.hasLine(out("otp-first", "sshd"), "AllowGroups kasl-no-login")) {
            c.say("server-setup: OTP 방식의 첫 운영자는 접속을 좁히기 전에 OTP를 등록합니다");
        } else {
            problem("otp-first", "OTP 방식의 첫 운영자가 등록하고 설정을 마치지 못했습니다");
        }
        if (code("otp-bad-pam").equals("1") && c.contains(log("otp-bad-pam"), "/etc/pam.d/kasl-sshd-otp")
                && c.contains(log("otp-bad-pam"), "이전 내용으로 되돌렸습니다")
                && c.sameContent(out("otp-first", "sshd"), out("otp-bad-pam", "sshd"))) {
            c.say("server-setup: OTP를 확인하는 PAM 설정이 다르면 sshd 설정을 되돌리고 멈춥니다");
        } else {
            problem("otp-bad-pam", "PAM 설정이 다른데 새 sshd 설정을 남겼습니다");
        }
    }

    /** {@code server-check}가 마지막 줄(문제와 경고의 수)까지 갔는지. 가짜 서버라 문제가 있어 종료 코드는 1이다. */
    private void serverCheck(String step, String expected) {
        List<String> lines = c.lines(log(step));
        boolean finished = !lines.isEmpty() && SUMMARY.matcher(lines.getLast())
                .matches();
        boolean unbound = c.contains(log(step), "unbound variable");
        if (finished && !unbound && code(step).equals("1") && c.contains(log(step), expected)) {
            c.say("server-check(" + step + "): 마지막 절까지 보고 건수를 냅니다(" + lines.getLast() + ")");
        } else {
            problem("server-check", step, "끝까지 실행되지 않았거나 있어야 할 줄이 없습니다: " + expected);
        }
    }

    private void problem(String step, String message) {
        problem("server-setup", step, message);
    }

    private void problem(String script, String step, String message) {
        c.cat(log(step));
        c.fail(script + "(" + step + ", 종료 코드 " + code(step) + "): " + message);
    }

    private BoxPath log(String step) {
        return out(step, "log");
    }

    private BoxPath out(String step, String kind) {
        return lab.resolve("out/" + step + "." + kind);
    }

    private String code(String step) {
        return String.join("", c.lines(out(step, "code")));
    }
}
