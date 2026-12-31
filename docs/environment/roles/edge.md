# 외부 진입 (edge)

[운영 환경 조건](../README.md)의 역할 문서입니다. 법령에 관한 내용은 법률 자문이 아닙니다.

## 역할과 권장 구현

인터넷의 방문자를 받아 TLS를 끝내고, 캐시와 넓은 차단 규칙을 거친 요청만 서버로 보냅니다.

권장 인프라는 **Cloudflare**와 **Cloudflare Tunnel**(`cloudflared` 컨테이너)을 사용합니다. `cloudflared`가 서버에서 바깥으로 연결하므로 서버에 들어오는 웹 포트(80·443)가 없습니다. 서버에 열린 포트는 관리 접속용 WireGuard 하나입니다.

| 항목 | 권장 구현 |
| --- | --- |
| TLS | Cloudflare가 방문자 구간을 받습니다. 서버 안(앞단 프록시까지)은 HTTP |
| 도메인 | 본 사이트(`example.org`, `www`는 Cloudflare에서 301로 하나로)와 media 도메인(`media.example.org`). Cloudflare 무료 인증서는 한 단계 아래 하위 도메인까지입니다 |
| 방문자 IP | Cloudflare가 `CF-Connecting-IP`를 기록합니다 |
| 캐시 | media 도메인의 파일은 엣지에 1년(`s-maxage=31536000`), 삭제·비공개 때 앱이 URL 단위로 퍼지합니다. 방문자의 브라우저는 최대 1일(`max-age=86400`) 보관하고 원격으로 삭제할 수 없습니다. 앱 설정 `kasl.media.browser-max-age`로 줄일 수 있습니다. 페이지 HTML은 엣지에 캐시하지 않습니다(`no-cache` + ETag) |
| 규칙(무료) | ① 스캐너가 찾는 주소(`.php`, `wp-`, `.env`, `.git`, `cgi-bin` 등) 차단 ② 관리자 영역(관리자 주소, `/api/admin`)에 국외 요청은 관리형 챌린지(차단이 아님) ③ 관리자 로그인 API 횟수 제한 ④ media 도메인에서 쿼리가 있거나 `Origin`·`X-Forwarded-Host`·`X-Host`·`X-Forwarded-Scheme`·`X-Original-URL`·`X-Rewrite-URL`·`Forwarded` 헤더가 실린 요청은 캐시하지 않음(Cache Rule의 Bypass cache. 서명된 임시 주소와, URL 단위 퍼지가 삭제하지 못하는 변형 사본이 엣지에 남지 않게 합니다. 앱도 서명 없는 공개 파일 요청에 쿼리가 있으면 쿼리를 뗀 주소로 보내고(302, `private, no-store`), `Origin`이 실린 요청은 `private, no-store`로 답합니다). Bot Fight Mode는 비활성화합니다 |
| AI 크롤러 | 관리자가 AI 크롤러 허용을 변경하면 앱이 robots.txt를 변경하고 운영자에게 "앞단 설정도 맞춰 주세요" 메일을 보냅니다. 운영자가 Cloudflare의 AI 봇 차단을 직접 맞춥니다 |

### 규칙의 예시 (Cloudflare)

위 표의 "규칙(무료)" ①~③을 Cloudflare 관리 화면의 식 편집기(Edit expression)에 입력하는 값입니다. 무료 요금제에서는 사용자 지정 규칙(Custom rules)을 5개, 횟수 제한 규칙(Rate limiting rules)을 1개 만들 수 있고, 정규식 연산자 `matches`는 사용할 수 없습니다. 아래 식은 이 범위 안에 있습니다. 문자열 비교는 대소문자를 구분하므로 `lower()`를 사용합니다.

`<관리자 주소>`는 사이트의 실제 관리자 주소(`/`로 시작)로 변경합니다. 이 주소를 저장소의 문서나 공개된 곳에 기재하지 않습니다.

**① 스캐너가 찾는 주소** (사용자 지정 규칙, 동작 Block)

