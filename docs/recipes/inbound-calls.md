# 외부 서버가 보내는 요청 받기

결제대행 업체의 결과 통지처럼 외부 업체의 서버가 사이트를 호출하는 주소(웹훅)를 만들 때 사용합니다. 방문자의 브라우저가 보내는 요청은 이 방법으로 받지 않습니다([public-screen.md](public-screen.md) "비회원이 쓰는 주소").

샘플: 데모의 `partnervisit`(제휴사의 방문 접수).

## 만드는 순서

1. 업체의 규격에서 네 가지를 확인합니다: 서명하는 방법과 대상, 서명 시각, 이벤트마다 다른 번호, 응답 제한 시간과 다시 보내는 횟수.
2. 검증 구현(`InboundVerifier`)을 작성합니다. 업체마다 하나입니다.
3. 처리 메소드에 `@InboundCall`을 붙입니다. 주소는 `/api/inbound/` 아래에만 둘 수 있습니다.
4. 계약 테스트를 상속한 테스트를 작성합니다. 없으면 `SiteStartupTest`가 실패합니다.
5. 비밀 값을 등록하고 업체의 관리 화면에 주소를 입력합니다.

```java
@Component
class PartnerVerifier implements InboundVerifier {

    @Override
    public InboundScheme scheme() {
        return InboundScheme.signed();
    }

    @Override
    public InboundCheck verify(InboundRequest request, InboundSecrets secrets) {
        String time = request.header("X-Partner-Time");
        String eventId = request.header("X-Partner-Event");
        boolean valid = HmacSignature.sha256(secrets)
                .signed(time)
                .signed(".")
                .signed(eventId)
                .signed(".")
                .signed(request.body())
                .matchesHex(request.header("X-Partner-Signature"));
        return valid ? InboundCheck.accepted(eventId, InboundCheck.epochSeconds(time)) : InboundCheck.rejected();
    }
}
```

```java
@InboundCall(caller = "partner", verifier = PartnerVerifier.class, limit = 120)
@PostMapping("/api/inbound/partner-visits")
void receive(InboundMessage message) {
    PartnerVisit visit = message.json(PartnerVisit.class);
    // 저장한다. @Transactional을 붙이지 않는다
}
```

| `@InboundCall`의 값 | 내용 |
| --- | --- |
| `caller` | 호출자의 이름(소문자와 숫자 30자 이하). 주소마다 다르게 지정합니다. 한 업체의 통지가 여러 종류면 주소 하나로 받아 본문으로 구분합니다 |
| `verifier` | 검증 구현. 인터페이스를 지정하고 구현을 빈 하나로 등록해도 됩니다 |
| `limit`, `windowMinutes` | 호출자의 한도(1~6000회)와 집계 시간(1~60분, 기본 1분) |
| `maxBodyKb` | 본문의 크기(1~1024KB, 기본 64KB) |

처리 메소드는 `InboundMessage` 하나만 받고 값을 돌려주지 않습니다. 로그인 정보, 쿠키, 헤더는 받을 수 없습니다. 규칙에 맞지 않으면 앱이 시작하지 않고 수정할 것을 알립니다.

## 코어가 하는 일

- **확인하기 전에는 처리하지 않습니다.** 서명이 틀리거나 시각이 5분(기본)을 벗어나면 401입니다. 다른 처리기가 넘긴 요청이나 직접 호출도 거부합니다.
- **한 번만 처리합니다.** 이벤트 번호의 기록과 처리 메소드의 DB 변경을 한 트랜잭션에서 저장합니다. 같은 이벤트가 다시 오거나 동시에 오면 처리하지 않고 200으로 답합니다. 번호가 같은데 내용이 다르면 409입니다.
- **실패하면 모두 취소합니다.** 처리 메소드가 예외를 던지면 500으로 답하고 아무것도 남지 않습니다. 업체가 다시 보내면 처리합니다.
- **횟수를 제한합니다.** 한 IP에서 1분에 30번 실패하면 그 IP의 요청을 1분 동안 429로 거부합니다.
- **본문과 비밀 값을 로그에 남기지 않습니다.** 호출자, 이벤트 번호, 크기, 결과만 남깁니다. 처리 메소드가 던진 예외의 메시지도 제외합니다. 사이트 코드에서도 받은 본문을 로그에 남기지 않습니다.
- **계속 실패하면 알립니다.** 하루에 5번 이상 실패하고 처리한 이벤트가 없으면 운영 알림 메일을 하루에 한 번 보냅니다.

처리한 이벤트의 번호는 30일 동안 보관합니다(`kasl.inbound.event-retention`, 7~90일). 업체가 다시 보내는 기간보다 길어야 합니다. 받은 본문은 저장하지 않습니다.

## 확인하는 방식 선택하기

