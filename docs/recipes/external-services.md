# 외부 서비스 연동하기

사이트 기능이 외부 업체의 API(문자 발송, 결제, 본인인증, 소셜 로그인 등)를 호출할 때 KASL에 알릴 것입니다. 두 가지를 빈으로 등록합니다.

| 빈 | 알리는 것 | 등록하지 않으면 |
| --- | --- | --- |
| `OutboundTargetProvider`(`dev.isaacwell.kasl.outbound`) | 앱이 연결하는 외부 주소 | 서버에서 그 주소로 나가는 연결이 막혀 있어도 이용자가 기능을 처음 사용할 때에야 드러납니다 |
| `RequiredSecretProvider`(`dev.isaacwell.kasl.security`) | 운영 환경에서 꼭 있어야 하는 비밀 값(API 키 등) | 값이 누락된 채 앱이 시작하고, 이용자가 기능을 처음 사용할 때에야 실패합니다 |

메일 서버, Cloudflare 캐시 비우기, AI 공급자는 KASL이 스스로 등록하므로 다시 등록하지 않습니다. AI 공급자를 호출하는 일은 이 문서가 아니라 `AiGateway`로만 합니다([modules.md](modules.md) "AI").

## 예제

문자 발송 업체를 호출하는 기능입니다. 설정 이름은 `kasl.` 아래가 아니라 사이트의 접두어에 둡니다(`kasl.` 아래에 KASL이 모르는 이름이 있으면 앱이 시작하지 않습니다).

```java
/**
 * 문자 발송 설정.
 *
 * @param enabled 문자 발송을 켰는지
 * @param baseUrl 업체 API의 주소
 * @param apiKey 업체가 준 키. 비밀 값이라 application.yaml에 적지 않는다. 개발 환경에는 없을 수 있다
 */
@ConfigurationProperties("site.sms")
public record SmsProperties(@DefaultValue("false") boolean enabled,
        @DefaultValue("https://api.sms.example") URI baseUrl, @Nullable String apiKey) {
}
```

```java
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SmsProperties.class)
public class SmsFeature {

    @Bean
    OutboundTargetProvider smsOutboundTargets(SmsProperties properties) {
        return () -> properties.enabled()
                ? List.of(OutboundTarget.of("site.sms.outbound", properties.baseUrl()))
                : List.of();
    }

    @Bean
    RequiredSecretProvider smsRequiredSecrets(SmsProperties properties) {
        return () -> properties.enabled()
                ? List.of(new RequiredSecret("site.sms.api-key", "문자 발송 업체의 API 키"))
                : List.of();
    }
}
```

```properties
# messages/site/sms.properties
site.sms.outbound=문자 발송 업체
```

- 기능을 비활성화한 사이트에서는 둘 다 빈 목록을 돌려줍니다. 사용하지 않는 주소에 연결하거나 사용하지 않는 키를 요구하지 않습니다.
- 주소는 실제로 호출하는 설정 값에서 읽습니다. 글자로 다시 작성하면 설정을 변경했을 때 다른 주소를 확인하게 됩니다.

## 외부 주소 (`OutboundTargetProvider`)

- **동작**: 운영 환경의 앱이 시작을 마치면 등록한 주소마다 TCP 연결만 한 번 해 봅니다(요청은 보내지 않습니다, 제한 시간 5초). 앱의 시작은 차단하지 않습니다. 개발 환경과 테스트에서는 연결하지 않습니다.
- **연결을 허용하는 설정은 따로 합니다.** 이 빈은 확인만 하고 허용 목록에 추가하지 않습니다. 권장 인프라(`kaslInfra=recommended`)는 허용한 이름으로만 나갈 수 있으므로 `deploy/site.conf`의 `OUTBOUND_EXTRA`에 호스트 이름을 작성합니다(443 포트만, 예: `OUTBOUND_EXTRA=api.sms.example`). 자체 서버는 방화벽을 관리하는 담당자에게 요청합니다([운영 환경 조건](../environment/README.md)).
- **이름의 문구**: 첫 인자는 메시지 키입니다. 관리자가 알림에서 읽는 말이므로 업체가 하는 일로 작성합니다(예: "문자 발송 업체").
- **개인정보**: 주소에 이용자의 값이나 키를 포함하지 않습니다. 호스트와 포트만 알림과 로그에 남습니다.

틀렸을 때 드러나는 모습:

