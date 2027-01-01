---
title: 서버 준비
---

# 서버 준비

> **주의**: 비상 계정 `rescue`로 들어가는 방법은 일부만 실제 서버에서 확인했습니다. Lightsail은 같은 SSH 설정을 적용한 서버에 브라우저 SSH로 접속해 `sudo`까지 확인했지만, 본 설정(`server-setup`)을 끝까지 실행한 서버에서는 확인하지 못했습니다. EC2의 Session Manager에서 `su - rescue`로 들어가는 것은 확인하지 못했습니다. 실제 보안 키로 하는 접속과 Windows에서 하는 접속도 확인하지 않았습니다. 운영자가 모두 들어가지 못할 때 서버를 되살리는 길이 이 계정뿐이므로, **검증용 서버에서 `rescue`로 들어가 `sudo`까지 되는 것을 확인하기 전에는 운영 서버로 사용하지 않습니다**. 확인하는 때는 4절의 본 설정을 마친 뒤, 사이트를 공개하기 전입니다.

새 서버를 만들어 사이트를 처음 실행하기까지의 순서입니다. 차례는 다음과 같습니다.

1. 준비물 갖추기
2. 시작 스크립트 만들기(`ops prepare server`)와 서버 만들기
3. 서버 공개 키 확인과 첫 운영자의 sudo 비밀번호 정하기. 24.04로 만든 서버(Lightsail)는 여기에서 이 장의 "Ubuntu 26.04로 업그레이드하기"를 먼저 진행합니다
4. 서버 파일 만들기(`ops add server`)와 본 설정(`server-setup`)
5. Cloudflare Tunnel과 R2 버킷 만들기
6. [비밀 값 넣기](03-secrets.md#처음-넣기)
7. 사이트 설치(`kasl-install-site`)
8. [백업 저장소 만들기](06-backup-restore.md#백업-저장소-만들기-사이트를-열-때-한-번)
9. [첫 배포](04-deploy.md)와 첫 관리자 링크
10. 마무리(22번 닫기, `server-check`)

## 지원하는 운영체제

**Ubuntu 26.04 LTS(x86_64)만 지원합니다.** 서버 도구에 Podman 5 이상이 필요합니다. 다른 버전에서 본 설정을 실행하면 서버를 변경하지 않고 중단하며, 현재 버전과 필요한 버전을 알립니다.

| 서버 | 만드는 방법 |
| --- | --- |
| EC2 | Ubuntu 26.04 이미지로 만듭니다 |
| Lightsail | 서울 리전에는 Ubuntu 26.04가 없습니다(2026-12-31 기준). 24.04로 만들고, 서버 도구를 설치하기 전에 26.04로 업그레이드합니다(3절의 뒤). 26.04를 선택할 수 있으면 26.04로 만듭니다 |

Debian과, Ubuntu 24.04에 외부 저장소의 Podman을 설치하는 방법은 지원하지 않습니다.

## 1. 준비물

| 준비물 | 내용 |
| --- | --- |
| AWS 계정 | 작은 사이트는 Lightsail, 큰 사이트는 EC2. 디스크 암호화(EBS 기본 암호화)를 활성화합니다. 새로 가입하면 아래 "AWS에 새로 가입할 때"를 먼저 읽습니다 |
| Cloudflare 계정 | 사이트 도메인의 DNS, Tunnel, R2 버킷 둘(백업, 감사). 계정은 보안 키 MFA만 허용하고 멤버를 최소로 둡니다. 버킷 잠금은 계정 관리 권한으로 풀 수 있기 때문입니다 |
| 이메일 발송 | AWS SES(서울 리전)의 **SMTP 자격 증명**. 발신 주소는 사이트 도메인의 `no-reply@`이고 도메인 인증(DKIM)을 마쳐 둡니다. 자체 이메일 서버(SMTP)를 사용하면 그 서버의 주소와 발송 전용 자격 증명을 받습니다([역할 변경하기](10-roles.md)) |
| 운영자 PC | SSH 키(아래 "접속 방식 선택하고 SSH 키 만들기"), WireGuard, JDK 25, Podman, KeePassXC(`keepassxc-cli`). 리눅스·macOS·Windows 모두 됩니다(리눅스 밖은 확인 필요) |
| 보안 키 또는 휴대폰의 인증 앱 | 서버에 접속할 때 사용합니다. 하드웨어 보안 키(권장)와, 일반 SSH 키에 OTP를 함께 사용하는 방식 가운데 운영자마다 하나를 선택합니다. OTP를 선택하면 시간 기준 6자리 번호(TOTP)를 지원하는 앱(Google Authenticator, Microsoft Authenticator, Aegis 등)을 설치합니다 |
| 비밀 값 보관소 | KeePassXC 파일(2.7.4 이상). 사이트마다 보관소 파일을 따로 두고, 서버마다 그룹 `<사이트>/<서버 별칭>`을 두어 항목 제목을 비밀 값의 이름과 같게 합니다([비밀 값 넣기와 변경하기](03-secrets.md)) |
| 사이트 프로젝트 폴더 | `deploy/site.conf`(아래 "사이트 설정"), 이 PC에만 두는 서버 파일 `deploy/servers/<별칭>.conf`(4절)와 릴리스 파일([배포](04-deploy.md)). 운영자 PC의 명령(`ops prepare server`, `ops add server`, `ops install server-tools`, `ops push secrets`, `ops deploy`, `release`)은 사이트 프로젝트 폴더에서 `./kasl <명령>`(Windows PowerShell은 `.\kasl.cmd <명령>`, 명령 프롬프트는 `kasl <명령>`)으로 실행합니다. `./kasl`은 개발 PC와 운영자 PC의 명령이고, 운영 서버에서 사용하는 서버 명령은 `kasl-cmd`([서버 명령](05-server-commands.md))입니다. 사이트 프로젝트는 개발자가 KASL의 새 사이트 생성기로 만듭니다(KASL 저장소의 `docs/site-guide/new-site.md`) |
| KASL 서버 도구 번들 | 따로 만들지 않습니다. `./kasl`이 처음 실행할 때 사이트의 KASL 버전(`gradle.properties`의 `kaslVersion`)과 같은 버전의 번들을 받아 `build/kasl-dev/share/kasl-infra-server.tar.gz`에 둡니다 |
| 서버 번호 | WireGuard 대역 `10.88.<번호>.0/24`에 사용하는 번호. 운영자 PC가 여러 서버(한 사이트의 개발·운영 서버, 여러 사이트)에 함께 연결하므로 **서버마다** 겹치지 않게 운영 문서에서 관리합니다. `./kasl ops check site-conf`가 이 PC의 서버 파일끼리 겹치는지 확인합니다 |

### AWS에 새로 가입할 때

가입 방식이 둘이고, 어느 쪽으로 가입했는지에 따라 서울 리전(`ap-northeast-2`)을 바로 사용할 수 있는지가 달라집니다. **"Sign up for AWS (advanced)"로 가입하고 유료 플랜(Paid plan)을 선택합니다.** 리전을 직접 선택할 수 있습니다.

새 가입 방식 "Sign up for AWS (new)"는 연락처의 국가로 리전을 정합니다. 한국은 시드니(`ap-southeast-2`)이고 연락처를 변경해도 변경되지 않습니다. 이미 이 방식으로 가입했으면 다음 순서로 서울 리전을 사용할 수 있습니다.

1. AWS Settings(`https://settings.aws.com`)에서 계정을 유료 플랜으로 업그레이드합니다.
2. AWS Settings의 "Projects" › "Actions" › "Explore advanced features"에서 고급 기능을 활성화합니다. **되돌릴 수 없습니다.** 지출 한도(spend limit)도 없어지므로 예산 알림(AWS Budgets)을 따로 설정합니다.
3. 조직의 서비스 제어 정책(SCP)에서 `RegionFloor` 문에 `ap-northeast-2`를 추가합니다.

되돌릴 수 없는 단계가 있으므로, 아직 서버를 만들지 않았으면 "advanced"로 새로 가입하는 편이 간단합니다.

출처: [Compare sign-up options](https://docs.aws.amazon.com/accounts/latest/reference/sign-up-for-aws.html), [AWS Regions for your projects](https://docs.aws.amazon.com/accounts/latest/reference/project-regions.html), [Activate advanced AWS features](https://docs.aws.amazon.com/accounts/latest/reference/activate-advanced-features.html)

<!-- 확인 필요: 위 내용은 AWS 문서로만 확인했다(2026-12-31). 실제 가입 화면과 RegionFloor 수정은 해 보지 않았다 -->

### 접속 방식 선택하고 SSH 키 만들기

개인정보를 처리하는 서버에 외부에서 접속할 때는 안전한 인증수단이 필요합니다(「개인정보의 안전성 확보조치 기준」 제6조 제2항). 운영자마다 다음 가운데 하나를 선택합니다. 두 방식을 함께 등록하지는 않고, 나중에 변경할 수 있습니다.

| 접속 방식 | 접속할 때 | 특징 |
| --- | --- | --- |
| **보안 키**(`security-key`, 권장) | 보안 키를 터치합니다 | 키를 복사할 수 없어 PC가 침해되어도 키가 유출되지 않습니다. 제품을 구매해야 합니다 |
| **일반 키와 OTP**(`otp`) | SSH 키를 사용하고, 휴대폰 인증 앱의 6자리 번호를 입력합니다 | 제품을 구매하지 않아도 됩니다. 키 파일이 유출되어도 번호가 없으면 접속할 수 없지만, 키와 번호를 함께 가로채 바로 사용하는 공격은 방지하지 못합니다 |

어느 방식이든 WireGuard에 연결한 상태에서만 접속할 수 있고, 계정 비밀번호로는 접속할 수 없습니다.

#### 일반 키 만들기 (OTP 방식)

자기 PC에서 만들고, 키 파일을 보호하는 암호(passphrase)를 설정합니다.

```
ssh-keygen -t ed25519
```

OTP의 비밀 값은 여기서 만들지 않습니다. 첫 운영자는 4절의 본 설정에서, 그 뒤의 운영자는 처음 접속할 때 서버가 표시하는 화면에서 휴대폰에 등록합니다(4절 "OTP 등록하기").

#### 보안 키로 만들기

자기 PC에서 만듭니다. 보안 키를 꽂고 실행하면 PIN을 입력하거나 키를 터치하라는 안내가 표시됩니다.

```
ssh-keygen -t ed25519-sk
```

개인 키 파일과 공개 키 파일(`.pub`)이 생깁니다. 서버에는 공개 키만 등록합니다. 운영체제에 포함된 OpenSSH가 보안 키를 지원하지 않으면 이 명령이 실패하므로 먼저 아래를 확인합니다.

| 운영체제 | 조건 | 확인하는 명령 |
| --- | --- | --- |
| 리눅스 | OpenSSH 8.2 이상(보안 키를 지원하게 빌드된 배포판 패키지) | `ssh -V` |
| macOS | 기본으로 포함된 OpenSSH는 보안 키를 지원하지 않아 `No FIDO SecurityKeyProvider specified`로 실패할 수 있습니다. Homebrew의 OpenSSH를 설치하고(`brew install openssh`) 새 터미널을 엽니다 | `which ssh-keygen`이 `/usr/bin/ssh-keygen`이 아니라 Homebrew의 경로(Apple Silicon은 `/opt/homebrew/bin/ssh-keygen`)를 출력합니다. `which ssh`도 같습니다 |
| Windows | OpenSSH 클라이언트 8.9 이상. 낮으면 Windows 업데이트를 하거나 [Win32-OpenSSH](https://github.com/PowerShell/Win32-OpenSSH/releases)의 새 버전을 설치합니다 | `ssh -V` |

YubiKey는 펌웨어 5.2.3 이상이어야 `ed25519-sk` 키를 만들 수 있습니다(`ykman info`로 확인). 키를 만든 뒤에는 접속도 같은 OpenSSH로 해야 합니다.

출처: [Yubico: Securing SSH with FIDO2](https://developers.yubico.com/SSH/Securing_SSH_with_FIDO2.html)

<!-- 확인 필요: macOS와 Windows의 조건은 위 문서와 공개된 자료로만 확인했다. 실제 macOS와 Windows에서 키를 만들고 접속해 보지 않았다 -->

#### PC에 SSH 키가 여러 개일 때

서버는 한 접속에서 인증을 세 번까지만 받습니다. ssh-agent나 `~/.ssh`에 다른 키가 여러 개 있으면 그 키를 먼저 보내다가 `Too many authentication failures`로 연결이 닫힙니다. 이때는 자기 PC의 `~/.ssh/config`에 서버에서 사용할 키를 지정합니다. 운영자 PC의 명령(`ops …`)도 이 설정을 사용합니다.

```
Host 10.88.<번호>.1
    IdentityFile ~/.ssh/id_ed25519
    IdentitiesOnly yes
```

`IdentityFile`에는 위에서 만든 개인 키의 경로를 입력합니다(보안 키는 `~/.ssh/id_ed25519_sk`). 서버 파일의 `SSH_HOST`에 별칭을 입력했으면 `Host`에도 그 별칭을 사용합니다.

### 사이트 설정 (`deploy/site.conf`)

`deploy/site.conf`는 개발자가 새 사이트 생성기로 사이트를 만들 때 함께 생깁니다(사이트 코드, 두 도메인, 방문자 접속 로그를 삭제하는 날수는 생성기에 답한 값). 서버 규모처럼 서버마다 다른 값은 이 파일에 없고 4절의 서버 파일에 둡니다. 자체 장비·외부 DB를 사용하면 역할 스위치를 수정하고([역할 변경하기](10-roles.md)), 운영자 PC의 사이트 프로젝트 폴더에서 확인합니다.

```
./kasl ops check site-conf
```

모르는 이름·값이나 맞지 않는 조합, 백엔드 의존성과 다른 `MODULES`, 앱의 업로드 요청 한도보다 작은 `UPLOAD_MAX_MIB`는 `[문제]`로, 자체 구성으로 변경한 역할은 `[알림]`으로 표시됩니다. 이 PC의 서버 파일(4절)도 함께 확인합니다. 수정했으면 커밋합니다.

```
deploy/site.conf: 문제 없음
[알림] 등록된 서버가 없습니다(deploy/servers/, 각자의 PC에만 둡니다).
  새 서버            ./kasl ops add server <별칭>
  이미 설치된 서버   ./kasl ops add server --from-server <자기 계정>@<주소>
```

나중에 선택 모듈을 추가하거나 제거하면 `MODULES`도 수정합니다. 수정하지 않으면 `ops check site-conf`가 실패합니다. 이 파일이 없으면 사이트 빌드가 중단됩니다(지웠다면 `git restore deploy/site.conf`).

Quadlet·Caddy 템플릿, 외부 이미지 목록, 규모별 값은 사이트 프로젝트에 없습니다. 같은 버전의 서버 도구 번들에 포함되어 있고 4절의 본 설정이 서버의 `/opt/kasl/deploy/`에 둡니다.

### 서버 디스크의 크기

서버를 만들 때 정합니다. 나중에 줄일 수는 없고, 늘리는 방법은 클라우드마다 다릅니다. EC2는 볼륨의 크기를 늘리고, Lightsail은 서버의 스냅샷으로 더 큰 요금제의 서버를 새로 만듭니다.

| 규모(`SIZE`) | 권장 크기 | 업로드 파일의 기준 |
| --- | --- | --- |
| `standard`(메모리 4GB) | **80GB** | 약 10GB까지 |
| `large`(메모리 8GB 이상) | **160GB** | 약 40GB까지 |

Lightsail은 요금제에 디스크 크기가 정해져 있고, 메모리 4GB 요금제가 80GB, 8GB 요금제가 160GB입니다. EC2는 같은 크기의 EBS 볼륨을 지정합니다.

계산한 근거입니다. 디스크 사용률이 80%를 넘으면 알림이 오므로, 합계가 디스크의 80%(64GB, 128GB) 안에 들어야 합니다.

| 구성 요소 | `standard` | `large` | 근거 |
| --- | --- | --- | --- |
| 운영체제와 패키지, 스왑 | 8GB | 8GB | 스왑 1GB와 journald 최대 500MB는 설정 값. 나머지는 추정 |
| 컨테이너 이미지 | 4GB | 4GB | 개발 PC에서 측정한 압축을 푼 크기: DB 약 0.5GB, 이미지 변환 약 0.3GB, 그 밖은 하나에 0.1GB 이하. 앱 이미지(현재와 직전)와 업그레이드할 때 함께 있는 이전 이미지는 추정 |
| 백신 서명 | 1GB | 1GB | 추정 |
| DB | 3GB | 10GB | 추정(첨부 파일은 DB에 없습니다) |
| DB 덤프 | 6GB | 20GB | 서버에 매일 덤프 3개와 배포 직전 덤프 3개를 보관합니다. 덤프 하나를 DB의 3분의 1로 추정 |
| 접속 로그 | 3GB | 5GB | 추정. 압축하지 않고 `ACCESS_LOG_KEEP_DAYS` 동안 보관합니다. 하루 5만 요청에 한 줄 600바이트면 하루 30MB, 93일에 약 3GB |
| 업로드 파일 | 10GB | 40GB | 사이트마다 다릅니다. 변환한 이미지를 포함합니다 |
| 복구할 때의 여유 | 11GB | 44GB | 복구는 백업의 업로드 파일 전체와 덤프를 한 번 더 추출합니다 |
| **합계** | **46GB** | **132GB** | |

`large`의 합계는 복구하는 동안 80%를 잠시 넘습니다. 평소의 합계는 88GB입니다. 업로드 파일이 기준보다 많으면 늘어나는 양의 **두 배**를 디스크에 추가합니다(보관하는 파일과 복구할 때의 사본).

> **참고**: "추정"은 실제 운영 서버에서 측정하지 않은 값입니다. 사이트를 공개한 뒤 `sudo du -xh --max-depth=2 /srv/<사이트> | sort -h | tail`로 실제 크기를 확인합니다.

출처: [Lightsail instance bundles](https://docs.aws.amazon.com/lightsail/latest/userguide/amazon-lightsail-bundles.html)(2026-12-31 확인)

<!-- 확인 필요: 운영체제, 앱 이미지, 백신 서명, DB와 덤프의 비율, 접속 로그 한 줄의 크기를 첫 운영 서버에서 측정해 위 표를 수정한다 -->

Ubuntu 24.04를 26.04로 업그레이드하는 동안에는 패키지를 다운로드하고 이전 파일과 새 파일이 함께 있어 여유 공간이 더 필요합니다. Ubuntu 문서는 수 GB의 여유를 권합니다. 서버 도구를 설치하기 전에 업그레이드하므로 위 표의 이미지, DB, 업로드 파일이 아직 없고, 권장 크기면 공간을 추가하지 않아도 됩니다. 업그레이드하기 전에 `/`의 여유가 5GB 이상인지 확인합니다(5GB는 추정입니다).

## 2. 서버 만들기

운영자 PC의 사이트 프로젝트 폴더에서 시작 스크립트를 만듭니다. `prod`는 서버를 가리키는 별칭입니다(4절).

```
./kasl ops prepare server prod
```

값을 묻고 서버와 같은 규칙으로 검사한 뒤, 사이트의 KASL 버전과 같은 서버 도구 번들의 원본을 채워 `deploy/servers/prod.user-data.sh`에 둡니다. 이 PC에만 두는 파일입니다(`.gitignore`에 있습니다). 서버를 만드는 사람이 **첫 운영자**가 되고, root 작업까지 하는 권한을 받습니다. 그 뒤의 운영자는 서버에서 명령으로 추가합니다(아래 "운영자를 추가하거나 제외할 때").

꼭 채울 값은 넷입니다. `WG_PORT`는 묻지 않습니다. 변경할 때만 `--set WG_PORT=<포트>`를 추가합니다.

| 값 | 내용 |
| --- | --- |
| `FIRST_OPERATOR` | 이 서버에서 사용할 자기 계정 이름(영문 소문자로 시작하고 소문자·숫자·`-`로 2~31자. 예: `kim`). 접속기록에 이 이름이 남으므로 `admin`처럼 여러 사람이 함께 사용하는 이름은 받지 않습니다 |
| `FIRST_OPERATOR_SSH_KEY` | 자기 SSH 공개 키. 명령이 접속 방식을 먼저 묻고 그 방식의 키만 받습니다(보안 키는 `sk-ssh-ed25519@openssh.com`, OTP 방식은 `ssh-ed25519`로 시작). 이름이 `.pub`로 끝나는 파일의 내용 한 줄입니다. 키의 종류가 접속 방식이 되므로 OTP와 관련해 입력할 값은 없습니다 |
| `FIRST_OPERATOR_WG_KEY` | 자기 PC의 WireGuard 공개 키(44자). WireGuard 앱의 "공개 키"나 `wg pubkey`가 출력한 값입니다. `wg genkey`가 만든 값은 개인 키이므로 입력하지 않습니다. 개인 키로 보이는 값이면 명령이 한 번 더 확인합니다 |
| `SERVER_NUMBER` | 서버 번호 0~255(1절). 이 PC의 다른 서버가 사용하는 번호는 받지 않습니다. 4절의 서버 파일에 입력하는 `WG_ADDRESS=10.88.<번호>.1`과 같은 번호입니다 |
| `WG_PORT` | (변경할 때만) WireGuard 포트. 기본 51820 |

묻지 않고 만들 때는 `--set 이름=값 … --yes`를 사용합니다. 값을 변경해 다시 만들려면 만든 파일을 삭제하고 다시 실행합니다.

만든 파일의 내용을 모두 Lightsail·EC2의 시작 스크립트(user data)로 입력하고 Ubuntu 26.04(x86_64) 서버를 만듭니다. Lightsail에 26.04가 없으면 24.04로 만듭니다. 시작 스크립트는 두 버전에서 모두 동작합니다. 이 스크립트는 첫 운영자의 계정, WireGuard와 서버 키, 최소 방화벽을 만들고 권한 부여 기록의 첫 줄을 남깁니다. 값이 비었거나 형식이 틀리면 서버를 변경하지 않고 이유를 `/root/kasl-user-data-error.txt`에 남깁니다. 명령이 미리 검사하므로 직접 수정했을 때만 생기는 일입니다. 패키지를 다운로드하지 못한 경우처럼 중간에 실패해도 중단된 명령을 같은 파일에 남깁니다. 두 경우 모두 서버를 삭제하고 다시 만듭니다(값이 틀렸으면 수정합니다). 클라우드가 이 스크립트 앞에 자체 스크립트를 추가해 `/bin/sh`로 실행해도 동작합니다.

> **주의**: 시작 스크립트에는 비밀 값을 포함하지 않습니다. 인스턴스 메타데이터로 남기 때문입니다. 위 값은 모두 공개해도 되는 값입니다. 운영자의 실제 이름은 여기에 입력하지 않고 본 설정 뒤에 기록합니다.

**EC2는 서버를 만들 때 인스턴스 역할을 연결합니다.** 비상 접속에 사용하는 Session Manager는 이 권한이 없으면 서버에 접속하지 못합니다. 서버를 만든 뒤에도 연결할 수 있지만, 서버에 들어갈 수 없게 된 뒤에 알게 되면 늦습니다.

1. IAM 관리 화면의 "Roles" › "Create role"에서 "AWS service"와 "EC2"를 선택합니다.
2. 권한 정책은 `AmazonSSMManagedInstanceCore` 하나만 추가하고 이름을 정해 만듭니다.
3. 서버를 만드는 화면의 "Advanced details" › "IAM instance profile"에서 그 역할을 선택합니다. 이미 만든 서버는 "Actions" › "Security" › "Modify IAM role"에서 연결합니다. 적용되기까지 시간이 걸릴 수 있습니다.

계정에 Systems Manager의 기본 호스트 관리 구성(Default Host Management Configuration)을 활성화했으면 역할을 연결하지 않아도 됩니다. 서버와 같은 리전에서 활성화해야 하고 IMDSv2를 사용하는 서버에만 적용됩니다. Lightsail에는 이 단계가 없습니다.

출처: [Configure instance permissions required for Systems Manager](https://docs.aws.amazon.com/systems-manager/latest/userguide/setup-instance-permissions.html)

### 고정 IP 연결하기

서버를 만들면 **바로** 고정 IP를 연결합니다. 연결하지 않으면 서버를 중지했다가 시작할 때 공인 IP가 변경되어, 운영자의 WireGuard 설정에 있는 주소로는 접속할 수 없습니다. 고정 IP는 서버와 같은 리전에 만듭니다.

| 서버 | 하는 일 | 요금 |
| --- | --- | --- |
| Lightsail | 왼쪽 메뉴 "Networking" › "Create static IP"에서 리전과 서버를 선택하고 이름을 입력해 만듭니다. 만들면서 서버에 연결됩니다 | 서버에 연결된 동안은 무료이고, 연결하지 않은 고정 IP에는 요금이 부과됩니다 |
| EC2 | "Network & Security" › "Elastic IPs" › "Allocate Elastic IP address"로 할당한 뒤, 그 주소를 선택해 "Actions" › "Associate Elastic IP address"에서 서버(Instance)에 연결합니다 | 연결 여부와 관계없이 부과됩니다 |

연결하면 서버의 공인 IP가 이 주소로 변경됩니다. 뒤의 단계에서 "공인 주소"는 모두 이 고정 IP입니다. 서버를 삭제할 때는 고정 IP도 함께 삭제(EC2는 Release)해야 요금이 부과되지 않습니다.

출처: [Lightsail: Create and attach a static IP](https://docs.aws.amazon.com/lightsail/latest/userguide/lightsail-create-static-ip.html), [EC2: Elastic IP addresses](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/working-with-eips.html)

### AWS 방화벽 설정하기

AWS 방화벽(Lightsail 방화벽 또는 EC2 보안 그룹)은 WireGuard UDP 포트만 엽니다.

**Lightsail**은 서버의 "Networking" 탭에 있는 "Firewall rules" 표 하나에 IPv4와 IPv6의 규칙이 함께 표시됩니다. Ubuntu 서버는 22번과 80번이 모든 주소에 열린 채로 만들어집니다. 다음과 같이 수정합니다.

| 규칙 | 할 일 |
| --- | --- |
| HTTP, TCP 80 | 삭제 |
| SSH, TCP 22(모든 주소) | 모든 주소를 삭제하고 브라우저 SSH에만 허용(아래). 다음 단계에 필요하므로 남겨 두고, 10절에서 삭제 |
| Custom, UDP 51820(`WG_PORT`를 변경했으면 그 포트) | 추가 |

22번 규칙을 수정하는 순서입니다.

1. 규칙의 "Source IP addresses"에서 "Anywhere IPv4"와 "Anywhere IPv6"를 "Remove"로 삭제합니다. 이 항목이 있으면 다음의 선택을 변경할 수 없습니다.
2. "Lightsail browser SSH client"의 "Enable IPv4"만 선택하고 저장합니다. 표에 `Lightsail browser SSH only`로 표시됩니다.

22번을 모든 주소에 열어 두지 않는 이유가 있습니다. 브라우저 SSH의 인증서는 접속하는 주소를 제한하지 않고, 그 인증서를 서명하는 CA를 여러 서버가 함께 사용할 가능성이 있습니다. 다른 서버용으로 발급된 인증서를 이 서버가 받아들일 수 있다고 보고, 접속할 수 있는 곳을 방화벽에서 제한합니다.

**EC2**는 보안 그룹의 인바운드 규칙이 UDP 51820(`WG_PORT`를 변경했으면 그 포트) 하나만 있는지 확인하고, 서버를 만들 때 추가된 SSH(22) 등 다른 규칙은 IPv4와 IPv6 모두 삭제합니다.

출처: [Lightsail: Control instance traffic with firewalls](https://docs.aws.amazon.com/lightsail/latest/userguide/understanding-firewall-and-port-mappings-in-amazon-lightsail.html)

<!-- 확인 필요: 고정 IP와 EC2의 메뉴 이름은 AWS 문서로만 확인했다. Lightsail의 방화벽은 실제 화면에서 확인했다(2026-12-31. AWS 문서는 이전 화면을 설명한다) -->

## 3. 서버 공개 키 확인과 sudo 비밀번호

1. 첫 운영자가 브라우저 SSH(Lightsail)나 SSM(EC2)으로 한 번 들어갑니다. 이때는 클라우드의 기본 계정으로 들어갑니다.

   브라우저 SSH의 화면에서는 한글이 깨져 표시됩니다. 글자는 정상이므로 화면의 내용을 복사해 PC의 편집기에 붙여 넣으면 읽을 수 있습니다. 시작 스크립트가 남기는 두 파일에는 같은 내용이 영문으로도 있습니다.

2. 서버의 WireGuard 공개 키를 확인합니다.

   ```
   sudo cat /root/kasl-wireguard-public-key.txt
   ```

   ```
   WireGuard server public key: <공개 키>
   WireGuard 서버 공개 키: <공개 키>
   ```

   시작 스크립트는 이 파일을 마지막에 만듭니다. 이 파일이 없으면 끝까지 실행되지 않은 것입니다. `cloud-init status`로는 판단하지 않습니다. 스크립트가 실패한 서버도 재부팅하면 `done`으로 바뀝니다. `sudo cat /root/kasl-user-data-error.txt`로 이유를 확인합니다. 두 파일이 모두 없으면 아직 실행 중이거나 스크립트가 실행되지 않은 것이므로 `sudo tail /var/log/cloud-init-output.log`를 확인합니다.

3. 자기 계정의 sudo 비밀번호를 정합니다(예: 계정이 `kim`이면). 자기만 아는 값으로 하고 다른 운영자에게 알리지 않습니다. SSH 로그인에는 사용하지 않고 root 작업에만 사용합니다.

   ```
   sudo passwd kim
   ```

4. 운영자 PC의 WireGuard에 터널을 하나 추가합니다. 첫 운영자의 설정 파일 전체는 다음과 같습니다.

   ```
   [Interface]
   PrivateKey = <자기 PC에서 만든 WireGuard 개인 키>
   Address = 10.88.<번호>.2/32

   [Peer]
   # <사이트> prod
   PublicKey = <2번에서 확인한 서버의 WireGuard 공개 키>
   AllowedIPs = 10.88.<번호>.1/32
   Endpoint = <서버의 고정 IP>:51820
   ```

   - `<번호>`는 2절의 `SERVER_NUMBER`입니다. 첫 운영자의 주소는 끝이 `.2`, 서버의 주소는 `.1`입니다.
   - `PrivateKey`는 2절의 `FIRST_OPERATOR_WG_KEY`에 입력한 공개 키의 짝입니다. 새로 만들면 서버에 등록된 공개 키와 맞지 않아 연결되지 않습니다.
   - `AllowedIPs`는 터널로 보낼 주소입니다. 서버의 주소 하나만 입력합니다. `0.0.0.0/0`으로 입력하면 PC의 모든 통신이 서버로 가서 인터넷에 연결되지 않습니다.
   - `WG_PORT`를 변경했으면 `Endpoint`의 포트도 같은 값으로 입력합니다.

   Windows와 macOS는 WireGuard 앱에서 빈 터널을 추가해 입력합니다. 앱이 키를 새로 만들어 채우므로, 2절에서 공개 키를 만들 때 추가한 터널이 있으면 그 터널을 수정합니다. 리눅스는 `/etc/wireguard/<이름>.conf`(이름은 15자까지, 권한 0600)에 저장하고 `sudo wg-quick up <이름>`으로 연결합니다.

   두 번째 운영자부터는 `server-operators add`가 같은 형식의 설정을 만들어 보여 줍니다(아래 "운영자를 추가하거나 제외할 때").

   <!-- 확인 필요: 실제 서버와 이 설정으로 연결해 보지 않았다. 서버 쪽 설정(infra/server/server/user-data.sh)과 server-operators가 출력하는 설정에 맞춰 적었다 -->
5. WireGuard를 연결하고 `ssh kim@10.88.<번호>.1`(자기 계정)로 들어가지는지 확인합니다. 4절의 본 설정이 기본 계정의 접속을 없애므로, 이 접속이 되기 전에는 다음으로 넘어가지 않습니다. OTP 방식이어도 이 접속은 OTP를 묻지 않습니다. OTP는 4절의 본 설정에서 등록하고, 그 뒤로는 OTP 없이 접속할 수 없습니다. 본 설정도 WireGuard로 자기 계정에 로그인한 접속에서 실행해야 기본 계정의 접속을 없앱니다. 다른 접속에서 실행하면 이유를 알리고 그대로 둡니다.

### Ubuntu 26.04로 업그레이드하기

24.04로 만든 서버만 합니다. **서버 도구를 설치하기 전에** 합니다. `. /etc/os-release && echo "$PRETTY_NAME"`이 `Ubuntu 26.04`로 시작하면 4절로 넘어갑니다. 한 시간 정도를 비워 두고, 끝날 때까지 다른 작업을 하지 않습니다.

1. **접속을 확인합니다.** 위 5번처럼 WireGuard로 자기 계정에 들어가지고 `sudo`가 되는지 확인합니다. 업그레이드 뒤에 문제가 생겼을 때 원인을 구분할 수 있습니다.
2. **스냅샷을 만듭니다.** Lightsail은 서버의 "Snapshots" 탭에서 "Create snapshot"을 선택하고 완료될 때까지 기다립니다. 업그레이드는 취소할 수 없으므로 이 스냅샷이 되돌리는 유일한 방법입니다.
3. **지금 버전의 패키지를 모두 갱신하고 재부팅합니다.** 갱신할 패키지가 남아 있으면 업그레이드가 시작되지 않습니다.

   ```
   sudo apt update
   sudo apt -o APT::Get::Always-Include-Phased-Updates=true dist-upgrade
   df -h /
   sudo reboot
   ```

4. **다시 접속해 업그레이드합니다.** 메모리 4GB 서버에서 14분쯤 걸립니다(3번의 갱신과 재부팅 제외).

   ```
   sudo do-release-upgrade
   ```

   `New release '26.04… LTS' available`이 표시되는지 확인합니다. 진행하는 동안의 질문에는 다음과 같이 답합니다.

   | 질문 | 답변 |
   | --- | --- |
   | `Continue running under SSH?` | `y`. 예비 SSH가 1022번에서 실행된다고 안내합니다. 서버 방화벽과 AWS 방화벽이 차단하므로 외부에서는 접속할 수 없고, **1022번을 열지 않습니다**. 접속이 끊겼을 때의 방법은 아래에 있습니다 |
   | `Do you want to start the upgrade?` | 삭제되는 패키지에 `openssh-server`, `wireguard-tools`, `nftables`, `sudo`가 없는지 확인하고 `y`. `d`를 입력하면 목록이 표시됩니다 |
   | `Configuration file '…'`와 `What would you like to do about it?` | **모두 `N`(현재 파일 유지, 기본값)**. 시작 스크립트가 변경한 `/etc/login.defs`는 반드시 표시됩니다. `/etc/nftables.conf`나 `/etc/ssh/sshd_config`가 표시되어도 같습니다. 새 파일로 교체하면 방화벽 규칙이나 접속 설정이 없어질 수 있습니다 |
   | 파란 화면의 설정 질문(`sshd_config`) | `keep the local version currently installed` |
   | 파란 화면의 설정 질문(키보드, `console-setup` 등) | 기본값 그대로 엔터 |
   | `Remove obsolete packages?` | `y` |
   | `System upgrade is complete`와 `Restart required` | `y`(재부팅). 재부팅해야 업그레이드가 끝납니다 |

5. **재부팅한 뒤 확인합니다.** WireGuard로 자기 계정에 다시 들어가 실행합니다.

   ```
   . /etc/os-release && echo "$PRETTY_NAME"
   apt-cache policy podman | grep Candidate
   sudo wg show wg0 listen-port
   sudo nft list ruleset | grep dport
   grep -E '^(UID_MAX|GID_MAX)' /etc/login.defs
   getent hosts ubuntu.com
   systemctl --failed
   ```

   버전이 `Ubuntu 26.04`로 시작하고, Podman의 `Candidate`가 5 이상이고, WireGuard 포트가 업그레이드 전과 같고, 방화벽 규칙이 표시되고, `UID_MAX`와 `GID_MAX`가 `19999`이고, `ubuntu.com`의 주소가 표시되고, 실패한 서비스가 `0 loaded units listed`이면 정상입니다. 브라우저 SSH로도 접속되는지 **반드시** 확인하고 4절로 넘어갑니다. AWS가 Ubuntu 26.04의 브라우저 SSH를 지원한다고 명시한 문서를 찾지 못했기 때문입니다.

**접속이 끊겼을 때**: 업그레이드는 서버의 `screen` 안에서 실행되므로 접속이 끊겨도 계속됩니다. 다시 접속해 아래 명령으로 같은 화면에 연결합니다. `do-release-upgrade`를 다시 실행하지 않습니다. 업그레이드 중에는 `Please install all available updates…`라며 거부합니다.

```
sudo screen -d -r ubuntu-release-upgrade-screen-window
```

연결할 화면이 없다고 표시되면 업그레이드가 끝났거나 중단된 것입니다. `sudo tail /var/log/dist-upgrade/main.log`와 위 5번의 버전으로 확인합니다. WireGuard로 접속되지 않으면 브라우저 SSH로 들어갑니다.

**실패했을 때**: 24.04로 되돌리는 명령은 없습니다. 스냅샷으로 서버를 새로 만듭니다.

1. Lightsail의 스냅샷에서 "Create new instance"로 서버를 만듭니다. 시작 스크립트는 입력하지 않습니다. 첫 운영자의 계정과 WireGuard 키는 스냅샷에 있습니다.
2. 고정 IP를 이전 서버에서 해제하고 새 서버에 연결합니다.
3. AWS 방화벽을 다시 설정합니다(2절). **방화벽 규칙은 스냅샷에서 복사되지 않습니다.**
4. 접속을 확인하고, 이전 서버를 삭제한 뒤 3번부터 다시 합니다.

WireGuard의 키와 주소가 같으므로 운영자 PC의 설정은 변경하지 않습니다. 아직 사이트를 설치하지 않은 서버이므로, 스냅샷을 사용하지 않고 2절부터 새로 만들어도 됩니다.

출처: [Ubuntu Server: Upgrade your release](https://ubuntu.com/server/docs/how-to/software/upgrade-your-release/), [Lightsail: Create an instance from a snapshot](https://docs.aws.amazon.com/lightsail/latest/userguide/lightsail-how-to-create-instance-from-snapshot.html)

**확인한 범위**

- 실제 Lightsail 서버(메모리 4GB, 24.04.5 → 26.04.1): KASL을 설치하지 않은 서버를 질문이 표시되지 않는 방식으로 업그레이드했습니다. 약 14분이 걸렸고, 재부팅한 뒤 실패한 서비스는 0개였습니다. `/etc/ssh/sshd_config`는 질문 없이 기존 파일이 유지되었고, 브라우저 SSH의 인증서 CA 파일과 접속도 그대로였습니다.
- 개발 환경의 컨테이너: 시작 스크립트를 실행한 24.04를 업그레이드해 운영자 계정과 WireGuard, 방화벽, SSH 설정이 유지되는 것을 확인했습니다.

> **주의**: 시작 스크립트나 KASL의 서버 도구를 설치한 실제 서버의 업그레이드는 아직 확인하지 않았습니다. 위 표의 질문도 실제 서버의 화면으로 확인하지 않았습니다. 검증용 서버에서 먼저 해 봅니다.

<!-- 확인 필요: 시작 스크립트를 실행한 실제 Lightsail의 업그레이드(WireGuard와 방화벽 유지, 표시되는 질문의 목록), KASL을 설치한 서버의 업그레이드, 스냅샷으로 만든 서버의 SSH 호스트 키가 변경되는지. 1022번 질문은 업그레이드 도구의 소스로만 확인했다 -->

## 4. 서버 파일과 본 설정 (`server-setup`)

### 서버 파일 만들기 (`ops add server`)

운영자 PC의 명령은 서버를 **별칭**(`prod`, `dev`처럼 영문 소문자로 시작하는 20자 이하)으로 지정합니다. 별칭마다 사이트 프로젝트에 서버 파일 `deploy/servers/<별칭>.conf`가 하나 있습니다. 서버의 접속 주소와 서버마다 다른 설정을 담고, 이 PC에만 둡니다(`.gitignore`에 있습니다). 비밀번호와 키는 기재하지 않습니다.

```
./kasl ops add server prod
```

질문마다 왜 묻는지와 나중에 변경할 수 있는지가 함께 표시됩니다. 2절에서 같은 별칭으로 시작 스크립트를 만들었으면 그때 답한 서버 번호와 계정이 기본값으로 나오고(엔터를 누르면 그대로 사용합니다), 변경한 WireGuard 포트도 서버 파일에 기록합니다. 시작 스크립트를 다른 PC에서 만들었으면 포트를 알 수 없으므로 기본값 51820으로 만들고 알립니다. 서버의 포트가 다르면 `--set WG_PORT=<포트>`를 추가하거나 만든 파일에 `WG_PORT=<포트>`를 입력합니다. 서버의 포트와 다른 값으로 본 설정을 실행하면 아무것도 변경하지 않고 중단됩니다.

| 질문 | 답변 |
| --- | --- |
| `PRODUCTION` | 운영 서버면 `yes`, 개발·검증 서버면 `no`. 운영 서버에는 배포·서버 도구 설치 때 별칭을 직접 입력해 확인합니다 |
| `WG_ADDRESS` | 서버의 WireGuard 주소 `10.88.<서버 번호>.1`(2절의 `SERVER_NUMBER`와 같은 번호). 이 PC에 등록된 다른 서버의 번호도 함께 표시됩니다 |
| `SSH_HOST` | 비우면 WireGuard 주소. `~/.ssh/config`의 Host 별칭을 사용해도 됩니다 |
| `SSH_USER` | 이 서버에서 사용하는 자기 계정(예: `kim`). 운영자마다 다르므로 다른 운영자의 서버 파일을 그대로 사용하지 않습니다 |
| `SIZE` | `standard`(4GB) 또는 `large`(8GB 이상) |
| `PROVIDER` | `lightsail` 또는 `ec2` |
| `EDGE_LISTEN`, `EDGE_TRUSTED` | `site.conf`가 `EDGE=external`이나 `PROXY=external`일 때만 묻습니다([역할 변경하기](10-roles.md)) |

```
서버 파일을 만들었습니다.

  서버 파일   deploy/servers/prod.conf

이어서 할 일
  서버 도구 설치   ./kasl ops install server-tools prod

이미 서버 도구를 설치한 서버라면
  이 파일을 삭제하고 서버의 기록을 받는 편이 서버와 어긋나지 않습니다.
    ./kasl ops add server --from-server <자기 계정>@<주소>
```

SSH 포트(`SSH_PORT`), 바깥으로 더 열 포트(`EGRESS_PORTS`), 터널 주소(`TUNNEL_ADDR`)는 묻지 않습니다. 필요하면 파일을 직접 수정하고 `./kasl ops check site-conf`로 확인합니다. 묻지 않고 만들 때는 `--set 이름=값 … --yes`를 사용합니다.

**다른 운영자가 이미 설치한 서버**는 묻고 답하지 않고 서버의 기록을 받아 만듭니다. 별칭은 서버에 기록된 것을 따릅니다. 서버가 다른 사이트로 설치되어 있으면 만들지 않습니다.

```
./kasl ops add server --from-server <자기 계정>@10.88.<번호>.1
```

처음 접속하는 서버면 `ssh`가 호스트 키 지문을 묻습니다. 서버를 설치한 사람이 적어 둔 지문(본 설정이 끝에 찍은 `SSH 호스트 키 지문`)과 **같을 때만** `yes`를 입력합니다. 서버가 스스로 말하는 기록은 실수를 잡을 뿐 가짜 서버를 가려내지 못합니다. 가짜 서버로 비밀 값이 가는 것을 방지하는 것은 이 확인뿐입니다.

### 본 설정

본 설정은 패키지, 자동 보안 업데이트, 커널 설정, sshd, 방화벽(nftables), 시간 동기화(chrony), 스왑 1GB, journald, `kasl` 사용자, sudo 규칙과 명령 기록, Podman, 사이트 폴더, ClamAV, 호스트 작업 타이머, 국내 IP 목록을 한 번에 갖춥니다. 같은 명령을 다시 실행해도 결과가 같습니다.

1. 운영자 PC의 사이트 프로젝트 폴더에서 서버 도구를 업로드하고 본 설정을 실행합니다.

   ```
   ./kasl ops install server-tools prod
   ```

   명령은 서버 파일과 `site.conf`로 `server-setup`의 인자를 만듭니다. 사람이 인자를 입력하지 않습니다. 업로드 검사·서버 백신이나 국내 IP 목록을 자체 구성으로 변경한 사이트(`site.conf`의 `MALWARE_SCAN=external`, `KR_IP=external`)는 ClamAV를 설치하지 않거나 갱신 타이머를 활성화하지 않는 인자가 자동으로 들어갑니다([역할 변경하기](10-roles.md)).

   명령은 먼저 서버의 기록(`/etc/kasl/setup.conf`)을 읽고, 번들의 버전과 서버에서 할 일을 표시한 뒤 확인을 받습니다. 운영 서버(`PRODUCTION=yes`)는 별칭을 직접 입력해야 하고 `--yes`를 받지 않습니다. 운영 서버가 아니면 `계속할까요? [y/N]`이고 `--yes`면 묻지 않습니다. 이어서 번들을 접속한 운영자의 홈 폴더에 풀고(`kasl-infra-server/`, 전에 푼 것은 삭제합니다) 서버에서 `sudo kasl-infra-server/server/server-setup <인자>`를 실행합니다. SSH 연결 하나를 함께 사용하므로 보안 키는 한 번 터치합니다(Windows는 접속마다). OTP 방식이면 처음 설치할 때 OTP 등록 화면이 먼저 표시됩니다(아래 "OTP 등록하기"). sudo 비밀번호는 사람이 입력합니다. 그래서 root 작업까지 하는 운영자만 실행할 수 있습니다. 다른 번들을 사용할 때는 `--bundle <파일>`을 지정합니다.

   ```
   서버 도구를 설치합니다.

     서버             prod (kim@10.88.<번호>.1, 운영 서버)
     도메인           <사이트 도메인>
     번들             build/kasl-dev/share/kasl-infra-server.tar.gz
     번들의 버전      KASL_VERSION=<KASL 버전>, COMMIT=<커밋>
     이 도구의 버전   <KASL 버전>

   서버에서 실행할 명령
       rm -rf kasl-infra-server && tar -xzf -
       sudo kasl-infra-server/server/server-setup --site <사이트> --name prod --production yes …

     server-setup은 서버의 OS 설정을 변경합니다. 같은 값으로 다시 실행해도 결과가 같습니다.
     root 작업까지 하는 운영자만 실행할 수 있습니다(sudo 비밀번호를 묻습니다). 서비스 작업 운영자라면 그 운영자에게 맡기세요.

   서버에 기록이 없습니다. 처음 설치합니다(기록: 운영 서버).

   운영 서버에 서버 도구를 설치합니다.
     사이트   <사이트>
     서버     prod
     도메인   <사이트 도메인>

   계속하려면 서버 별칭(prod)을 입력하세요:
   ```

   <!-- 확인 필요: 실제 서버에서 ops install server-tools를 돌려 보지 않았다(ssh -t로 부른 sudo의 비밀번호 입력, 연결 재사용으로 터치 한 번). 위 출력은 코드에서 옮겼다 -->

2. 서버 파일의 값이 서버의 기록과 다르면(예: 다른 운영자가 서버 규모를 변경했는데 이 PC의 파일은 옛 값) 표를 표시하고 중단합니다. 설치 때 넘기는 값(규모, 클라우드, WireGuard, 자체 장비, 바깥 연결)은 이 PC의 파일이 원본이므로, 서버를 이 파일의 값으로 변경하려면 값이 달라지는 이름을 모두 입력합니다. 다른 운영자가 서버를 변경한 것이라면 입력하지 않고 서버의 값을 받습니다(`./kasl ops add server --from-server …`, 지금 파일을 삭제한 뒤). 이때는 `--yes`로 넘어가지 않습니다.

   ```
   서버의 기록과 이 PC의 서버 파일(deploy/servers/prod.conf)이 다릅니다:
     SIZE               서버 large / 이 파일 standard

     다른 운영자가 서버를 변경했다면 서버의 값을 받으세요.
       ./kasl ops add server --from-server <자기 계정>@10.88.<번호>.1
     이 파일의 값으로 서버를 변경하려면 변경할 이름을 모두 입력하세요.
       SIZE

   바꿀 이름:
   ```

   서버의 기록이 다른 사이트이면 아무것도 하지 않고 중단합니다(서버 파일의 주소가 틀렸을 때).

3. 단계마다 `== 단계 이름`이 나오고, 변경한 파일은 `수정함:`으로 표시됩니다. 끝나면 다음과 같이 표시됩니다.

   ```
   == 패키지
   == 자동 업데이트, 커널 설정, journald, 시간 동기화
     수정함: /etc/apt/apt.conf.d/52kasl-unattended
   …
   == ClamAV
     서명을 처음 받습니다(몇 분 걸립니다)
   == 호스트 작업 유닛
   == 국내 IP 목록

   server-setup을 마쳤습니다 (<사이트>, 서버 prod, 운영 서버 yes, standard, lightsail).
   SSH 호스트 키 지문
     256 SHA256:<지문> root@<서버> (ED25519)

     팀이 믿는 곳(비밀 값 보관소의 이 서버 항목 메모 등)에 기록해 두세요.
     다른 운영자가 처음 접속할 때 ssh가 묻는 지문과 같을 때만 yes를 입력합니다.

   이어서 할 일
     ④ 운영자 PC의 사이트 프로젝트 폴더에서 비밀 값을 등록합니다.
          ./kasl ops push secrets prod
     ⑤ 이 서버에 사이트를 설치합니다.
          kasl-install-site <사이트> --deploy-dir <deploy 폴더> --server-conf <server.conf>
        그 뒤 운영자 PC에서 첫 배포를 합니다.
          ./kasl ops deploy prod <이미지>
     ⑥ AWS 방화벽에서 22번을 닫고 서버를 점검합니다.
          sudo server-check <사이트>
   ```

   서버는 받은 값을 `/etc/kasl/setup.conf`(root 소유, 비밀 아님)에 남깁니다. 사이트, 별칭, 운영 서버인지, 규모, 방화벽 값의 원본이고, 운영자 PC의 명령은 서버에 닿을 때마다 이 기록과 저장소·서버 파일을 대조해 엉뚱한 서버면 중단합니다. 끝에 찍힌 호스트 키 지문은 적어 둡니다(4절 "서버 파일 만들기"의 `--from-server`).

4. 처음 실행하면 비상 접속 계정을 만들었다는 경고가 표시됩니다. 비밀번호를 정하고 값은 보관소에 둡니다. **보관소에서 만든 20자 이상의 무작위 값**으로 합니다. 비상 접속을 하는 동안에는 브라우저 SSH의 인증서와 이 비밀번호가 서버를 보호하는데, 인증서는 다른 서버용으로 발급된 것도 받아들여질 수 있고 비밀번호의 입력 횟수에는 제한이 없기 때문입니다.

   ```
   경고: 비상용 계정 rescue를 만들었습니다. sudo 비밀번호를 정하세요: passwd rescue (서버 밖 비밀 값 보관소에서 만든 20자 이상의 무작위 값)
   ```

   ```
   sudo passwd rescue
   ```

5. 첫 운영자의 사람 이름을 기록합니다. 접속기록의 계정이 누구인지 이 기록으로 확인합니다.

   ```
   sudo server-operators change kim --person "<이름>" --reason "이름 기록"
   ```

6. root 작업까지 하는 운영자를 한 명 더 추가합니다(아래 "운영자를 추가하거나 제외할 때"). 한 명뿐이면 보안 키나 휴대폰을 분실했을 때 비상 접속만 남습니다.

본 설정은 WireGuard와 SSH로 들어올 수 있는 root 작업 운영자가 한 명도 없으면 아무것도 변경하지 않고 중단합니다.

> **참고**: SSH 접속을 좁히는 일과 기본 계정 `ubuntu`의 sudo와 키를 없애는 일은 root 작업 운영자가 자기 계정으로 들어와 실행했을 때만 합니다. `SSH 접속을 좁히지 않았습니다`나 `ubuntu 계정을 그대로 두었습니다`는 경고가 표시되면 자기 계정으로 접속해 같은 명령을 다시 실행합니다. EC2의 `SSM 에이전트의 sudo 규칙(…)을 그대로 두었습니다`는 경고도 같습니다.

### OTP 등록하기

OTP 방식의 운영자만 합니다. 등록 화면은 다음 두 경우에 표시됩니다.

- **첫 운영자**: `ops install server-tools`로 본 설정을 처음 실행할 때, 서버를 변경하기 전에 표시됩니다. 등록하지 않으면 본 설정이 시작하지 않습니다.
- **그 뒤의 운영자**: 등록 번호(8자리)를 받아 `ssh <계정>@10.88.<번호>.1`로 접속합니다. `OTP code`를 물으면 등록 번호를 입력합니다. 권한이 `root`이면 이어서 임시 비밀번호를 묻고 새 비밀번호를 정하게 합니다.

등록하는 순서입니다.

1. 휴대폰의 인증 앱을 준비하고 Enter를 누르면 QR이 표시됩니다. 창이 작으면 필요한 높이를 안내하므로 창을 늘리고 Enter를 누릅니다.
2. 인증 앱에서 계정을 추가하고 QR을 스캔합니다. QR을 읽을 수 없으면 `k`를 입력합니다. 앱에 직접 입력할 계정 이름과 키가 표시됩니다.
3. 앱에 표시된 6자리 번호를 입력합니다. 번호가 맞아야 등록됩니다. 다섯 번 틀리면 등록하지 않고 종료합니다.
4. **새 터미널을 열어** 접속을 확인합니다. SSH 키를 확인한 뒤 OTP를 묻고, 앱의 번호로 접속되면 정상입니다. 방금 등록에 사용한 번호는 다시 받지 않으므로 앱의 번호가 바뀐 뒤(최대 30초) 입력합니다. 첫 운영자는 접속을 확인할 때까지 본 설정을 실행한 창을 닫지 않습니다.

> **주의**: QR과 키는 한 번만 표시됩니다. 사진을 찍거나 다른 곳에 저장하지 않습니다. 이 값을 아는 사람은 같은 번호를 만들 수 있습니다. 등록을 마치면 화면에서 지우지만, tmux나 화면의 내용을 파일로 기록하는 터미널에는 남을 수 있으므로 그런 기능을 비활성화하고 등록합니다.

등록하지 못하고 연결이 끊겼으면 5분 안에 같은 PC에서 다시 접속합니다. 등록 번호를 묻지 않고 등록 화면이 다시 표시됩니다. 5분이 지났으면 root 작업 운영자에게 등록 번호를 다시 요청합니다. 첫 운영자는 `ops install server-tools`를 다시 실행하면 됩니다.

<!-- 확인 필요: 컨테이너의 sshd와 OTP를 만드는 명령으로만 확인했다. 실제 휴대폰의 앱으로 QR을 스캔하는 것, Windows 터미널에서 QR이 정상으로 표시되고 화면이 지워지는 것은 확인하지 않았다 -->

### Lightsail: 비상 접속(브라우저 SSH)

Lightsail의 비상 접속은 브라우저 SSH입니다. 본 설정은 브라우저 SSH가 사용하는 `ubuntu` 계정의 sudo와 SSH 키, 추가 그룹을 없애고, WireGuard 밖에서는 이 계정만 AWS의 CA가 서명한 인증서로 받습니다. 접속하면 `ubuntu`의 셸 대신 `rescue`의 비밀번호를 묻습니다. 포트 전달 같은 다른 기능은 사용할 수 없습니다.

사이트를 공개하기 전에 다음을 확인합니다.

1. 위 4번에서 `rescue`의 비밀번호를 정했는지 확인합니다. 없으면 브라우저 SSH로 접속해도 로그인할 수 없습니다.
2. AWS 방화벽의 22번이 브라우저 SSH에만 열려 있는 상태(2절)에서 브라우저 SSH로 접속합니다. 화면이 표시되기까지 30초 넘게 걸릴 수 있으므로 1분 정도 기다립니다. `Password:`에 `rescue`의 비밀번호를 입력하면 영문 안내와 함께 로그인됩니다.
3. `sudo true`를 실행해 같은 비밀번호로 sudo가 되는지 확인하고 `exit`로 닫습니다.
4. 10절에서 22번을 닫습니다. 비상 접속을 할 때만 다시 엽니다([알림 받기와 장애 대응의 "Lightsail에서 비상 접속하기"](08-alerts-incidents.md#lightsail에서-비상-접속하기)).

`Lightsail의 인증서 CA 파일(…)을 읽을 수 없어 브라우저 SSH의 비상 접속을 설정하지 않았습니다`라는 경고가 표시되면 비상 접속을 할 수 없는 상태입니다. 서버를 공개하지 않고 `/etc/ssh/lightsail_instance_ca.pub`이 있는지 확인합니다.

<!-- 확인 필요: 재부팅한 서버와 스냅샷으로 만든 서버에 CA 파일이 유지되는 것은 실제 Lightsail(24.04)에서, 26.04로 업그레이드한 뒤에도 유지되고 접속되는 것은 KASL을 설치하지 않은 실제 서버에서 확인했다. 그 서버에 같은 sshd 설정만 적용해 rescue의 비밀번호 입력과 sudo도 확인했다(2027-01-01). server-setup을 끝까지 실행한 서버에서는 확인하지 않았다 -->

### EC2: 비상 접속(SSM)과 `ssm-user`의 sudo

EC2는 22번을 받지 않고, 비상 접속은 SSM Session Manager로 합니다. SSM 에이전트는 기본으로 `ssm-user` 계정을 만들고 비밀번호 없는 sudo를 줍니다. 본 설정이 그 sudo를 비활성화합니다. AWS 문서 ["Turn on or turn off ssm-user account administrative permissions"](https://docs.aws.amazon.com/systems-manager/latest/userguide/session-manager-getting-started-ssm-user-permissions.html)가 안내하는 방법 그대로, `/etc/sudoers.d/ssm-agent-users` 파일을 삭제하지 않고 내용을 `#User rules for ssm-user` 한 줄로 변경합니다. AWS 쪽 설정은 변경하지 않습니다. Session Manager의 Run As 기능도 활성화하지 않습니다. 활성화하면 지정한 계정에 문제가 있을 때 접속 자체가 실패하기 때문입니다.

1. `sudo server-check <사이트>`의 "비상 접속"에서 `rescue`의 비밀번호, SSM 에이전트, 인스턴스 역할을 확인합니다. 비밀번호(위 4번)가 없으면 SSM으로 들어와도 root가 될 수 없고, 역할(2절)이 없으면 SSM으로 들어올 수 없습니다. 사이트를 설치하기 전에는 이 명령의 다른 항목에 `[문제]`가 표시됩니다.
2. Session Manager로 접속해 확인합니다. 접속하면 `ssm-user` 계정으로 열립니다.

   ```
   sudo -n true
   ```

   ```
   sudo: a password is required
   ```

   ```
   su - rescue
   ```

   `rescue`의 비밀번호를 입력하면 `rescue`가 됩니다. 여기서 `sudo`는 같은 비밀번호를 묻습니다.

3. IAM 권한을 좁힙니다.
   - `ssm:StartSession`: 비상 접속을 담당하는 소수에게만, MFA로 로그인했을 때만 허용합니다. 방법은 로그인 방식에 따라 다릅니다(아래 "비상 접속에 MFA 요구하기").
   - `ssm:SendCommand`(Run Command): 서버에서 root로 돌고 sudo 규칙을 거치지 않습니다. 평소에는 아무에게도 주지 않거나, 따로 담당하는 역할에만 둡니다.
4. 기록을 남깁니다. CloudTrail을 활성화해 두고(`StartSession`, `SendCommand`가 남습니다), Session Manager Preferences에서 접속 기록(session logging)을 S3나 CloudWatch Logs로 보냅니다.

#### 비상 접속에 MFA 요구하기

| 로그인 방식 | 방법 |
| --- | --- |
| IAM 사용자 | `ssm:StartSession`을 허용하는 정책에 조건 `"Bool": {"aws:MultiFactorAuthPresent": "true"}`를 추가합니다. AWS 관리 화면에 MFA로 로그인하면 접속할 수 있습니다. 액세스 키만으로 실행하는 AWS CLI에는 이 값이 없어 거부되므로, MFA 코드로 받은 임시 자격 증명(`aws sts get-session-token`)으로 실행합니다 |
| IAM Identity Center | **위 조건을 사용하지 않습니다.** AWS 문서는 외부 로그인으로 받은 자격 증명(federated identities)에 `aws:MultiFactorAuthPresent`가 없다고 설명하고, IAM Identity Center에는 다른 방법을 안내합니다. 조건을 추가하면 MFA로 로그인해도 비상 접속이 거부될 수 있습니다. 대신 로그인할 때 MFA를 요구합니다 |

IAM Identity Center에서는 다음과 같이 설정합니다.

1. IAM Identity Center 관리 화면의 "Settings" › "Authentication" › "Multi-factor authentication" › "Configure"를 엽니다.
2. MFA를 묻는 시점은 로그인할 때마다("Always-on")로 합니다. "Context-aware"는 신뢰하는 기기로 표시한 PC에서 MFA를 묻지 않습니다.
3. "If a user does not yet have a registered MFA device"는 "Require them to register an MFA device at sign in"이나 "Block their sign-in"으로 합니다.
4. `ssm:StartSession`은 비상 접속용 권한 세트(permission set)에만 넣고, 담당하는 사람에게만 할당합니다.

외부 인증 서비스(IdP)를 연결했으면 MFA는 그 서비스에서 요구합니다. 정책에서도 확인하려면 인증 방법을 속성으로 전달받아 조건으로 사용합니다(AWS 문서의 "attributes for access control").

설정한 뒤에는 비상 접속을 담당하는 사람이 실제로 접속해 봅니다. 접속하지 못하면 서버에 문제가 생겼을 때 들어갈 방법이 없습니다.

출처: [IAM: aws:MultiFactorAuthPresent](https://docs.aws.amazon.com/IAM/latest/UserGuide/reference_policies_condition-keys.html#condition-keys-multifactorauthpresent), [IAM Identity Center: Configure MFA device enforcement](https://docs.aws.amazon.com/singlesignon/latest/userguide/how-to-configure-mfa-device-enforcement.html)

<!-- 확인 필요: AWS 문서로 확인했다. IAM Identity Center의 자격 증명에 이 값이 없다고 직접 적은 문장은 찾지 못했다(federated identities에 없다는 문장과 IAM Identity Center의 대안 안내가 같은 상자에 있다). 실제 IAM 사용자와 IAM Identity Center 계정으로 접속해 보지 않았다 -->

> **참고**: 되돌리는 법도 같은 AWS 문서에 있습니다. root로 아래 한 줄을 실행하면 `ssm-user`의 비밀번호 없는 sudo가 돌아옵니다. Run Command(`AWS-RunShellScript`)는 서버에서 root로 돌아 `ssm-user`의 권한과 무관하므로, `rescue`의 비밀번호를 잃었을 때도 Run Command로 이 한 줄을 실행해 되돌릴 수 있습니다. 되돌린 뒤 일을 마치면 `server-setup`을 다시 실행해 비활성화합니다.
>
> ```
> echo "ssm-user ALL=(ALL) NOPASSWD:ALL" > /etc/sudoers.d/ssm-agent-users
> ```

<!-- 확인 필요: 실제 EC2에서 에이전트가 sudoers 파일을 다시 쓰지 않는지, ssm-user에서 su - rescue가 되는지, sudo -n true의 실제 출력(`infra/server/README.md` "검증용 서버에서 확인할 것") -->

> **주의**: 서버 도구를 새 버전으로 업데이트할 때나 본 설정의 값(규모, 방화벽 등)을 변경할 때도 서버 파일을 수정한 뒤 같은 명령(`./kasl ops install server-tools <별칭>`)을 다시 실행합니다([KASL 버전 올리기](09-upgrade.md)). 서버에서 설치된 `/opt/kasl/server/server-setup`을 직접 실행할 수도 있지만 `--name`·`--production`을 포함한 인자를 모두 직접 지정해야 하고 서버 파일과 어긋나기 쉽습니다. 이 명령은 `/usr/local/bin`에 연결되지 않으므로 전체 경로로 실행합니다.

### ClamAV

본 설정이 ClamAV를 호스트에 설치합니다. 법이 서버에 보안 프로그램을 설치·운영하라고 요구하므로(개인정보의 안전성 확보조치 기준 제9조) 컨테이너가 아니라 호스트에 두어 패키지와 서비스 상태로 바로 확인할 수 있게 했습니다.

| 항목 | 설정 |
| --- | --- |
| 검사 엔진 | `clamav-daemon`(`clamd`)이 항상 떠 있습니다. 앱이 업로드 파일을 저장하기 전에 소켓으로 보내 검사합니다. 네트워크 없음, 파일시스템 읽기 전용, `clamav` 사용자, 메모리 상한 1.2GB |
| 백신 엔진 업데이트 | 데몬(`clamav-freshclam`)은 비활성화하고, `kasl-signature-update@<사이트>` 타이머가 4시간마다 받습니다. 받은 뒤 테스트 문자열(EICAR)을 잡는지 스스로 확인합니다 |
| 서명 테스트 로딩 | 4GB 서버는 비활성화하고(메모리 부족) 8GB 이상은 활성화합니다. 서버 파일의 `SIZE`로 정해집니다 |
| 전체 검사 | 매일 01:00 서버 전체, 일요일 01:30과 배포 직후 컨테이너 이미지 저장소. CPU 50%로 제한합니다 |
| 탐지 시 | 자동으로 삭제하지 않습니다. 결과를 남기고 알립니다([알림 받기와 장애 대응](08-alerts-incidents.md)) |

처음 서명을 받기까지 몇 분이 걸리고, 서명이 없으면 `clamd`가 뜨지 않습니다. 본 설정이 끝난 뒤 다음으로 확인합니다.

```
systemctl status clamav-daemon
kasl-status show <사이트>
```

`kasl-status show`의 `signature-update` 줄이 `ok`이면 백신 엔진 업데이트와 자가 테스트가 통과한 것입니다. 사이트 폴더가 아직 비어 있으면 결과 파일이 없을 수 있습니다.

## 5. Cloudflare Tunnel과 R2 버킷

### 터널

1. Cloudflare 대시보드의 "Networking" › "Tunnels"에서 "Create a tunnel"로 이 사이트용 터널을 새로 만듭니다(사이트마다 하나). 화면에 표시되는 설치 명령은 실행하지 않습니다. 터널은 서버의 컨테이너로 실행하므로 명령에 포함된 토큰만 사용합니다.
2. 만든 터널의 "Routes" 탭에서 "Add route" › "Published application"으로 주소 둘을 추가합니다. 사이트 도메인({{site_domain}})과 media 도메인(`site.conf`의 `MEDIA_DOMAIN`)이고, Service URL은 모두 `http://<사이트>-caddy:8080`입니다.
3. 터널 토큰을 비밀 값 보관소의 `<사이트>/<서버 별칭>/tunnel.token` 항목에 저장합니다. 서버에는 [비밀 값 넣기와 변경하기](03-secrets.md)의 방법으로 등록합니다.

출처: [Cloudflare: Create a tunnel](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/get-started/create-remote-tunnel/)

### www 주소

`www.{{site_domain}}`은 터널에 추가하지 않고, Cloudflare가 사이트 도메인으로 이동시키게 합니다.

1. DNS에 레코드를 추가합니다. 종류 `A`, 이름 `www`, 주소 `192.0.2.1`, 프록시 상태는 "Proxied"입니다. `192.0.2.1`은 문서용 주소이고, 이동이 먼저 처리되어 실제로 연결되지 않습니다. "DNS only"로 두면 이동 규칙이 적용되지 않습니다.
2. "Rules" › "Overview" › "Create rule" › "Redirect Rule"에서 규칙을 만듭니다.

   | 항목 | 값 |
   | --- | --- |
   | When incoming requests match | "Custom filter expression", `http.host eq "www.{{site_domain}}"` |
   | Type | Dynamic |
   | Expression | `concat("https://{{site_domain}}", http.request.uri.path)` |
   | Status code | 301 |
   | Preserve query string | 선택 |

3. `curl -I "https://www.{{site_domain}}/?a=1"`의 응답이 301이고 `Location`이 `https://{{site_domain}}/?a=1`인지 확인합니다.

출처: [Cloudflare: Manage subdomains](https://developers.cloudflare.com/fundamentals/manage-domains/manage-subdomains/), [Create a redirect rule in the dashboard](https://developers.cloudflare.com/rules/url-forwarding/single-redirects/create-dashboard/)

<!-- 확인 필요: 터널과 www의 메뉴 이름과 설정은 Cloudflare 문서로 확인했다(2026-12-31). 실제 화면에서 만들어 보지 않았다 -->

### 캐시 퍼지 토큰

Cloudflare의 캐시 퍼지에 사용할 API 토큰(그 zone의 캐시 퍼지 권한만)도 만들어 `kasl.cache-purge.cloudflare.api-token` 항목에 둡니다. zone id는 비밀이 아니므로 `app.env`에 입력합니다(7번).

### R2 버킷

| 버킷 | 담는 것 | 잠금 |
| --- | --- | --- |
| 백업 버킷 | restic 저장소(암호화된 DB 덤프와 업로드 파일) | `data/`·`snapshots/` 14일, `keys/`·`config` 무기한. `index/`와 `locks/`는 잠그지 않습니다 |
| 감사 버킷 | 감사 로그 봉인 단위, 서버 접속기록, 검사 결과 요약, 다시 적용 기록, 작업 결과 | `audit/`·`host/`·`status/` 1096일(3년), `replay/` 60일. 같은 날수의 삭제 규칙도 겁니다(아래) |

restic 저장소는 경로 접두어(`server.conf`의 `RESTIC_REPO_PREFIX`, 예: `repo-2026a`) 아래에 만듭니다. 잠금 규칙도 그 접두어 아래 경로에 겁니다. `index/`(백업 색인)를 잠그면 오래된 백업을 정리할 때 옛 색인을 삭제하지 못해 정리가 실패합니다. 색인은 삭제되어도 `data/`에서 다시 만들 수 있습니다.

백업 버킷의 잠금 규칙은 다음과 같이 추가합니다. `<접두어>`는 `RESTIC_REPO_PREFIX`의 값입니다. `index/`와 `locks/`에는 규칙을 추가하지 않습니다.

```
npx wrangler r2 bucket lock add <백업 버킷> <접두어>-data <접두어>/data/ --retention-days 14
npx wrangler r2 bucket lock add <백업 버킷> <접두어>-snapshots <접두어>/snapshots/ --retention-days 14
npx wrangler r2 bucket lock add <백업 버킷> <접두어>-keys <접두어>/keys/ --retention-indefinite
npx wrangler r2 bucket lock add <백업 버킷> <접두어>-config <접두어>/config --retention-indefinite
npx wrangler r2 bucket lock list <백업 버킷>
```

> **주의**: 무기한 잠금은 접두어가 `server.conf`에 입력할 값과 같은지 확인한 뒤 추가합니다. 저장소를 새로 만들어 접두어가 변경되면 새 접두어에도 규칙 네 개를 추가합니다. 14일 잠금이 최근 백업의 복원까지 보장하지는 않습니다([백업과 복원의 "오래된 백업 정리와 잠금"](06-backup-restore.md#오래된-백업-정리와-잠금)).

감사 버킷에는 **잠금 규칙**(기간 동안 덮어쓰기와 삭제를 막음)과 **삭제 규칙**(수명 규칙, 기간이 지나면 삭제)을 함께 겁니다. 잠금 규칙만 있으면 잠금이 끝난 뒤에도 기록이 삭제되지 않고 계속 남아, 내부 관리계획의 "3년 뒤 파기"와 처리방침의 다시 적용 기록 보관 날수가 사실과 달라집니다. 객체 이름이 종류로 시작하므로 버킷을 만들 때 한 번 걸면 사이트를 추가해도 그대로입니다. 3년을 1096일로 지정하는 이유는 윤일(2월 29일)이 든 3년이 1096일이라, 1095일이면 법정 기간보다 하루 먼저 삭제될 수 있기 때문입니다.

| 접두어 | 담는 것 | 잠금 | 삭제 |
| --- | --- | --- | --- |
| `audit/` | 감사 로그 봉인 단위 | 1096일 | 1096일 뒤 |
| `host/` | 서버 접속기록, 검사 결과 요약 | 1096일 | 1096일 뒤 |
| `status/` | 작업 결과 | 1096일 | 1096일 뒤 |
| `replay/` | 다시 적용 기록 | 60일 | 60일 뒤 |

백업 버킷과 감사 버킷의 명령은 모두 운영자 PC에서 버킷 설정을 변경할 수 있는 Cloudflare 계정으로 실행합니다(서버에 등록하는 자격 증명으로 하지 않습니다). 규칙의 이름은 구분하기 쉽게 정하면 됩니다.

```
npx wrangler r2 bucket lock add <감사 버킷> audit-lock audit/ --retention-days 1096
npx wrangler r2 bucket lock add <감사 버킷> host-lock host/ --retention-days 1096
npx wrangler r2 bucket lock add <감사 버킷> status-lock status/ --retention-days 1096
npx wrangler r2 bucket lock add <감사 버킷> replay-lock replay/ --retention-days 60
npx wrangler r2 bucket lifecycle add <감사 버킷> audit-expire audit/ --expire-days 1096
npx wrangler r2 bucket lifecycle add <감사 버킷> host-expire host/ --expire-days 1096
npx wrangler r2 bucket lifecycle add <감사 버킷> status-expire status/ --expire-days 1096
npx wrangler r2 bucket lifecycle add <감사 버킷> replay-expire replay/ --expire-days 60
```

`npx wrangler r2 bucket lock list <감사 버킷>`과 `npx wrangler r2 bucket lifecycle list <감사 버킷>`으로 규칙 여덟 개가 표와 같은지 확인합니다. 서버의 `server-check`는 버킷의 규칙을 볼 수 없어 확인할 값만 표시합니다.

외부 PostgreSQL을 사용하는 사이트에서 `DB_BACKUP_KEEP_DAYS`가 60보다 크면 그 사이트의 잠금 규칙을 하나 더 겁니다. 규칙이 겹치면 긴 잠금이 적용되고, 잠금이 삭제 규칙보다 우선합니다.

```
npx wrangler r2 bucket lock add <감사 버킷> replay-<사이트>-lock replay/<사이트>/ --retention-days <DB_BACKUP_KEEP_DAYS>
```

자격 증명은 버킷마다 따로, 그 버킷의 Object 읽기·쓰기 권한으로 만듭니다(R2에는 쓰기 전용 권한이 없습니다). 서버 밖에서 백업을 정리할 자격 증명([백업과 복원의 "정리하기 (매주)"](06-backup-restore.md#정리하기-매주))과 복원 연습에 사용할 읽기 전용 자격 증명은 따로 만들어 서버에 등록하지 않습니다.

> **주의**: `keys/`와 `config`를 무기한 잠그는 이유는, 이 둘이 삭제되면 남아 있는 백업 데이터도 복호화할 수 없기 때문입니다. 대신 키를 삭제해 권한을 회수할 수 없으므로 회수가 필요하면 저장소를 새로 만듭니다([백업과 복원의 "권한 회수"](06-backup-restore.md#권한-회수-저장소를-새로-만듭니다)).

<!-- 확인 필요: R2에서 접두어별 잠금 규칙과 무기한 잠금이 이대로 동작하는지 확인하지 못했다. 백업 버킷의 명령은 Cloudflare 문서의 옵션으로 적었고 실제 버킷에서 실행하지 않았다. 감사 버킷도 실제 버킷에서 확인할 것: 위 명령이 그대로 되는지, 잠금의 날수를 올린 때부터 세는지, 삭제 규칙의 기한보다 잠금이 길 때 잠금이 끝난 뒤 삭제되는지(Cloudflare 문서는 접두어별 규칙, 겹치면 가장 긴 잠금, 잠금이 수명 규칙보다 우선, 만료 뒤 보통 24시간 안에 삭제라고 적는다) -->

## 6. 비밀 값 넣기

[비밀 값 넣기와 변경하기의 "처음 넣기"](03-secrets.md#처음-넣기)를 따릅니다. 사이트 설치는 비밀 값이 하나라도 없으면 중단됩니다.

## 7. 사이트 설치 (`kasl-install-site`)

사이트 설치는 배포 설정을 서버에 두고, Quadlet 유닛을 만들고, DB를 실행해 역할·스키마·권한을 만들고, 리버스 프록시·터널·imaging과 서버 작업 타이머를 활성화합니다. 여러 번 실행해도 결과가 같습니다.

1. 서버의 `/opt/kasl/deploy/server.conf.example`을 복사해 `server.conf`를 채웁니다. 비밀 값은 포함하지 않습니다. 역할을 자체 구성으로 변경했으면 그 주소도 입력합니다([역할 변경하기](10-roles.md)).

   | 이름 | 내용 |
   | --- | --- |
   | `R2_ENDPOINT` | `https://<계정 id>.r2.cloudflarestorage.com` |
   | `R2_BACKUP_BUCKET`, `R2_AUDIT_BUCKET` | 두 버킷의 이름 |
   | `RESTIC_REPO_PREFIX` | restic 저장소의 경로 접두어 |
   | `ALERT_SMTP_HOST`, `ALERT_SMTP_PORT`, `ALERT_FROM` | 호스트 알림 이메일의 SMTP 서버와 발신 주소. 앱의 이메일 설정과 같은 값 |
   | `ALERT_RECIPIENTS` | 호스트 알림을 받는 사람(쉼표로 나누고 공백 없이) |

   값에는 공백, 따옴표, 역슬래시(`\`), `%`, `$`를 사용하지 않습니다. 있으면 설치가 그 이름을 알리고 중단합니다. 알림 이메일의 발신 주소(`ALERT_FROM`)도 보내는 사람 이름 없이 주소만 입력합니다.

2. 사이트 프로젝트의 `deploy/` 폴더(`site.conf`. 서버 파일 `servers/`는 서버에 필요 없습니다)와 채운 `server.conf`를 서버에 업로드합니다. 도구는 `kasl` 사용자로 전환해 실행되므로 **`kasl` 사용자가 읽을 수 있는 곳**에 둡니다. 운영자의 홈 폴더(`/home/<계정>`)는 `kasl`이 열 수 없으니 `/tmp` 아래에 업로드합니다.

   ```
   mkdir -m 0755 /tmp/<사이트>-install                                   (서버에서)
   scp -r deploy server.conf <자기 계정>@10.88.<번호>.1:/tmp/<사이트>-install/      (운영자 PC에서)
   kasl-install-site <사이트> --deploy-dir /tmp/<사이트>-install/deploy --server-conf /tmp/<사이트>-install/server.conf
   ```

   `kasl`이 읽을 수 없는 곳을 주면 다음처럼 알리고 아무것도 복사하지 않습니다. 설치가 끝나면 내용이 사이트의 설정 폴더로 복사되므로 `/tmp/<사이트>-install`은 삭제합니다.

   ```
   오류: 배포 폴더: 없거나 kasl 사용자가 열 수 없는 곳에 있습니다: /home/<운영자>/deploy
     운영자의 홈 폴더(/home/<운영자>, 0750)는 kasl 사용자가 열 수 없습니다. /tmp 아래처럼 읽을 수 있는 곳에 파일을 복사하고 다시 실행하세요
   ```

   `deploy` 폴더와 `server.conf`는 **일반 파일과 폴더만** 받습니다. 심볼릭 링크가 있으면 그 이름을 알리고, 지금 사용하는 배포 설정을 그대로 둔 채 중단합니다. 링크 대신 파일의 내용을 그 이름으로 복사해 두고 다시 실행합니다.

   다시 설치할 때 `server.conf`의 백업 저장소(`R2_ENDPOINT`, `R2_BACKUP_BUCKET`, `RESTIC_REPO_PREFIX`)가 서버의 값과 다르면 `경고: 백업 저장소가 변경됩니다`를 표시하고 계속합니다. 저장소를 교체하는 중이 아니면 이전 사본을 업로드한 것이므로, 서버의 값으로 수정하고 다시 실행합니다.

3. 처음 실행하면 `app.env`를 샘플로 만들고 경고를 냅니다.

   ```
   경고: ~kasl/.config/kasl/<사이트>/app.env를 샘플로 만들었습니다. 값을 채운 뒤 첫 배포를 하세요
   ```

   `kasl` 셸에서 `~/.config/kasl/<사이트>/app.env`를 채웁니다. 형식은 한 줄에 `이름=값`이고 따옴표를 사용하지 않습니다.

   | 이름 | 내용 |
   | --- | --- |
   | `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT` | SES의 SMTP 주소와 포트(샘플에 서울 리전이 포함되어 있습니다) |
   | `KASL_CACHEPURGE_CLOUDFLARE_ZONEID` | media 도메인이 속한 Cloudflare zone의 id |
   | `KASL_OPSALERT_RECIPIENTS` | 앱이 보내는 운영 알림 이메일을 받는 사람(쉼표로 나눔) |

   첫 관리자의 아이디는 여기에 입력하지 않습니다. 사이트를 만들 때 정해 사이트의 설정 파일에 포함되어 있습니다(9절).

4. 설치가 끝나면 다음 안내가 표시됩니다.

   ```
   DB를 시작합니다
   부트스트랩 SQL을 적용했습니다
   ops 역할에 pgaudit을 활성화했습니다
   <사이트>: 유닛 …개와 Caddy·아웃바운드 프록시 설정을 만들었습니다. 바뀐 서비스는 다시 시작해야 반영됩니다

   <사이트>: 설치를 마쳤습니다

   이어서 할 일
     1. restic 저장소가 아직 없으면 만들고 키 세 개를 둡니다(BACKUP=recommended).
        운영자 설명서 "백업과 복원"의 "백업 저장소 만들기"를 따릅니다.
     2. 운영자 PC의 사이트 프로젝트 폴더에서 첫 배포를 합니다.
          ./kasl ops deploy
     3. 첫 관리자의 설정 링크를 받습니다.
          kasl-cmd <사이트> issue-reset-link --username=<첫 관리자> --reason="사이트 개설"
        첫 관리자의 이름은 사이트 프로젝트의 아래 파일에 있습니다
        (kasl.admin.bootstrap-username).
          backend/src/main/resources/application.yaml
     4. 서버에 복사해 둔 deploy 폴더와 server.conf는 삭제해도 됩니다.
        아래 설정 폴더로 복사했습니다.
          ~kasl/.config/kasl/<사이트>
     5. 서버를 점검합니다.
          sudo server-check <사이트>
   ```

   처음 설치할 때는 DB 이미지에 pgaudit이 아직 없어 `ops 역할에 pgaudit을 활성화했습니다` 대신 경고가 표시될 수 있습니다. 첫 배포 때 `--db-image`로 pgaudit이 든 DB 이미지로 변경합니다([배포](04-deploy.md)).

5. DB에 직접 접속하는 비밀번호는 따로 정하지 않습니다. 운영자가 DB를 직접 확인할 때는 `kasl-db`를 사용하고, 첫 배포로 DB 이미지에 pgaudit이 들어간 뒤부터 사용할 수 있습니다([서버 명령의 "DB에 직접 접속하기"](05-server-commands.md#db에-직접-접속하기)). 장애로 DB를 직접 수정해야 하면 부록의 [비상 수정](11-appendix.md#비상-수정)을 따릅니다.

### 자체 DBA가 운영하는 PostgreSQL을 쓸 때

DB를 이 서버에 실행하지 않고 자체 DBA가 운영하는 PostgreSQL 18에 붙을 수 있습니다(`DB_MODE=external`). 자세한 조건과 DBA가 실행할 SQL, 책임 나누기는 KASL 저장소의 `docs/site-guide/external-postgresql.md`에 있습니다. 이 문서의 순서에서 달라지는 것만 설명합니다.

- **설치 전에**: DBA가 DB·역할·스키마를 만들고 비밀번호를 정해 둡니다. 사이트 프로젝트의 `deploy/site.conf`에 `DB_MODE=external`과 `DB_DUMP=kasl`(또는 `dba`), DBA의 백업이 남는 최대 날수 `DB_BACKUP_KEEP_DAYS`가 지정되어 있어야 합니다. 이 날수는 처리방침에 기재되는 백업 날수와 대조합니다.
- **`server.conf`**: 위 표에 추가해 `DB_HOST`, `DB_PORT`, `DB_SSLMODE`(`verify-full` 권장)를 채웁니다.
- **비밀 값(6절)**: `db.postgres-password`는 등록하지 않습니다. DBA에게 받은 `app`·`migrator`(`DB_DUMP=kasl`이면 `backup`도) 비밀번호를 넣고, CA 인증서는 `kasl-secret set <사이트> db.ca-cert < ca.crt`로 등록합니다.
- **설치**: `kasl-install-site`는 DB를 실행하지 않고 `kasl-db-check`로 외부 DB에 붙어 조건을 확인합니다. `[문제]` 줄이 있으면 중단되니 DBA와 함께 수정한 뒤 다시 실행합니다. `kasl-db`는 사용할 수 없고, DB에 직접 접속할 일은 DBA에게 요청합니다.
- **첫 배포(9절)**: `--db-image`를 지정하지 않습니다. pgaudit은 DBA 쪽입니다.
- **마무리(10절)**: `server-check`의 서비스 절에 DB 유닛 대신 `외부 DB:` 줄들이 표시됩니다.

## 8. 백업 저장소

[백업과 복원의 "백업 저장소 만들기"](06-backup-restore.md#백업-저장소-만들기-사이트를-열-때-한-번)를 따라 restic 저장소와 키 세 개를 만듭니다. 사이트를 열 때 한 번만 합니다.

## 9. 첫 배포와 첫 관리자

1. [배포](04-deploy.md)의 순서로 첫 배포를 합니다. 첫 배포에는 `--db-image`를 함께 줘 pgaudit이 든 DB 이미지로 변경합니다.
2. 앱이 처음 뜨면 첫 관리자 계정이 설정 대기 상태로 만들어집니다. 이름은 사이트를 만들 때 정한 값으로, 사이트 프로젝트의 `backend/src/main/resources/application.yaml`에 있는 `bootstrap-username`입니다(개발자에게 받습니다). 이 값이 없는 사이트는 앱이 시작하지 않고 로그에 "관리자 계정이 하나도 없는데 kasl.admin.bootstrap-username이 없다"가 남습니다. 그때는 개발자가 값을 포함한 버전을 다시 배포합니다.
3. 첫 관리자의 설정 링크를 냅니다.

   ```
   kasl-cmd <사이트> issue-reset-link --username=<첫 관리자> --reason="사이트 개설"
   ```

   ```
   <첫 관리자> 계정의 재설정 링크입니다. <기한>까지 한 번만 쓸 수 있습니다.
   https://{{site_domain}}{{admin_path}}/…
   이 링크는 다시 볼 수 없습니다. 본인에게 안전한 방법으로 전달하고, 화면과 터미널 기록에 남기지 마세요.
   ```

   <!-- 확인 필요: 재설정 링크의 실제 주소 모양(관리자 주소 아래 어느 경로인지) -->

4. 링크를 고객사의 최고관리자에게 안전한 방법으로 직접 전합니다. 링크는 48시간 안에 한 번만 사용할 수 있습니다. 받은 사람은 링크를 열어 화면의 안내대로 이메일과 패스키를 등록합니다.

> **주의**: 링크는 터미널에만 표시되고 서버 로그에는 남지 않습니다. 메신저 대화방처럼 여러 사람이 보는 곳에 붙여 넣지 않습니다. 기한이 지나면 같은 명령으로 다시 냅니다.

사이트를 공개하기 전에 개발자와 함께 KASL 저장소의 `docs/site-guide/opening-checklist.md`(규모·대상 기준, 처리방침, 내부 관리계획, 접근성)를 확인합니다.

## 10. 마무리

1. AWS 방화벽에서 22번 규칙을 삭제합니다. 평소에 열려 있는 것은 WireGuard 포트 하나여야 합니다. Lightsail은 22번 규칙을 삭제하면 "Connect using SSH" 버튼이 비활성화됩니다. 삭제하기 전에 비상 접속을 확인합니다(4절 "Lightsail: 비상 접속(브라우저 SSH)").
2. 설정 점검을 실행합니다. 아무것도 변경하지 않고 결과만 표시합니다.

   ```
   sudo server-check <사이트>
   ```

   ```
   == …
   [확인] 바깥 주소에서 듣는 포트: WireGuard(51820)와 sshd뿐입니다
          AWS 방화벽에서 22번이 닫혀 있는지는 AWS 관리 화면에서 확인하세요(서버 안에서는 볼 수 없습니다)
   [확인] sshd: 보안 키 방식의 운영자는 보안 키만 받습니다
   [확인] sshd: OTP 방식의 운영자는 일반 키와 OTP를 모두 요구합니다
   [확인] kasl 도구 규칙 밖의 비밀번호 없는 sudo가 없습니다
   [확인] nftables: kasl 표가 있고 들어오는 연결은 기본 차단입니다
   [확인] 자동 보안 업데이트가 활성화되어 있습니다
   [확인] 재부팅 타이머(04:00)가 활성화되어 있습니다
   [확인] kasl: linger 켜짐
   [확인] <사이트>-app.service: 실행 중
   [확인] <사이트>-app.service: 메모리 상한 1G
   [확인] DB: pgaudit이 활성화되어 있습니다
   [확인] DB: 접속 허용표가 KASL이 채운 것이고, 운영자의 역할이 지금의 root 작업 운영자와 맞습니다
   [확인] 디스크 사용률 12%
   [확인] clamd: 네트워크 없음
   …
   문제 0건, 경고 0건
   ```

   `[문제]`가 있으면 수정한 뒤 다시 실행합니다. `[경고]`는 내용을 읽고 판단합니다. 밤에 실행되는 작업(백업, 전체 검사 등)은 설치한 날에 결과가 없으므로 `[알림]`과 첫 실행 예정 시각으로 표시됩니다. 이튿날 다시 실행해 결과를 확인합니다. Lightsail에서는 브라우저 SSH의 비상 접속을 직접 확인하라는 `[경고]`가 항상 표시됩니다.

`server-check`는 배포 전, 해마다 하는 재해 훈련, 서버를 변경할 때 실행합니다.

## 운영자를 추가하거나 제외할 때

운영자마다 서버 계정이 하나씩 있습니다. 계정, SSH 키, WireGuard 키를 여러 사람이 함께 사용하지 않습니다(「개인정보의 안전성 확보조치 기준」 제5조 제4항). 추가·변경·제외는 root 작업까지 하는 운영자가 서버에서 `server-operators`로 합니다. 인자 없이 실행하면 지금 운영자의 목록과 자주 하는 일이 표시됩니다.

```
sudo server-operators
```

권한은 두 가지입니다. 담당하는 업무에 필요한 만큼만 부여합니다(같은 기준 제5조 제1항).

| 권한 | 할 수 있는 일 | 할 수 없는 일 |
| --- | --- | --- |
| `service`(서비스 작업) | 배포와 되돌리기, 점검 모드, 서버 명령, 비밀 값 넣기, 서비스 보기와 다시 시작. sudo 비밀번호가 없습니다 | OS 설정, 운영자 추가·제외, `kasl` 셸, DB에 직접 접속(`kasl-db`), 복구 |
| `root`(root 작업까지) | 위의 일과 OS 설정, 운영자 추가·제외, `kasl-shell`, `kasl-db`, `restore recover`. 자기 sudo 비밀번호를 사용합니다 | |

> **주의**: 서비스 작업 권한만 있는 운영자도 배포를 통해 사이트의 개인정보와 비밀 값에 접근할 수 있습니다. **개인정보를 처리해도 되는 사람에게만 줍니다.** 두 권한의 차이는 서버의 OS와 다른 운영자의 계정·기록까지 변경할 수 있는지이지, 개인정보와 비밀 값에 접근할 수 있는지가 아닙니다. 그래서 서비스 작업만 하는 운영자도 개인정보취급자로 보고 같은 기준으로 추가하고 제외합니다. 누가 했는지는 접속기록에 계정 이름으로 남습니다.

### 추가하기

1. 새 운영자가 자기 PC에서 SSH 키와 WireGuard 키를 만들어 **공개 키만** 보냅니다. 접속 방식(보안 키 또는 OTP)을 먼저 정하고 그 방식의 SSH 키를 만듭니다(1절 "접속 방식 선택하고 SSH 키 만들기").
2. root 작업 운영자가 서버에서 추가합니다. 사람 이름, 권한, 접속 방식, 두 공개 키, 사유, 승인한 사람을 이유와 함께 차례로 묻습니다. 묻지 않고 실행할 때 접속 방식은 `--login security-key` 또는 `--login otp`로 지정하고, 지정하지 않으면 보안 키입니다.

   ```
   sudo server-operators add lee
   ```

3. 끝나면 새 운영자에게 보낼 내용이 표시됩니다. WireGuard 설정, 접속 명령, 호스트 키 지문, 서버를 등록하는 명령이고 비밀 값은 없습니다. 그대로 복사해 보냅니다. `Endpoint`에는 자기 WireGuard 설정에 있는 것과 같은 값을 입력해 보냅니다.
4. 권한이 `root`이면 맨 끝에 임시 비밀번호가 **한 번만** 표시됩니다. 공개 키를 받은 길과 다른 길로(전화 등) 전합니다. 새 운영자가 SSH로 처음 들어가면 새 비밀번호를 정하게 되고, 정하고 나면 연결이 닫혀 다시 들어갑니다.
5. 접속 방식이 `otp`이면 **등록 번호**(8자리)도 한 번만 표시됩니다. 72시간 안에 한 번만 사용할 수 있습니다. 임시 비밀번호와 같이 공개 키를 받은 경로와 다른 경로로 전달합니다. 새 운영자는 이 번호로 접속해 OTP를 등록합니다(4절 "OTP 등록하기"). 등록하기 전에는 등록 화면만 실행되고 다른 명령은 실행할 수 없습니다.
6. 새 운영자가 들어가지는지 확인합니다. OTP를 등록했는지는 `sudo server-operators list`에 표시됩니다. 비밀 값 보관소와 AWS·Cloudflare 계정은 필요한 사람에게만 따로 엽니다.

추가하는 중에 연결이 끊기거나 서버가 꺼졌으면 같은 명령을 다시 실행합니다. 이어서 끝내거나, 끝나지 않은 계정을 삭제하고 처음부터 만듭니다.

### 권한, 이름, 키를 변경하기

| 하려는 일 | 명령 |
| --- | --- |
| root 작업까지 하게 하기 | `sudo server-operators change <계정> --access root` |
| 서비스 작업만 하게 하기 | `sudo server-operators change <계정> --access service` (열려 있는 연결도 끊습니다) |
| 사람 이름 수정하기 | `sudo server-operators change <계정> --person "<이름>"` |
| 접속 방식을 변경하기 | `sudo server-operators change <계정> --login otp --ssh-key "<새 공개 키>"` 또는 `--login security-key --ssh-key "<새 공개 키>"`. 이전 방식의 SSH 키는 모두 제외합니다. OTP로 변경하면 등록 번호가 표시됩니다 |
| 휴대폰을 변경하거나 분실했을 때(OTP 방식) | 다른 root 작업 운영자가 `sudo server-operators otp reset <계정>`. 이전 휴대폰의 번호는 바로 사용할 수 없게 되고 새 등록 번호가 표시됩니다 |
| SSH 키나 PC를 추가하기 | `sudo server-operators key add <계정> --ssh-key "<공개 키>"` 또는 `--wg-key "<공개 키>" --label laptop` |
| 잃은 키 없애기 | 새 키를 먼저 추가하고 `sudo server-operators key remove <계정> <SSH 키 지문 또는 WireGuard 공개 키>` |
| sudo 비밀번호를 잊었을 때 | 다른 root 작업 운영자가 `sudo server-operators password <계정>` (임시 비밀번호를 새로 냅니다) |

`key add`는 그 운영자의 접속 방식에 맞는 키만 받습니다. 접속할 수 있는 마지막 root 작업 운영자가 자기 접속 방식을 변경하거나 OTP를 다시 등록할 때는 확인을 한 번 더 받습니다. 새 터미널에서 접속되는 것을 확인할 때까지 실행한 창을 닫지 않습니다. 다른 운영자는 마지막 운영자의 접속 방식과 OTP를 변경할 수 없습니다.

자기 비밀번호는 `passwd`로 변경합니다. 키를 없애도 그 키로 이미 연 연결은 남을 수 있어, 명령이 끊는 방법을 알립니다.

### 제외하기

담당하는 일이 변경되거나 그만두면 지체 없이 합니다(같은 기준 제5조 제2항).

1. 제외합니다. SSH 키·VPN·sudo 권한을 없애고, 열려 있는 연결과 그 안에서 연 root 셸을 끊고, DB 접속을 끊은 뒤 이 사람의 DB 역할을 없애고, 계정과 홈 폴더를 삭제합니다. 홈 폴더에 남겨야 할 파일이 있으면 먼저 옮깁니다.

   ```
   sudo server-operators remove lee
   ```

2. 끝에 표시되는 "이어서 할 일"을 합니다. 이 명령은 **이 서버의 계정만** 없앱니다. 다른 서버, AWS·Cloudflare·이메일 발송 업체의 계정, 비밀 값 보관소는 따로 합니다. 보관소를 열 수 있던 사람이면 보관소의 암호와 비밀 값을 변경하고([비밀 값 넣기와 변경하기의 "침해가 의심될 때 변경하는 순서"](03-secrets.md#침해가-의심될-때-변경하는-순서)와 같은 순서. 보관소를 열지 못한 사람도 배포를 통해 비밀 값에 접근할 수 있었으므로, 의심할 이유가 있으면 변경합니다), 운영자용 restic 키를 알았으면 새 저장소를 만듭니다([백업과 복원의 "권한 회수"](06-backup-restore.md#권한-회수-저장소를-새로-만듭니다)).
3. root 작업을 하던 사람이면 `rescue`의 비밀번호도 변경합니다. 그 사람은 서버의 SSH 호스트 키와 WireGuard 서버 키를 읽거나 서버에 다른 것을 남겨 둘 수 있었으므로, 의심할 이유가 있으면 서버를 새로 만듭니다.

자기 자신과, root 작업을 할 수 있는 마지막 운영자는 제외할 수 없습니다. 다른 사람을 먼저 추가하고 그 사람이 비밀번호를 정한 뒤 제외합니다. 제외한 사람의 계정 이름은 기록이 남아 있는 동안 다시 사용하지 않습니다.

### 기록

추가·변경·제외할 때마다 누가, 언제, 누구에게, 어떤 권한을, 왜 주거나 없앴는지 서버에 남습니다(같은 기준 제5조 제3항, 3년 이상 보관). 제외한 지 3년이 지난 사람의 기록은 매일 하는 접속기록 내보내기가 삭제합니다.

```
sudo server-operators history          # 모두
sudo server-operators history lee      # 한 사람
```

> **주의**: 원본은 서버의 `/var/lib/kasl-operators/history.jsonl`이고 서버 밖에는 접속기록의 사본만 올라갑니다. 서버를 없애거나 새로 만들기 전에 `sudo server-operators history --all`의 출력을 3년 이상 보관할 곳에 둡니다.

### 모든 운영자가 들어가지 못할 때

비상 계정 `rescue`로 들어갑니다([알림 받기와 장애 대응의 "서버에 들어갈 수 없을 때"](08-alerts-incidents.md#서버에-들어갈-수-없을-때)). `rescue`는 여러 사람이 사용할 수 있는 계정이라, 운영자를 변경하는 명령이 실제로 실행하는 사람의 이름을 묻고 함께 기록합니다. 보안 키를 분실했으면 `key add`로 새 키를 등록하고, 휴대폰을 분실했으면 `otp reset`으로 등록 번호를 다시 발급합니다.

## 서버 규모를 변경할 때

1. AWS에서 서버를 키웁니다(4GB → 8GB).
2. 운영자 PC의 서버 파일 `deploy/servers/<별칭>.conf`에서 `SIZE`를 `large`로 변경합니다(서버 규모는 서버마다 다르므로 `site.conf`가 아니라 서버 파일에 있습니다).
3. 본 설정을 다시 실행합니다. 서버의 기록과 다른 `SIZE`가 표로 표시되면 `SIZE`를 입력합니다. 서버가 새 규모를 기록하고 ClamAV 설정을 변경합니다.

   ```
   ./kasl ops install server-tools <별칭>
   ```

4. 서버에서 사이트 설치를 다시 실행해 유닛의 메모리 상한을 새 값으로 채웁니다(`--deploy-dir`를 지정하지 않으면 배포 설정 사본은 그대로 둡니다).

   ```
   kasl-install-site <사이트>
   ```

5. 점검 모드를 켜고 서비스를 다시 시작합니다.

   ```
   maint on <사이트>
   kasl-svc restart <사이트> <사이트>-db.service <사이트>-app.service <사이트>-imaging.service <사이트>-caddy.service <사이트>-tunnel.service
   ```

6. 확인 링크로 확인한 뒤([배포](04-deploy.md)) `maint off <사이트>`를 실행하고 `sudo server-check <사이트>`로 메모리 상한을 확인합니다.

<!-- 확인 필요: 규모 변경 뒤 어떤 서비스를 어떤 순서로 다시 시작해야 하는지 정해진 절차가 없다. 위 순서는 유닛의 의존 관계(DB → 앱)를 따라 적었다. kasl-install-site를 --deploy-dir 없이 다시 실행하면 kasl-render가 /etc/kasl/setup.conf의 새 SIZE로 채우는지도 검증 서버에서 확인한다 -->

## 바깥 연결 포트와 터널 주소

서버 방화벽은 서비스 사용자(`kasl`)의 바깥 연결을 443, 표준 포트(25·465·587·5432·3310), Cloudflare 터널 주소의 7844로만 엽니다. 사람 계정(운영자, `rescue`)은 바깥으로 새 연결을 열지 못하므로 바깥에 닿아야 하는 일은 `sudo`로 합니다. 지금 값은 `sudo server-check <사이트>`의 "바깥 연결"에 표시됩니다. 값이 KASL 기본값인지 운영자가 변경한 값인지도 함께 표시됩니다.

- **표준이 아닌 포트**: 이메일 서버나 외부 DB가 다른 포트를 사용하면 `server-check`가 "방화벽에 없는 포트"로 알립니다. 운영자 PC의 서버 파일에 `EGRESS_PORTS=2587`처럼 포트를 입력합니다(여럿이면 공백으로 나눕니다). 비우면 더 연 포트를 없앱니다.
- **터널 주소**: 기본값은 Cloudflare 문서 "Tunnel with firewall"의 주소입니다. `server-check`가 "터널 연결(7844)이 없다"고 알리고 Cloudflare 문서의 주소가 변경되었으면, 서버 파일의 `TUNNEL_ADDR`에 새 주소를 쉼표로 이어 입력합니다(공백 없이). 비우면 KASL 기본값으로 돌아갑니다.

수정한 뒤 `./kasl ops check site-conf`로 확인하고 본 설정을 다시 실행합니다. 서버의 기록과 다른 이름(`EGRESS_EXTRA_PORTS`, `TUNNEL_ADDR`)을 입력하면 서버에 적용됩니다.

```
./kasl ops install server-tools <별칭>
```

값은 서버의 `/etc/kasl/setup.conf`에 남아 다음에 다시 실행해도 유지됩니다. 이 파일은 직접 수정하지 않습니다.

## Caddy와 점검 안내 화면

Caddy 설정은 서버 도구 번들의 템플릿(`/opt/kasl/deploy/caddy/Caddyfile.in`)에서 만들어집니다. 점검 모드 규칙(확인 쿠키, 확인 링크, media 도메인만 넘김)과 요청 크기 제한은 수정할 수 없습니다. 파일을 업로드하는 경로의 본문 한도만 사이트 프로젝트 `deploy/site.conf`의 `UPLOAD_MAX_MIB`(기본 27, MiB)로 변경합니다. 사이트가 앱의 업로드 요청 한도(`spring.servlet.multipart.max-request-size`)를 올렸을 때 함께 올리고, `./kasl ops check site-conf`로 본 뒤 `deploy/`를 다시 업로드해 사이트 설치를 다시 실행하고 Caddy를 다시 시작합니다. `server-check`의 "업로드 한도"가 채운 값을 확인합니다.

점검 때 방문자가 보는 안내 화면은 기본 화면(`/opt/kasl/deploy/caddy/maintenance.html`), 앱 장애 때 보는 화면은 `/opt/kasl/deploy/caddy/down.html`입니다. 사이트 디자인에 맞게 수정하려면 사이트 프로젝트에 `deploy/maintenance.html`이나 `deploy/down.html`을 둡니다. 바깥 파일을 불러오지 않는 한 장짜리 HTML이어야 합니다(인라인 스타일만, 스크립트 없음). `maintenance.html`에는 기본 화면의 `<!-- kasl:schedule -->` 한 줄을 그대로 남깁니다. `maint on --until`이 그 자리에 끝 예정 시각과 내용을 표시합니다. 없으면 `kasl-render`와 `maint on`이 경고하고 끝 예정 없이 안내합니다. 수정한 뒤에는 `deploy/`를 다시 업로드하고 사이트 설치를 다시 실행한 다음 `kasl-svc restart <사이트> <사이트>-caddy.service`를 실행합니다.

## Cloudflare를 쓸 수 없을 때 (비상용 리버스 프록시)

Cloudflare 장애가 길어지면 Caddy가 직접 인증서를 받아 HTTPS를 받는 비상용 리버스 프록시로 변경할 수 있습니다. 평소에는 설치하지 않습니다.

> **알려진 문제**: 지금 고정한 Caddy 2.11.9는 TLS 핸드셰이크에서 긴 서버 이름을 처리하는 데 CPU를 과하게 사용합니다(CVE-2026-97044). 인증 없이 443에 닿는 누구나 요청 하나로 몇 초씩 CPU를 사용하게 할 수 있어 사이트가 느려지거나 중단될 수 있습니다. 정보 노출은 없습니다. 이 문제가 수정된 Caddy 버전이 출시되면 업그레이드합니다. Cloudflare가 돌아오면 바로 되돌립니다.

1. 서버의 80·443을 엽니다. 서버에서 본 설정을 이 서버의 기록(`cat /etc/kasl/setup.conf`의 `SITE`·`NAME`·`PRODUCTION`·`SIZE`·`PROVIDER`·`WG_ADDRESS`)과 같은 인자에 `--edge-direct`를 추가해 다시 실행합니다. 운영자 PC의 `ops install server-tools`는 `site.conf`의 `EDGE=recommended`를 따라 항상 닫으므로 이 비상 설정은 서버에서 직접 합니다. 서버 방화벽이 80·443을 받고, 서비스 사용자가 그 두 포트를 열 수 있게 됩니다. AWS 방화벽(보안 그룹)에서도 80·443(TCP)을 엽니다.

   ```
   sudo /opt/kasl/server/server-setup --site <사이트> --name <별칭> --production yes --size standard --provider lightsail --wg-address 10.88.<번호>.1 --edge-direct
   ```

2. 비상용 유닛을 만듭니다.

   ```
   kasl-render <사이트> --emergency
   ```

3. 80·443을 여는 소켓 유닛을 활성화하고 비상용 리버스 프록시를 시작합니다. 비상용 리버스 프록시가 뜨면 평소의 Caddy와 터널은 중지됩니다.

   ```
   kasl-svc start <사이트> <사이트>-caddy-emergency.socket
   kasl-svc start <사이트> <사이트>-caddy-emergency.service
   ```

4. 사이트 도메인의 DNS가 서버의 공인 주소를 가리키게 변경합니다. 처음 접속할 때 Caddy가 인증서를 받습니다.

80·443은 컨테이너의 포트 연결이 아니라 소켓 유닛이 열어 비상용 리버스 프록시에 넘깁니다. 그래서 방문자의 실제 IP가 사이트와 접속 로그에 그대로 보이고, IP 접근 제어와 횟수 제한이 평소처럼 동작합니다.

Cloudflare가 돌아오면 되돌립니다.

1. DNS를 Cloudflare로 되돌립니다.
2. 비상용 리버스 프록시와 소켓 유닛을 중지하고, 유닛을 평소 구성으로 다시 만든 뒤 Caddy와 터널을 시작합니다.

   ```
   kasl-svc stop <사이트> <사이트>-caddy-emergency.service <사이트>-caddy-emergency.socket
   kasl-render <사이트>
   kasl-svc start <사이트> <사이트>-caddy.service <사이트>-tunnel.service
   ```

3. 운영자 PC에서 본 설정을 다시 실행해(`./kasl ops install server-tools <별칭>`. 서버의 기록과 다른 `EDGE_MODE`를 입력합니다) 서버의 80·443을 닫고, AWS 방화벽에서도 닫습니다. 서버에서 직접 할 때는 1번의 인자에 `--edge-direct` 대신 `--edge-off`를 지정합니다.

> **참고**: 비상용 리버스 프록시를 사용하는 동안 `server-check`는 "기준에 없는 TCP 포트를 받는 규칙이 있습니다"라는 경고를 냅니다. 되돌린 뒤에는 사라집니다.

<!-- 확인 필요: 이 절차는 실제 서버에서 돌려 보지 않았다(`infra/server/README.md` "검증용 서버에서 확인할 것"). 검증용 서버에서 소켓 유닛이 80·443을 열고 비상용 리버스 프록시가 넘겨받는지, 인증서 발급, 되돌리기를 확인한 뒤 화면 출력을 더한다 -->