검증 구현의 `scheme()`이 방식을 정합니다. 위에 있는 것부터 사용할 수 있는지 확인합니다.

| 업체의 규격 | 선언 | `verify`가 돌려주는 값 |
| --- | --- | --- |
| 서명과 서명 시각을 보냄 | `InboundScheme.signed()` | `InboundCheck.accepted(번호, 시각)` |
| 서명이나 비밀 값은 있지만 시각이 없음 | `InboundScheme.signedWithoutTimestamp("이유")` | `InboundCheck.acceptedWithoutTimestamp(번호)` |
| 서명이 없고, 업체의 조회 API로 확인할 수 있음 | `InboundScheme.lookup("이유")` | `InboundCheck.confirmed(번호, 확인한 내용)` |

확인하지 못한 요청은 `rejected()`(401), 업체가 응답하지 않아 지금 확인할 수 없으면 `unavailable()`(503)입니다. 셋 모두 사용할 수 없는 업체의 요청은 받지 않습니다.

- **시각이 없으면** 이벤트 번호의 보관 기간이 지난 뒤에 재전송한 요청을 구분할 수 없습니다. 처리 메소드에서 현재 상태를 확인합니다.
- 업체가 발급한 비밀 값이 32자보다 짧으면 `.issuedSecret()`을 추가합니다. 16자까지 허용합니다.
- 공개 키로 서명하는 업체면 `.withoutSharedSecret("이유")`를 추가합니다. 비밀 값을 등록하지 않습니다.
- 서명 대상은 규격에 있는 순서대로 `signed(…)`에 넣습니다. 본문 뒤에 헤더 값을 붙이는 규격이면 `.signed(request.body()).signed(request.header("…"))`입니다. 필요한 헤더가 없으면 일치하지 않는 것으로 봅니다.
- 서명 헤더 하나에 값이 여러 개면(업체가 비밀 값을 교체하는 동안 등) `.matchesAnyHex(request.headerValues("…", ","))`로 비교합니다. 10개까지 비교합니다.
- 업체가 정해진 성공 응답을 요구하면 `.successBody(MediaType.TEXT_PLAIN, "OK")`처럼 지정합니다.
- **이벤트 번호는 서명 대상에 있는 값을 사용합니다.** 서명하지 않은 헤더의 번호를 사용하면 같은 요청을 번호만 변경해 다시 보낼 수 있습니다. 업체가 번호를 보내지 않으면 `request.contentId()`(본문의 해시)를 사용합니다. 시각도 서명 대상이면 `contentId(시각)`으로 함께 넣습니다.

### 조회로 확인하기

서명이 없는 요청은 누구나 보낼 수 있습니다. 받은 본문에서는 **조회할 번호만** 읽고, 업체의 조회 API가 돌려준 내용을 `confirmed`에 넣습니다. 처리 메소드의 `InboundMessage`에는 받은 본문이 아니라 이 내용이 들어 있습니다.

```java
@Override
public InboundCheck verify(InboundRequest request, InboundSecrets secrets) {
    String id = request.formValue("id");
    if (id == null || !ID.matcher(id).matches()) {
        return InboundCheck.rejected();
    }
    Optional<Delivery> delivery = client.find(id); // 업체의 조회 API
    return delivery
            .map(found -> InboundCheck.confirmed(found.id() + ":" + found.status(), json.writeValueAsString(found)))
            .orElseGet(InboundCheck::rejected);
}
```

- 조회는 트랜잭션이 시작되기 전에 실행됩니다. DB 연결도 사용하지 않습니다. 8초 안에 끝나지 않으면 코어가 조회를 중단시키고 503으로 답합니다. 조회하는 클라이언트에도 그보다 짧은 연결·응답 제한 시간을 지정합니다.
- 이벤트 번호에는 조회한 **상태를 함께** 넣습니다. 번호만 사용하면 상태가 변경된 뒤의 통지를 이미 처리한 것으로 봅니다.
- `confirmed`에는 처리에 필요한 값만, 조회할 때마다 같은 내용이 되게 넣습니다. 조회 시각처럼 매번 다른 값이 있으면 다시 온 통지가 409가 됩니다.
- 위조한 요청이 업체에 대한 대량 조회로 이어지지 않게, 호출자의 한도를 조회하기 **전에** 집계하고 동시에 8개까지만 조회합니다. `limit`은 업체가 보내는 양에 맞춰 작게 지정합니다. 여러 IP에서 위조한 요청을 보내면 한도가 소진되어 정상 통지도 429가 될 수 있으므로, 업체가 보내는 IP를 공개하면 CDN이나 방화벽에서 이 주소를 그 IP만 허용합니다.
- 조회 API의 주소와 키는 [external-services.md](external-services.md)대로 등록합니다.

## 처리 메소드 작성하기

