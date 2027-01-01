---
title: 운영자가 맡는 일과 서버 구성
---

# 운영자가 맡는 일과 서버 구성

이 설명서는 {{site_name}}({{site_domain}})의 서버를 설치하고 배포·백업·복원하는 운영자를 위한 것입니다. 리눅스 서버와 SSH, systemd를 다룰 줄 안다는 전제로 작성했습니다.

> **권장 인프라의 설명서입니다.** 이 설명서는 KASL이 보안상 권장하는 서버 구성(**권장 인프라**: Cloudflare, Caddy, 루트 없는 Podman, PostgreSQL과 pgaudit, ClamAV, restic·rclone 백업과 반출)으로 운영하는 사이트를 다룹니다. 사이트 프로젝트의 `gradle.properties`에 `kaslInfra=recommended`가 지정되어 있는 사이트입니다. 역할 일부(외부 진입, 리버스 프록시, 업로드 검사·서버 백신, 백업, 감사 반출, 국내 IP 목록)를 자체 구성으로 변경했다면 [역할 변경하기](10-roles.md)를 먼저 확인합니다. 권장 인프라를 사용하지 않는 사이트(`kaslInfra=none`)는 이 설명서 대신 KASL 문서 "운영 환경 조건"(`docs/environment/README.md`)을 따릅니다.

> **참고**: 이 설명서의 터미널 출력은 모두 **검증 전**입니다. 스크립트가 내는 문구로 구성했고, 실제 서버에서 아직 실행해 보지 않았습니다. 검증 서버에서 확인한 뒤 실제 출력으로 변경합니다.

## 운영자가 맡는 일

| 분야 | 하는 일 | 문서 |
| --- | --- | --- |
| 서버 준비 | 서버 생성, 본 설정, 컨테이너 유닛 설치, Cloudflare Tunnel, ClamAV 확인 | [서버 준비](02-server-setup.md) |
| 비밀 값 | 비밀 값 보관소의 값을 서버에 넣고, 변경할 일이 생기면 변경합니다 | [비밀 값 넣기와 변경하기](03-secrets.md) |
| 배포 | 릴리스 파일을 받아 서버에 업로드하고, 점검 모드 안에서 새 버전으로 교체합니다(무중단 배포를 선택한 사이트는 점검 모드 없이 전환합니다) | [배포](04-deploy.md) |
| 서버 명령 | 확인 링크, 관리자 재설정 링크, IP 허용, 다시 적용 같은 명령을 실행합니다 | [서버 명령](05-server-commands.md) |
| 백업과 복원 | 백업이 도는지 보고, 해마다 복원 연습을 하며, 사고 때 복구합니다 | [백업과 복원](06-backup-restore.md) |
| 감사 기록 | 감사 로그와 서버 접속기록이 서버 밖으로 올라가는지 확인합니다 | [감사 로그 내보내기와 보관](07-audit-export.md) |
| 알림과 장애 | 알림 이메일을 받고 장애에 대응합니다 | [알림 받기와 장애 대응](08-alerts-incidents.md) |
| 버전 올리기 | KASL과 사이트의 새 버전을 받아 적용합니다 | [KASL 버전 올리기](09-upgrade.md) |
| 역할 변경하기 | 권장 인프라의 역할 일부를 자체 장비·서비스로 변경합니다 | [역할 변경하기](10-roles.md) |

운영자가 해 주고 관리자에게 전달하는 일도 있습니다. 첫 관리자 링크 발급([서버 준비](02-server-setup.md), [서버 명령](05-server-commands.md)), 점검 중 확인 링크 전달([배포](04-deploy.md)), 패스키를 모두 잃은 관리자의 재설정 링크([서버 명령](05-server-commands.md)), IP 규칙에 차단된 관리자의 임시 허용([서버 명령](05-server-commands.md))이 그것입니다. 링크는 터미널에만 표시되므로 운영자가 받는 사람에게 안전한 방법으로 직접 전합니다.

관리자 화면에서 하는 일(콘텐츠, 계정, 처리방침, 접속기록 점검)은 관리자 화면의 안내를 따릅니다.

## 서버 구성 한눈에

사이트 하나에 서버 한 대를 사용합니다. OS는 Ubuntu 26.04 LTS(x86_64)만 지원하고, 서비스는 루트 없는 Podman 컨테이너로 돌며 systemd(Quadlet)가 실행합니다.

| 규모 | 메모리 | 사용하는 곳 |
| --- | --- | --- |
| `standard` | 4GB | 모든 사이트의 기본 |
| `large` | 8GB 이상 | 큰 사이트(EC2) |