```
(ends_with(lower(http.request.uri.path), ".php"))
or (starts_with(lower(http.request.uri.path), "/wp-"))
or (lower(http.request.uri.path) contains "/.env")
or (lower(http.request.uri.path) contains "/.git")
or (starts_with(lower(http.request.uri.path), "/cgi-bin/"))
```

이전 사이트의 `.php` 주소를 새 주소로 이동시키면(301) 첫 줄을 제외합니다. 차단이 앱의 이동보다 먼저 적용되어 방문자가 새 주소로 가지 못합니다. 점으로 시작하는 주소를 모두 차단하지 않습니다. `/.well-known/`은 도메인 확인 등에 사용됩니다.

**② 관리자 영역의 국외 요청** (사용자 지정 규칙, 동작 Managed Challenge)

```
(ip.src.country ne "KR") and (
  http.request.uri.path eq "<관리자 주소>"
  or starts_with(http.request.uri.path, "<관리자 주소>/")
  or starts_with(http.request.uri.path, "/api/admin/")
)
```

챌린지는 화면을 여는 요청에서 통과해야 하고, 화면이 보내는 API 요청은 스스로 통과하지 못합니다. 관리자가 국외에서 일하는 동안 저장이나 업로드가 실패하면 화면을 새로고침해 다시 통과합니다. 통과한 상태의 유지 시간(Challenge Passage)은 기본 30분입니다. `/api/admin/`을 화면 없이 호출하는 프로그램이 국외에 있으면 차단됩니다. KASL의 관리자 API는 화면에서 로그인한 관리자만 사용합니다.

**③ 관리자 로그인 API** (횟수 제한 규칙)

```
starts_with(http.request.uri.path, "/api/admin/auth/login/")
or starts_with(http.request.uri.path, "/api/admin/auth/recovery/")
```

| 항목 | 값 | 이유 |
| --- | --- | --- |
| 세는 기준 | IP | 무료 요금제에서 선택할 수 있는 기준 |
| 기간 | 10초 | 무료 요금제에서 선택할 수 있는 기간 |
| 요청 수 | 20 | 로그인 한 번이 두 요청입니다(`…/login/options`, `…/login/verify`). 한 사무실에서 공인 IP 하나로 여러 명이 동시에 로그인해도 도달하지 않습니다 |
| 동작과 차단 시간 | Block, 10초 | 무료 요금제에서 선택할 수 있는 시간 |

이 규칙은 짧은 시간에 몰리는 요청을 서버 앞에서 줄이는 용도입니다. 반복되는 로그인 실패는 앱이 따로 제한합니다(계정 잠금, 등록되지 않은 키의 IP별 제한). `/api/admin/auth/` 전체를 지정하지 않습니다. 로그인 상태 확인과 연장 요청(`…/me`, `…/keepalive`)이 함께 집계됩니다.

**차단하지 않아야 하는 요청**: 규칙을 추가하거나 범위를 넓힐 때 아래가 포함되지 않는지 확인합니다. 위의 예시는 포함하지 않습니다(②의 국외 관리자 제외).

| 요청 | 주소 |
| --- | --- |
| 파일 업로드 | `/api/admin/files/*`, `/api/member/uploads/*`, `/api/admin/legal-requests/with-files`, `/api/admin/legal-requests/*/files` |
| 공개 API와 이를 호출하는 다른 서버 | `/api/public/*`(`X-Kasl-Api-Key` 헤더를 보내는 서버는 브라우저가 아니므로 챌린지를 통과하지 못합니다) |
| 다른 서비스가 사이트에 결과를 보내는 주소 | `/api/inbound/*`. 보내는 서버가 국외에 있을 수 있어 국가 조건과 챌린지를 적용하지 않습니다 |
| 소셜 로그인에서 돌아오는 주소 | `/member/social/callback/*`, `/api/member/auth/social/*` |