- **메일 발송과 외부 API 호출을 하지 않습니다.** 트랜잭션이 길어져 업체의 제한 시간을 넘고, 취소해도 되돌릴 수 없습니다. DB에 할 일을 저장하고 예약 작업에서 실행합니다. 코어의 메일 발송 대기열(`MailOutbox.enqueue`)은 DB에 저장하므로 사용할 수 있습니다.
- **순서가 뒤바뀔 수 있습니다.** 업체가 "취소"를 "완료"보다 먼저 보낼 수 있습니다. 받은 값으로 덮어쓰지 않고 현재 상태에서 가능한 변경인지 비교합니다.
- **금액처럼 사이트가 정한 값은 저장된 값과 비교합니다.** 서명이 맞아도 다른 주문의 통지일 수 있습니다.
- **다시 보내도 처리할 수 없는 이벤트**(모르는 종류, 이미 삭제한 대상)에는 예외를 던지지 않고 정상으로 끝냅니다. 예외를 던지면 업체가 계속 다시 보냅니다.
- 회원 전용 콘텐츠의 테이블은 읽을 수 없습니다. 로그인한 회원의 요청이 아니기 때문입니다.

## 응답

| 상태 | 이유 |
| --- | --- |
| 200 | 처리했거나 이미 처리한 이벤트 |
| 400, 411, 413, 415 | 주소에 쿼리가 있거나 `message.json(…)`이 읽지 못한 본문, `Content-Length`가 없음, 본문이 큼, 압축하거나 multipart로 보냄 |
| 401 | 확인하지 못함 |
| 404 | 선언하지 않은 주소이거나 POST가 아님 |
| 409 | 번호가 같은 이벤트의 내용이 다름 |
| 429 | 한도를 넘음 |
| 500 | 처리하지 못함. 저장한 것이 없음 |
| 503 | 비밀 값이 없음(개발 환경), 업체에 조회하지 못함, 점검 중 |

`Content-Length` 없이 나누어 보내는(chunked) 업체와, 주소를 등록할 때 GET으로 확인하는 업체는 받을 수 없습니다.

## 테스트

서명으로 확인하면 `InboundCallContractTest`, 조회로 확인하면 `InboundLookupContractTest`를 상속합니다. 재전송, 동시 요청, 변조, 실패한 뒤의 재처리, 로그를 확인합니다. 요청의 서명은 검증 구현을 호출하지 않고 업체의 규격대로 테스트에 따로 작성합니다. 같은 코드로 만들면 규격을 잘못 이해해도 통과합니다. 샘플: 데모의 `PartnerVisitInboundTest`.

## 비밀 값 등록하기

| 이름 | 값 |
| --- | --- |
| `kasl.inbound.callers.<이름>.secret` | 업체와 함께 사용하는 비밀 값. 공백 없는 영문·숫자·기호 32자 이상. 운영 환경에 없으면 앱이 시작하지 않고, 개발 환경에 없으면 그 주소가 503으로 답합니다 |
| `kasl.inbound.callers.<이름>.previous-secret` | 교체하는 동안 함께 허용할 이전 값 |

| 서버 구성 | 방법 |
| --- | --- |
| 권장 인프라(`kaslInfra=recommended`) | `deploy/site.conf`의 `INBOUND_CALLERS`에 비밀 값이 있는 호출자의 이름을, 교체하는 동안에는 `INBOUND_CALLERS_ROTATING`에도 지정합니다. 값은 운영자가 `./kasl ops push secrets`로 저장합니다. 순서는 운영자 설명서 "비밀 값 넣기와 변경하기"에 있습니다 |
| 자체 구성(`kaslInfra=none`) | 비밀 값 폴더(`kasl.secrets.dir`)나 연동한 비밀 저장소에서 위의 이름으로 제공합니다 |

## 운영할 때 확인할 것

- **IP 접근 제어**가 이 주소에도 적용됩니다. 국내 IP만 허용한 사이트에서 업체가 국외 서버로 보내면 허용 목록에 업체의 IP를 추가합니다.
- **CDN의 봇 차단과 챌린지**에서 `/api/inbound/`를 제외합니다. 업체의 서버는 챌린지를 통과할 수 없습니다([앞단의 요구 사항](../environment/roles/edge.md)).
- **점검 중에는 503**입니다. 점검이 업체가 다시 보내는 기간보다 길면 끝난 뒤에 업체에서 조회해 반영합니다.
- **백업에서 복원한 뒤**에는 백업 시각 이후에 처리한 이벤트의 기록이 없습니다. 그 기간의 상태를 업체에서 조회해 맞춥니다.
- **통지는 누락될 수 있습니다.** 결제처럼 누락되면 안 되는 일은 통지만 기다리지 않고 예약 작업으로 업체의 조회 API와 대조합니다.