| 틀린 것 | 드러나는 곳 |
| --- | --- |
| 허용 목록이나 방화벽에 주소가 없음 | 최고관리자의 점검 알림 "외부 연결"에 업체 이름, 주소, 이유가 표시되고 앱 로그에 WARN "바깥 목적지에 연결할 수 없습니다"가 남습니다. 앱이 5분마다 다시 확인하고, 연결되면 알림이 사라집니다. 허용 목록을 변경했으면 앱을 다시 시작합니다 |
| 주소에 `https://`나 호스트가 없음 | 앱이 시작하지 않고 잘못된 주소를 알립니다. 개발 환경과 테스트에서도 같습니다. 기능을 비활성화한 사이트(빈 목록)에서는 드러나지 않으므로, 활성화했을 때를 아래 테스트로 확인합니다 |
| 문구 파일에 이름의 메시지 키가 없음 | 앱이 시작하지 않고 주소와 메시지 키를 알립니다. 위와 같이 기능을 활성화했을 때만 드러납니다 |
| 빈을 등록하지 않음 | KASL이 알 수 없습니다. 기능을 사용할 때 `UnknownHostException`이나 연결 시간 초과가 납니다 |

## 비밀 값 (`RequiredSecretProvider`)

- **동작**: 운영 환경(`kasl.environment=production`)에서 등록한 이름의 설정 값이 하나라도 없거나 비어 있으면 앱이 시작하지 않습니다. 오류에는 설정 이름과 둘째 인자의 설명만 표시되고 값은 표시되지 않습니다. 개발 환경과 테스트에서는 확인하지 않습니다.
- **이름**: 첫 인자는 앱이 실제로 읽는 설정 이름과 같은 글자입니다. 소문자, 숫자, 점, 붙임표만 사용합니다. 비밀 값 폴더의 파일 이름도 이것입니다(예: `/run/kasl/secrets/site.sms.api-key`).
- **사용할 수 없는 이름(권장 인프라)**: `kasl.`, `spring.`, `server.`, `management.`, `logging.`, `springdoc.`, `db.`, `backup.`, `audit.`, `tunnel.`로 시작하는 이름과 점이 없는 이름은 `SITE_SECRETS`가 받지 않습니다. 라이브러리가 `spring.` 아래의 값을 요구하면 사이트의 이름으로 값을 받고 `application.yaml`에서 `${site.mq.password}`처럼 가리킵니다.
- **두지 않는 곳**: 값을 저장소, `application.yaml`, 로그, 예외 메시지, 감사 기록, 화면에 두지 않습니다. 둘째 인자의 설명에도 값을 작성하지 않습니다.
- **있는지만 확인합니다.** 길이나 형식, 업체가 받아 주는 키인지는 확인하지 않습니다. 형식이 정해진 값이면 설정 record에서 따로 검사합니다.

운영 방식마다 값을 등록하는 방법이 다릅니다.