출처: [Custom rules](https://developers.cloudflare.com/waf/custom-rules/), [Rate limiting rules](https://developers.cloudflare.com/waf/rate-limiting-rules/), [Operators](https://developers.cloudflare.com/ruleset-engine/rules-language/operators/), [Challenge Passage](https://developers.cloudflare.com/cloudflare-challenges/challenge-types/challenge-pages/challenge-passage/)(2026-12-31 확인)

<!-- 확인 필요: 문서로만 확인했다. 실제 무료 요금제의 관리 화면에 식을 입력해 저장되는지, 국외 관리자의 저장·업로드가 챌린지 통과 뒤 되는지 확인하지 않았다 -->

## 지켜야 할 약속

다른 CDN·WAF·자체 외부 접속 장비로 변경해도 아래를 지킵니다.

1. **방문자 IP 헤더**: 앞단 프록시를 거쳐 앱에 닿는 요청에 실제 방문자의 IP **하나**가 헤더(`kasl.proxy.client-ip-header`, 기본 `CF-Connecting-IP`)로 들어갑니다. 방문자가 보낸 같은 이름의 헤더는 삭제하거나 덮어씁니다. 이 값으로 IP 접근 제어, 횟수 제한, 감사 로그, 방문자 접속 로그가 동작합니다. 헤더 이름을 변경하면 앱 설정도 변경합니다.
2. **TLS**: 방문자 구간은 HTTPS만. 앱은 `Secure`·`__Host-` 쿠키를 사용하고 이를 비활성화할 수 없으므로 HTTP로는 로그인이 되지 않습니다. 사이트 주소(`kasl.site.base-url`)와 media 주소(`kasl.media.base-url`)는 https입니다.
3. **캐시**: 앱이 내는 `Cache-Control`을 따릅니다. 특히 `private, no-store`(서명된 임시 주소, 비공개 파일, 점검 중 확인 쿠키로 받은 응답, 404)는 엣지에 남기지 않습니다. 서명된 임시 주소(`sig` 쿼리)를 캐시하면 기한이 지나도 엣지에서 파일이 나가고 URL 퍼지로도 삭제할 수 없습니다.
4. **캐시 퍼지**: 엣지에 캐시가 있으면 앱이 삭제할 수 있어야 합니다. Cloudflare면 `kasl.cache-purge.provider=cloudflare`와 zone id, 캐시 퍼지 권한만 가진 토큰을 줍니다. 다른 CDN이면 `CachePurger` 빈을 사이트가 만듭니다. 엣지에 캐시가 없으면 `kasl.cache-purge.provider=none`을 명시합니다. 운영 환경에서는 이 값을 지정하지 않으면 앱이 시작하지 않습니다.
5. **AI 크롤러 알림**: 앞단에 봇 차단 기능이 없으면 `kasl.seo.ai-crawlers-edge-sync=false`로 둡니다(그러면 앱이 robots.txt만 변경하고 운영자에게 알리지 않습니다).
6. **점검·장애 응답**: 503과 `X-Kasl-State`, `Retry-After`를 변경하지 않고 넘깁니다. 503을 캐시하지 않습니다.
7. **본문 크기**: 파일을 업로드하는 API(`/api/admin/files/*`, `/api/member/uploads/*`, `/api/admin/legal-requests/with-files`, `/api/admin/legal-requests/*/files`)는 앞단 프록시의 한도(`site.conf`의 `UPLOAD_MAX_MIB`, 기본 27MiB)까지 통과시킵니다(`ops check site-conf`가 알림으로 그 값을 표시합니다).
8. **들어오는 길**: 웹 요청이 이 역할과 앞단 프록시를 건너뛰고 앱에 닿는 길이 없게 합니다.
9. **외부 서버의 호출**: `/api/inbound/`를 사용하는 사이트면 이 경로를 봇 차단과 챌린지에서 제외합니다. 외부 업체의 서버는 챌린지를 통과할 수 없어 통지를 받지 못합니다. 업체가 보내는 IP를 공개하면 이 경로를 그 IP만 허용합니다. 요청의 본문과 헤더는 변경하지 않고 전달합니다(서명이 맞지 않게 됩니다).

## KASL이 보증하지 않는 것

- 다른 CDN·WAF의 규칙이 KASL의 정상 요청(관리자 API의 JSON, 업로드, 패스키)을 차단하지 않는지. 권장 규칙의 목록만 위에 있고 다른 제품의 설정 예시는 없습니다.
- 자체 장비가 방문자가 보낸 같은 이름의 헤더를 삭제하거나 덮어쓰는지. KASL 서버는 그 장비(`EDGE_TRUSTED`)가 아닌 출발지를 차단할 뿐이고, 장비를 거쳐 온 헤더의 값은 그대로 믿습니다. 장비가 헤더를 그대로 흘리면 IP 접근 제어와 횟수 제한이 무력해집니다.
- 다른 CDN의 캐시 퍼지 구현(사이트가 만든 `CachePurger`)이 맞게 삭제하는지.
- 서버를 종료할 때의 안내 화면. Cloudflare Workers를 사용하던 사이트는 이 역할을 변경하면 그 길을 직접 다시 만듭니다. 서버 밖 상태 확인은 권장 인프라에도 포함되어 있지 않으므로 어느 쪽이든 따로 설정합니다([monitoring.md](monitoring.md)).

## 대신 갖출 법적 의무

- **안전성 확보조치 기준 제7조 ④**(인터넷 구간 암호화): 방문자 구간 TLS.
- **같은 기준 제6조 ① 1호·2호**(침입차단·침입탐지): 앞단의 차단 규칙과 탐지. 앱의 IP 접근 제어와 이상 징후 탐지는 그대로 동작합니다.
- **개인정보 보호법 제26조**(처리위탁 공개): 앞단 업체가 방문자 요청(개인정보 포함)을 다루면 수탁자로 처리방침에 기재합니다.
- **같은 법 제28조의8**(국외 이전): 앞단 업체가 국외에서 요청을 처리·저장하면 처리방침에 기재합니다.

## 권장 인프라에서 바꾸는 법

`deploy/site.conf`에 `EDGE=external`과 `EDGE_CLIENT_IP_HEADER=<앞단 장비가 방문자 IP를 넣는 헤더 이름>`(예: `X-Real-IP`), 서버의 `server.conf`에 `EDGE_LISTEN=<이 서버의 주소>:<포트>`(1024 이상)와 `EDGE_TRUSTED=<자체 장비의 주소나 대역, 쉼표로 나눔>`(필수)을 지정합니다. `kasl-render`가 Cloudflare 터널 유닛을 만들지 않고, 앞단 프록시(Caddy)가 그 주소에서 자체 장비의 요청만 받게 하며(소켓 유닛 `<사이트>-caddy.socket`), 앱의 `kasl.proxy.client-ip-header`와 Caddy 접속 로그의 방문자 IP를 그 헤더로 맞춥니다. 앱 유닛은 Cloudflare 캐시 퍼지를 정하지 않고 그 토큰도 붙이지 않습니다: 사이트의 `application.yaml`에 `kasl.cache-purge.provider`(앞단에 캐시가 없으면 `none`, 다른 CDN이면 `CachePurger` 빈)를 지정합니다. 앞단에 봇 차단이 없으면 `kasl.seo.ai-crawlers-edge-sync: false`도 지정합니다.

- **그 포트는 자체 장비에서만 닿습니다. KASL 서버 안의 두 겹이 지킵니다**. 앱은 앞단 프록시가 넘긴 방문자 IP 헤더를 믿으므로, 다른 곳이 그 포트에 닿으면 헤더를 지어내 IP 접근 제어·횟수 제한·접속 기록을 속일 수 있기 때문입니다.
  1. **서버의 nftables**: 운영자 PC의 서버 파일(`deploy/servers/<별칭>.conf`)에 같은 `EDGE_LISTEN`·`EDGE_TRUSTED`를 입력하고 `./kasl ops install server-tools <별칭>`을 실행합니다(`server-setup … --edge-listen … --edge-trusted …`로 넘어갑니다). 그 포트를 그 주소에서 온 연결만 받는 규칙이 들어가고, 값은 서버의 `/etc/kasl/setup.conf`에 남습니다. `EDGE`를 `recommended`로 되돌리면 다음 서버 설정이 닫습니다(`--edge-off`). 그 포트를 여는 규칙을 직접 추가하지 않습니다.
  2. **앞단 프록시(Caddy)**: 연결의 출발지(TCP 연결의 실제 주소. 헤더가 아닙니다)가 `EDGE_TRUSTED` 밖이면 403으로 끝내고 방문자 IP 헤더를 앱에 넘기지 않습니다.
  - 운영 주체에게 방화벽 장비가 없거나 그 설정을 믿기 어려워도 이 두 겹은 그대로입니다. 자체 방화벽·보안 그룹에서도 그 포트를 장비의 주소에만 열면 한 겹이 추가되지만, KASL은 거기에 기대지 않습니다.
  - `EDGE_TRUSTED`에는 장비의 주소만 입력합니다(IPv4 주소나 CIDR, 32개까지). 전체 대역(`0.0.0.0/0`)과 `/8`보다 넓은 대역, IPv6는 거부되고, `/16`보다 넓으면 `server-check`와 `ops check site-conf --server-conf <파일>`이 경고합니다. 목록 안의 어느 주소든 방문자 IP 헤더를 지어낼 수 있다고 가정하고 좁게 지정합니다.
  - `server-check`가 nftables 규칙이 있고 출발지를 거는지, 두 겹의 출발지가 `server.conf`와 같은지, 소켓 유닛이 활성화되어 있는지 확인합니다.
- 비상 설정(`kasl-render --emergency`, Caddy가 직접 TLS)은 Cloudflare를 사용하는 구성 전용이라 거부됩니다.
- `./kasl ops check site-conf`와 `kasl-render`가 값과 조합(헤더 이름이 없음, `EDGE_LISTEN`·`EDGE_TRUSTED`가 없음 등)을 보고, 이 문서를 가리키는 알림을 냅니다. `server.conf`는 서버에만 있으므로 올리기 전에 확인하려면 `./kasl ops check site-conf --server-conf <파일>`을 사용합니다.
- 확인 전: 소켓 유닛이 연 포트를 Caddy 컨테이너가 넘겨받는 것은 개발 환경(Fedora의 Podman 6.1)에서만 실행해 봤습니다. 실제 서버(Ubuntu의 Podman)에서의 동작은 검증용 서버에서 확인합니다.

## CDN·웹 방화벽 없이 (`EDGE=direct`)

Cloudflare도 자체 외부 접속 장비도 두지 않고, 권장 인프라의 앞단 프록시(Caddy)가 인터넷에서 바로 받는 구성입니다. 해외 CDN을 쓰기 어렵고 앞단 장비도 없는 사이트를 위한 것입니다.

> **앞단 보호 없음**: 서비스 거부 공격 흡수, 웹 방화벽(스캐너 차단·국외 챌린지·횟수 제한 규칙), CDN 캐시가 없습니다. 모든 요청과 파일 전송이 이 서버에 바로 닿습니다. `ops check site-conf`·`kasl-render`·`server-check`가 `[알림]`으로 이것을 알립니다. 서버의 주소가 DNS에 드러나므로 AWS 방화벽과 서버의 nftables가 80·443과 WireGuard 밖을 닫고 있는지가 더 중요해집니다.

> **알려진 문제**: 지금 고정한 Caddy 2.11.9는 TLS 핸드셰이크에서 긴 서버 이름을 처리하는 데 CPU를 과하게 사용합니다(CVE-2026-97044). 인증 없이 443에 닿는 누구나 요청 하나로 몇 초씩 CPU를 사용하게 할 수 있어 사이트가 느려지거나 중단될 수 있습니다. 정보 노출은 없습니다. 이 문제가 수정된 Caddy 버전이 출시되면 업그레이드합니다. Cloudflare 터널이나 다른 외부 접속 장비 뒤의 구성은 해당하지 않습니다.

| 항목 | 이 구성 |
| --- | --- |
| TLS | Caddy가 ACME로 인증서를 직접 받고 갱신합니다(본 사이트, `www`, media 도메인. 세 이름 모두 DNS가 이 서버를 가리켜야 합니다). TLS 1.2 이상, HTTP/1.1과 HTTP/2(HTTP/3은 열지 않습니다). 인증서와 ACME 계정은 `/srv/<사이트>/caddy-data/`에 남습니다 |
| 80번 | 인증서 발급과 HTTPS로 넘기기(308)만 합니다. 앱에 닿지 않습니다 |
| 방문자 IP | 어떤 헤더도 믿지 않습니다. Caddy가 방문자가 보낸 방문자 IP 헤더(`CF-Connecting-IP`, `True-Client-IP`, `X-Real-IP`, `X-Client-IP`, `Forwarded`, `X-Forwarded-For`)를 삭제하거나 덮어쓰고, 자기가 본 TCP 연결의 주소를 `X-Kasl-Client-Ip`에 넣어 앱에 넘깁니다. 앱은 그 헤더만 읽습니다(앱 유닛의 `kasl.proxy.client-ip-header`). 접속 로그의 방문자 IP도 연결 주소입니다 |
| 호스트 포트 | 80·443을 소켓 유닛(`<사이트>-caddy.socket`)이 열어 Caddy에 넘깁니다. `PublishPort`를 거치면 방문자의 주소가 가려집니다 |
| 캐시 퍼지 | 없음. 앱 유닛이 `kasl.cache-purge.provider=none`을 지정합니다(`application.yaml`의 값은 사용되지 않습니다). media 파일의 `s-maxage`는 받을 엣지가 없습니다 |
| 그 밖 | 안내 응답의 보안 헤더(HSTS 등), 업로드 한도(`UPLOAD_MAX_MIB`), 점검 모드와 확인 링크, 장애 안내, 접속 로그의 3개월 보관은 권장 구성과 같습니다(같은 Caddyfile 템플릿입니다). 앱이 붙이는 보안 헤더(HSTS, CSP)도 그대로입니다 |

변경하는 법:

차례는 운영자 설명서 [역할 변경하기](../../manual/operator/10-roles.md)의 "외부 진입 장비 없이 받기"에 있습니다. 거기에 없는 것만 설명합니다.

- `site.conf`의 `PROXY`는 `recommended`이고, `server.conf`에 `EDGE_LISTEN`·`EDGE_TRUSTED`를 두지 않습니다.
- `./kasl ops install server-tools <별칭>`이 `site.conf`의 `EDGE=direct`를 보고 `server-setup … --edge-direct`를 지정합니다. nftables가 80·443을 모두에게 열고, 서비스 사용자의 소켓 유닛이 그 포트를 열 수 있게 `net.ipv4.ip_unprivileged_port_start=80`을 둡니다. 값은 root의 `/etc/kasl/setup.conf`에 남습니다.
- `kasl-install-site <사이트>`가 소켓 유닛을 활성화합니다. 터널 유닛과 Cloudflare 비밀 값(터널 토큰, 캐시 퍼지 토큰)은 만들지도 묻지도 않습니다.
- `server-check`가 nftables 규칙, 문턱 값, 소켓 유닛, 채운 Caddyfile(방문자 IP 덮어쓰기), 인증서 폴더를 확인합니다.

갖출 것과 한계:

- 서버 밖 상태 확인은 이 구성에서도 따로 설정합니다. Cloudflare가 아닌 곳에서 `https://<사이트>/health`를 보게 합니다([monitoring.md](monitoring.md)).
- 서버를 종료할 때의 안내 화면은 Cloudflare Workers를 전제로 하므로 이 구성에서는 사용할 수 없습니다.
- 스캐너 차단, 관리자 영역의 국외 챌린지 같은 Cloudflare 규칙이 없습니다. 앱의 IP 접근 제어(국내 IP 목록, 관리자 IP 허용)와 횟수 제한은 그대로 동작합니다. 방문자 IP가 연결 주소라서 지어낼 수 없습니다.
- AI 크롤러는 앞단 차단이 없으므로 `kasl.seo.ai-crawlers-edge-sync=false`로 둡니다.
- 인증서 발급은 공개 인증 기관(Let's Encrypt 등)에 도메인 이름이 알려집니다(인증서 투명성 기록). 발급 한도가 있으므로 `caddy-data/`를 삭제하지 않습니다.
- 비상 설정(`kasl-render --emergency`)은 Cloudflare를 사용하는 구성 전용이라 거부됩니다(이 구성은 평소에 이미 직접 받습니다).
- 확인 전: 실제 인증서 발급(ACME), 서비스 사용자의 소켓 유닛이 80·443을 여는 것, Ubuntu의 Podman에서 소켓 둘을 넘겨받는 것은 검증용 서버에서 확인합니다. 개발 환경에서는 내부 인증 기관과 루프백의 높은 포트로만 실행해 봤습니다(./kasl-repo check deploy ⑥-5).

되돌리기: `EDGE=recommended`(또는 `external`)로 되돌리고 `kasl-render`로 유닛을 다시 만든 뒤, 서버 설정을 `--edge-off`(또는 `--edge-listen`·`--edge-trusted`)로 다시 실행해 80·443을 닫습니다. AWS 방화벽의 80·443도 닫습니다.

## 사람이 확인하는 법

1. 밖에서 `https://<사이트>/health`가 200 `{"status":"ok"}`이고 응답에 `Cache-Control: no-store`가 있습니다.
2. 관리자 화면의 IP 접근 제어 화면에서 내 접속 IP가 실제 공인 IP로 표시됩니다. 요청에 `CF-Connecting-IP: 198.51.100.7`(또는 변경한 헤더 이름)을 지어 넣어도 내 IP가 그대로입니다.
   - `EDGE=external`: 자체 장비가 아닌 기기(같은 망의 다른 서버나 PC)에서 `EDGE_LISTEN`으로 바로 요청하면 닿지 않습니다(서버의 nftables). 서버 자신에서 `curl -H 'Host: <사이트 도메인>' http://<EDGE_LISTEN>/`은 403입니다(앞단 프록시의 출발지 검사. 서버 자신의 주소가 `EDGE_TRUSTED`에 없을 때).
   - `EDGE=direct`: 밖에서 `curl -I http://<사이트>/`가 308로 `https://`를 가리키고, `https://<사이트>/`의 인증서가 공개 인증 기관의 것입니다. `X-Kasl-Client-Ip: 198.51.100.7`이나 `X-Forwarded-For`를 지어 넣어도 관리자 화면의 내 접속 IP가 그대로입니다.
3. 관리자 화면에서 공개 이미지를 비공개로 변경하면, 그 이미지 주소가 잠시 뒤 엣지에서도 404입니다.
   - 변경하기 전에 `?k=1`을 붙인 주소와 `Origin: https://x.example`을 실은 요청을 두 번씩 받아 `cf-cache-status`가 `HIT`가 아닌지(앱은 쿼리가 붙은 요청에 302, `Origin`이 실린 요청에 200으로 답하고 둘 다 `private, no-store`입니다) 보고, 변경한 뒤에는 둘 다 404인지 확인합니다.
4. 정상 검색 봇(Googlebot, Yeti, Bingbot, Daum)이 차단 규칙에 걸리지 않습니다.

## 되돌리기

`EDGE=recommended`로 되돌리고 `EDGE_CLIENT_IP_HEADER`와 `server.conf`의 `EDGE_LISTEN`·`EDGE_TRUSTED`를 삭제한 뒤 소켓 유닛을 비활성화하고(`systemctl --user disable --now <사이트>-caddy.socket`, 서비스 사용자로) `kasl-render`로 유닛을 다시 만들고, 서버 설정을 `--edge-off`로 다시 실행해 방화벽의 그 포트를 닫고, Cloudflare 터널 토큰과 캐시 퍼지 토큰을 비밀 값으로 등록합니다. DNS를 Cloudflare로 되돌리고, 사이트의 `application.yaml`에 지정한 `kasl.cache-purge.provider`를 삭제합니다(앱 유닛이 `cloudflare`를 지정합니다). zone id는 `app.env`입니다. 앱 데이터는 변경되지 않습니다.