> **참고**: 2GB 서버는 사용하지 않습니다. 업로드 검사를 담당하는 ClamAV가 항상 1GB 안팎을 쓰기 때문입니다. 배포 방식의 기본은 `single`(점검 모드를 켜고 교체하기)입니다. 무중단 배포(`blue-green`)는 앱 둘을 함께 실행할 메모리가 필요해 `large`에서만 선택할 수 있습니다([배포의 "무중단 배포"](04-deploy.md#무중단-배포)). 시점 복구(PITR)는 아직 사용할 수 없습니다.

> **주의**: 무중단 배포(`DEPLOY_STRATEGY=blue-green`)는 컨테이너 환경에서 검증했고 실제 서버에서는 확인하지 않았습니다. 운영 서버에 적용하기 전에 검증용 서버에서 KASL 저장소의 `infra/server/README.md` "검증용 서버에서 확인할 것"의 무중단 배포 항목을 확인하세요.

### 요청이 지나는 길

```
방문자 ─▶ Cloudflare ─▶ (터널) ─▶ cloudflared ─▶ Caddy ─▶ 앱 ─▶ PostgreSQL
                                                          └─▶ imaging(이미지 처리)
운영자 PC ─▶ WireGuard ─▶ SSH(운영자 계정)
```

서버는 바깥에서 들어오는 웹 포트(80·443)를 열지 않습니다. cloudflared가 서버 안에서 Cloudflare로 나가는 연결을 맺고, 방문자의 요청은 그 연결로 들어옵니다. 바깥에 열린 포트는 WireGuard의 UDP 포트 하나뿐이고, SSH는 WireGuard 안에서만 받습니다.

### 컨테이너 묶음

유닛의 실제 이름은 `<사이트>-<이름>`입니다. 이 설명서에서 `<사이트>`는 사이트 코드(사이트 프로젝트 `deploy/site.conf`의 `SITE`)를 뜻합니다.

| 유닛 | 하는 일 | 언제 |
| --- | --- | --- |
| `<사이트>-db` | PostgreSQL 18 | 항상 |
| `<사이트>-app` | 앱(Java) | 항상(무중단 배포이면 아래 두 유닛으로 나뉩니다) |
| `<사이트>-app-blue`, `<사이트>-app-green` | 무중단 배포의 앱 둘. 평소에는 방문자의 요청을 받는 하나만 실행됩니다 | 무중단 배포를 선택한 사이트 |
| `<사이트>-app-active` | 부팅할 때 요청을 받는 앱 하나를 시작합니다 | 무중단 배포를 선택한 사이트 |
| `<사이트>-imaging` | 이미지 사본 만들기(imgproxy) | 항상 |
| `<사이트>-caddy` | 리버스 프록시. 점검 안내, 장애 안내, 요청 크기 제한, 방문자 접속 로그 | 항상 |
| `<사이트>-tunnel` | Cloudflare Tunnel(cloudflared) | 항상 |
| `<사이트>-migrate` | 스키마 변경 | 배포할 때만 |
| `<사이트>-predeploy-dump` | 배포·복원 직전 DB 덤프 | 배포·복원할 때 |
| `<사이트>-backup-dump`, `<사이트>-backup` | 매일 DB 덤프와 restic 백업 | 매일 03:00 |
| `<사이트>-audit-upload` | 감사 버킷 업로드 | 매시 20분 |
| `<사이트>-alert@<종류>` | 호스트 알림 이메일 | 필요할 때 |
| `<사이트>-host-watch` | 디스크·재시작 반복·미뤄진 재부팅 점검 | 5분마다 |

이 설명서의 명령에 있는 `<사이트>-app.service`는 무중단 배포를 선택한 사이트에서는 방문자의 요청을 받는 앱의 유닛(`<사이트>-app-blue.service` 또는 `<사이트>-app-green.service`)으로 변경해 실행합니다. 어느 쪽인지는 `kasl-deploy status <사이트>`로 확인합니다. 앱을 중지하라는 절차(이미지 사본 다시 만들기 등)에서는 두 유닛을 모두 중지합니다.

[서버 명령](05-server-commands.md)은 유닛이 아니라 `kasl-cmd`가 그때그때 실행하는 일회용 컨테이너로 실행됩니다.

### 호스트 작업 (root)

root 권한이 필요한 일은 컨테이너가 아니라 호스트의 systemd 타이머로 실행됩니다. 이 작업들은 비밀 값을 갖지 않고 결과를 파일로만 남깁니다.

| 유닛 | 하는 일 | 언제 |
| --- | --- | --- |
| `clamav-daemon` | 악성프로그램 검사 엔진(`clamd`). 업로드 검사와 전체 검사를 담당합니다 | 항상 |
| `kasl-signature-update@<사이트>` | 백신 엔진 업데이트와 검사 엔진 자가 테스트 | 4시간마다 |
| `kasl-malware-scan@<사이트>` | 서버 전체 검사 | 매일 01:00 |
| `kasl-malware-scan-images@<사이트>` | 컨테이너 이미지 저장소 검사 | 일요일 01:30, 배포 직후 |
| `kasl-clamd-recover@<사이트>` | 검사 엔진이 서명을 읽지 못할 때 복구 | 실패했을 때 |
| `kasl-access-record-export@<사이트>` | 서버 접속기록 하루치 내보내기 | 매일 00:30 |
| `kasl-kr-ip-update@<사이트>` | 국내 IP 목록 갱신 | 수요일 12:00 |
| `kasl-reboot-if-needed@<사이트>` | 보안 업데이트 뒤 필요한 재부팅 | 매일 04:00 |

새벽 작업은 겹치지 않게 시간을 나눴습니다(검사 1시, 백업 3시, 재부팅 4시). 4GB 서버는 메모리 여유가 거의 없어서, 백업이나 검사가 실행되는 동안에는 배포와 서버 명령이 실행을 거부합니다.

### 사용자 계정

| 계정 | 용도 | SSH | sudo |
| --- | --- | --- | --- |
| 운영자마다 하나(예: `kim`) | 운영자. 권한은 서비스 작업까지와 root 작업까지 두 가지 | WireGuard 안에서만. 하드웨어 보안 키(권장), 또는 일반 SSH 키와 OTP(휴대폰 인증 앱의 번호)로. 운영자마다 한 가지입니다 | 서비스 작업(배포, 점검 모드, 서버 명령, 비밀 값 넣기)은 비밀번호 없이. root 작업은 그 권한이 있는 운영자만 자기 비밀번호로. 서비스 작업 권한만 있어도 배포를 통해 사이트의 개인정보와 비밀 값에 접근할 수 있습니다([서버 준비의 "운영자를 추가하거나 제외할 때"](02-server-setup.md#운영자를-추가하거나-제외할-때)) |
| `kasl` | 서비스 전용. 컨테이너가 이 계정으로 실행됩니다 | 없음 | 없음 |
| `rescue` | 비상 접속(Lightsail은 브라우저 SSH로 `ubuntu`에 접속하면 `rescue`의 비밀번호를 묻고, EC2는 Session Manager 접속에서 `su - rescue`) | 직접 접속할 수 없음 | 비밀번호 필요 |
| `ubuntu` | 클라우드의 기본 계정. 본 설정이 sudo와 SSH 키를 없앱니다. Lightsail의 비상 접속이 지나가는 계정입니다 | Lightsail에서만, WireGuard 밖에서 AWS가 발급한 인증서로. 셸은 실행되지 않습니다 | 없음 |

운영자의 계정은 여러 사람이 함께 사용하지 않습니다. SSH 로그인, sudo, 서버 명령의 기록에 계정 이름이 남아 누가 했는지 구분됩니다. 첫 운영자의 계정은 서버를 만들 때 생기고, 그 뒤에는 root 작업 운영자가 `sudo server-operators`로 추가하고 제외합니다([서버 준비의 "운영자를 추가하거나 제외할 때"](02-server-setup.md#운영자를-추가하거나-제외할-때)). DB에 직접 접속할 때도 `kasl-db`가 운영자마다 다른 DB 역할을 만들어 주므로 누가 어떤 문장을 실행했는지 구분됩니다([서버 명령의 "DB에 직접 접속하기"](05-server-commands.md#db에-직접-접속하기)).

기본 계정 `ubuntu`는 본 설정이 sudo와 키를 없앱니다. EC2의 SSM 에이전트가 만드는 `ssm-user`의 비밀번호 없는 sudo도 비활성화합니다. 비밀번호 없이 되는 sudo는 운영자의 서비스 작업뿐이고, `server-check`가 그 밖의 것이 있는지 확인합니다.

> **참고**: WireGuard 대역 `10.88.<서버 번호>.0/24`, 컨테이너 네트워크 대역 `10.90.*.0/24`는 권장 인프라의 기본값이고 설명서와 소스에 공개되어 있습니다. 비밀 값이 아니므로 알려져도 안전이 약해지지 않습니다(SSH는 WireGuard 안에서 보안 키, 또는 일반 키와 OTP로만 받고, 컨테이너 대역은 서버 밖에서 닿지 않습니다). 사이트가 내부망의 대역과 겹치지 않게 하거나 내부 규칙에 맞추려고 변경할 수 있는 값입니다. 지금 버전에서 설정으로 변경할 수 있는 것은 서버 번호([서버 준비](02-server-setup.md)의 `SERVER_NUMBER`·`WG_ADDRESS`)입니다. `10.88`·`10.90` 대역 자체는 아직 설정으로 변경할 수 없습니다.

### 폴더

```
/srv/<사이트>/
├─ uploads/        업로드 파일
├─ db/             PostgreSQL 데이터
├─ backup/         서버 안 사본: db/(매일 덤프 3일), predeploy/(배포 직전 덤프 3개), restic-cache/, state/
├─ logs/access/    방문자 접속 로그 (site.conf의 ACCESS_LOG_KEEP_DAYS일이 지나면 지워집니다. 백업하지 않습니다)
├─ log-preserve/   접속 로그 보전: requests/(앱이 쓰는 보전 목록), access/<보류 번호>/(보전한 줄과 해시. 백업하지 않습니다), access/unlinked-…/(복원으로 보류를 잃은 사본)
├─ status/         서버 작업 결과 파일 (작업마다 <작업>.json)
├─ data/           국내 IP 목록
├─ replay/         복원 뒤 다시 적용할 기록
├─ export/audit/   감사 로그 봉인 단위와 봉인 값
├─ export/host/    서버 접속기록 하루치와 해시, 검사 결과 요약
└─ maint/          점검 모드 표시 파일 (on)

/opt/kasl/                       KASL 서버 도구 (root 소유)
├─ tools/   kasl-cmd, maint, kasl-deploy, kasl-secret, kasl-status, kasl-install-site, kasl-render, kasl-sbom, kasl-log-preserve, kasl-db-check, kasl-host-watch, kasl-svc, kasl-shell
├─ server/  server-setup, server-check
├─ host/, container/, lib/, share/
└─ restore

~kasl/.config/kasl/<사이트>/     사이트의 배포 설정 (kasl 소유)
├─ deploy/      사이트 프로젝트 deploy 폴더의 사본(site.conf, 고친 점검 안내)
├─ server.conf  서버마다 다른 값 (R2 주소, 알림 받는 사람 등)
├─ app.env      앱에 주는 비밀 아닌 값 (이메일 서버, 알림 받는 사람 등)
├─ state/       현재 배포된 이미지(release.env), 배포 기록(deployments.jsonl), 마지막 배포와 복구의 출력(deploy.log, restore.log)
└─ rendered/    채워 넣은 Caddy 설정
```

Quadlet 유닛은 `~kasl/.config/containers/systemd/`, 타이머는 `~kasl/.config/systemd/user/`에 있습니다. 둘 다 `kasl-render`가 서버 도구 번들의 템플릿(`/opt/kasl/deploy/`)을 사이트의 `site.conf`와 서버의 `server.conf` 값으로 채워 만듭니다. 템플릿은 KASL 버전을 따르므로 직접 수정하지 않습니다. 값 파일을 수정한 뒤 다시 만듭니다.

### 컨테이너 네트워크

| 네트워크 | 연결 | 인터넷 |
| --- | --- | --- |
| `<사이트>-backend` | 앱, DB | 없음 |
| `<사이트>-imaging` | 앱, imaging | 없음 |
| `<사이트>-proxy` | Caddy, 앱 | 없음 |
| `<사이트>-edge` | Caddy, cloudflared | 없음 |
| `<사이트>-outbound` | 아웃바운드 프록시, 앱(이메일, 캐시 퍼지, AI 서비스 업체), 백업·업로드·알림 작업 | 없음. 바깥으로는 아웃바운드 프록시를 지나서만 |
| `<사이트>-ext` | Caddy, 사이트가 운영하는 추가 컨테이너. `EXTRA_HOSTS`를 지정한 사이트만(안내: `docs/environment/roles/proxy.md`의 "추가 호스트") | 없음 |
| `<사이트>-egress` | 아웃바운드 프록시, cloudflared | 있음 |

앱과 작업 컨테이너는 아웃바운드 프록시(`<사이트>-outbound`, HAProxy)가 허용한 곳에만 닿습니다. 허용 목록은 `kasl-render`가 `site.conf`와 `server.conf`에서 만들고(AI 서비스 업체, Cloudflare API, R2, 이메일 서버, 외부 DB), 사이트가 더 호출하는 바깥 API는 `site.conf`의 `OUTBOUND_EXTRA`에 추가합니다. 목록에 없는 곳을 호출하면 앱 로그에 `UnknownHostException`이 남습니다. 서버 방화벽도 서비스 사용자의 바깥 연결을 443과 정해진 포트로만 열어 둡니다([서버 준비의 "바깥 연결 포트와 터널 주소"](02-server-setup.md#바깥-연결-포트와-터널-주소)).

cloudflared와 앱은 같은 네트워크에 두지 않습니다. 앱은 Caddy의 고정 주소에서 온 요청만 받고 그 요청의 방문자 IP 헤더만 믿습니다. 터널 쪽이 뚫려도 방문자 IP를 꾸며 IP 접근 제어를 건너뛰지 못하게 하기 위해서입니다.

### Cloudflare Tunnel

Cloudflare 쪽 터널 설정에서 사이트 도메인({{site_domain}})과 media 도메인의 대상을 `http://<사이트>-caddy:8080`으로 둡니다([서버 준비](02-server-setup.md)). 터널 토큰은 비밀 값으로 서버에 등록합니다([비밀 값 넣기와 변경하기](03-secrets.md)). 토큰이 새면 다른 곳에서 커넥터를 실행해 요청 일부를 받을 수 있으므로, 침해가 의심되면 가장 먼저 변경합니다.

## 서버에 들어가는 법

운영자 PC에서 WireGuard를 켠 뒤 SSH로 들어갑니다. 서버 주소는 `10.88.<서버 번호>.1`입니다(서버 번호는 서버마다 다르고 운영 문서에서 관리합니다. 운영자 PC의 서버 파일 `deploy/servers/<별칭>.conf`의 `WG_ADDRESS`와 같습니다, [서버 준비](02-server-setup.md)).

```
ssh <자기 계정>@10.88.<번호>.1
```

들어온 뒤 `maint`, `kasl-cmd`, `kasl-deploy`, `kasl-secret`, `kasl-status`, `kasl-install-site`, `kasl-render`, `kasl-svc`는 그대로 칩니다. 도구가 스스로 `kasl` 사용자로 전환해 다시 실행하며, 이때 비밀번호를 묻지 않습니다. 실행한 사람은 자기 계정 이름으로 기록됩니다.

사이트의 서비스(앱, DB, Caddy, 터널, 백업·업로드 작업, 알림)를 확인하고 다시 시작할 때는 `kasl-svc`를 사용합니다. 유닛은 그 사이트의 것(`<사이트>-…`)만 받습니다.

```
kasl-svc status  <사이트>                              # 그 사이트의 모든 유닛·타이머와 컨테이너 목록
kasl-svc status  <사이트> <사이트>-app.service
kasl-svc logs    <사이트> <사이트>-app.service --since -1h  # --lines <수>, --follow도 됩니다
kasl-svc restart <사이트> <사이트>-app.service
kasl-svc start   <사이트> <사이트>-backup.service       # 작업을 바로 한 번 실행합니다
kasl-svc stop    <사이트> <사이트>-app.service
```

`kasl-svc`로 못 하는 일(`podman exec`, `podman run`, `app.env` 수정하기)은 `kasl-shell`로 `kasl` 사용자의 셸을 엽니다. sudo 비밀번호를 묻고, 사유는 서버 접속기록에 남습니다. 셸은 `exit`로 닫습니다.

서버의 셸은 15분 동안 입력이 없으면 스스로 닫히고 SSH 접속도 끝납니다(`timed out waiting for input: auto-logout`). 실행 중인 명령은 끊지 않습니다. 셸 안에서 `sudo -i`나 `kasl-shell`로 다시 연 셸은 안쪽부터 닫힙니다. `less`나 `top`처럼 화면을 차지한 프로그램이 떠 있으면 닫히지 않으므로 다 보았으면 끝냅니다.

```
kasl-shell --reason "app.env에 새 값 추가"
kasl-shell --reason "컨테이너 이미지 확인" -- podman images
```

`--` 뒤에 명령을 주면 그 명령 하나만 실행하고 끝나며, 명령도 기록에 남습니다. 이 설명서에서 "`kasl` 셸에서"라고 표기한 명령은 `kasl-shell`로 연 셸에서 칩니다. DB에는 `kasl-shell`이 아니라 `kasl-db`로 접속합니다. 방법과 남는 기록은 [서버 명령의 "DB에 직접 접속하기"](05-server-commands.md#db에-직접-접속하기)에 있습니다.