| 운영 방식 | 값을 등록하는 방법 |
| --- | --- |
| 자체 서버(`kaslInfra=none`) | 비밀 값 폴더에 설정 이름과 같은 이름의 파일로 둡니다. 자체 비밀 저장소에서 줄 수도 있습니다([운영 환경 조건](../environment/README.md) "비밀 값") |
| 권장 인프라(`kaslInfra=recommended`) | `deploy/site.conf`의 `SITE_SECRETS`에 이름을 작성합니다(여러 개면 공백으로 나눔, 예: `SITE_SECRETS=site.sms.api-key`). 값은 작성하지 않습니다. 작성한 이름만 앱 컨테이너에 연결됩니다. 값은 운영자가 `./kasl ops push secrets`로 서버에 등록합니다(운영자 설명서 [비밀 값 넣기와 변경하기의 "사이트 기능의 비밀 값 추가하기"](../manual/operator/03-secrets.md#사이트-기능의-비밀-값-추가하기)). 서버의 `app.env`는 비밀이 아닌 값을 두는 파일이라 대신 사용하지 않습니다 |

틀렸을 때 드러나는 모습:

| 틀린 것 | 드러나는 곳 |
| --- | --- |
| 운영 서버에 값을 등록하지 않음, 이름을 다르게 적음 | 앱이 "운영 환경에 꼭 있어야 하는 비밀 값이 없습니다"와 설정 이름을 알리고 시작하지 않습니다. 배포가 실패하고 이용자에게는 닿지 않습니다 |
| (권장 인프라) `SITE_SECRETS`에 이름을 작성하지 않음 | 서버에서 `kasl-secret set`이 목록에 없는 이름이라고 알립니다. 값을 저장해도 앱에 연결되지 않아 위와 같이 앱이 시작하지 않습니다 |
| 기능을 비활성화했는데도 값을 요구함 | 그 기능을 사용하지 않는 사이트의 앱이 시작하지 않습니다. 비활성화한 상태에서 빈 목록인지 테스트합니다 |
| 빈을 등록하지 않음 | KASL이 알 수 없습니다. 이용자가 기능을 처음 사용할 때 업체가 인증 오류로 거절합니다 |

## 소셜 로그인 제공자 연결하기

회원 모듈을 활성화한 사이트에서 소셜 로그인을 받으려면 제공자마다 `SocialLoginProvider`(`dev.isaacwell.kasl.member`)를 구현해 빈으로 등록합니다. KASL에는 제공자의 구현이 없습니다. 일회용 값(`state`)의 대조, 계정 연결, 로그인 세션, 버튼과 화면은 회원 모듈이 담당합니다.

| 메소드 | 하는 일 |
| --- | --- |
| `key()` | 제공자의 이름. 주소와 회원의 연결 기록에 들어가므로 정한 뒤에는 변경하지 않습니다 |
| `authorizationUri(state, redirectUri)` | 방문자를 보낼 제공자의 인가 주소. 받은 두 값을 그대로 싣습니다 |
| `exchange(code, redirectUri)` | 인가 코드를 제공자의 토큰 API로 보내 사용자 식별자(`SocialIdentity`)를 얻습니다. 제공자가 거절하면 빈 값입니다 |

- 제공자의 개발자 화면에는 돌아올 주소로 `https://<사이트 주소>/member/social/callback/<key()>`를 등록합니다.
- 제공자에게는 **식별자만** 요청합니다. 이메일이나 이름의 동의 항목을 추가하지 않습니다.
- 토큰 API의 주소는 `OutboundTargetProvider`, 클라이언트 비밀 값은 `RequiredSecretProvider`로 알립니다.
- 버튼에 표시될 제공자의 이름은 `member({ socialLabels: { kakao: '카카오' } })`로 지정합니다. 지정하지 않으면 `key()`가 그대로 표시됩니다.
- 소셜 계정만으로는 가입되지 않습니다. 회원이 내 정보에서 먼저 연결해야 그 계정으로 로그인됩니다.

테스트에서는 제공자를 호출하지 않는 구현을 사용합니다. 샘플은 `examples/demo-site/backend/src/test/java/org/example/demo/sociallogin/`의 `FakeSocialLoginProvider`이고, 같은 폴더의 `SocialLoginTest`가 제공자 목록, 연결, 로그인을 확인합니다. **이 구현은 테스트 소스에만 둡니다.** 인가 코드만 알면 누구로든 로그인되므로, 설정으로 활성화하거나 비활성화하는 방식으로 운영 코드에 두지 않습니다. 테스트 클래스에 `@Import`로 추가하면 배포하는 앱에는 들어가지 않습니다.

## 개인정보를 외부 업체에 넘길 때

- 업체에 넘기는 항목은 그 일에 꼭 필요한 것만으로 줄입니다. 문자 발송이면 전화번호와 문자 내용입니다.
- 업체가 사이트의 일을 대신하면 처리 위탁(「개인정보 보호법」 제26조), 업체가 자기 목적으로 사용하면 제3자 제공(제17조), 업체의 서버가 국외에 있으면 국외 이전(제28조의8)입니다. 어느 업체에 무엇을 넘기고 어디에 저장되는지를 관리자에게 알려 주어, 관리자가 개인정보 처리방침에 기재하고 필요한 동의를 받게 합니다.
- 연동한 사실은 `PolicyFactProvider`로 내놓습니다([README.md](README.md) "기능 코드의 공통 규칙"). 업체를 추가하거나 변경하면 처리방침 화면에 "갱신 필요"가 뜹니다.
- 요청과 응답의 본문을 로그에 남기지 않습니다. 개인정보와 토큰이 포함되어 있습니다.

## 테스트

테스트는 실제 업체를 호출하지 않습니다. 활성화한 상태와 비활성화한 상태의 두 빈을 스프링 없이 확인합니다.

```java
class SmsFeatureTest {

    private final SmsFeature feature = new SmsFeature();

    @Test
    @DisplayName("문자 발송을 켜면 업체 주소와 API 키를 알린다")
    void providers_enabled_declareTargetAndSecret() {
        // Given
        SmsProperties properties = new SmsProperties(true, URI.create("https://api.sms.example"), null);

        // When, Then
        assertThat(feature.smsOutboundTargets(properties).outboundTargets()).extracting(OutboundTarget::address)
                .containsExactly("api.sms.example:443");
        assertThat(feature.smsRequiredSecrets(properties).requiredSecrets()).extracting(RequiredSecret::property)
                .containsExactly("site.sms.api-key");
    }

    @Test
    @DisplayName("문자 발송을 끄면 아무것도 알리지 않는다")
    void providers_disabled_declareNothing() {
        // Given
        SmsProperties properties = new SmsProperties(false, URI.create("https://api.sms.example"), null);

        // When, Then
        assertThat(feature.smsOutboundTargets(properties).outboundTargets()).isEmpty();
        assertThat(feature.smsRequiredSecrets(properties).requiredSecrets()).isEmpty();
    }
}
```
