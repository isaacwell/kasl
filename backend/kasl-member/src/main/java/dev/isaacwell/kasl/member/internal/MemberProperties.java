package dev.isaacwell.kasl.member.internal;

import java.util.EnumSet;
import java.util.Collections;
import jakarta.validation.constraints.NotEmpty;
import dev.isaacwell.kasl.files.DocumentType;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Duration;
import java.time.Period;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/**
 * 회원 모듈의 설정({@code kasl.member.*}). 로그인 잠금, 세션, 비밀번호 길이는 KASL 보안 기준({@code SecurityBaseline})보다 느슨하면 앱이 시작하지 않는다. 승인 대기
 * 신청의 보관과 장기 미이용 파기는 권장 값이라 느슨해도 시작 로그와 점검 알림으로 경고만 한다.
 *
 * @param signupMode
 *            가입 방식. {@code open}(이메일 확인 뒤 바로 가입), {@code approval}(이메일 확인 뒤 관리자 승인), {@code invite}(관리자의 초대 메일로만),
 *            {@code closed}(가입을 받지 않음)
 * @param under14
 *            만 14세 미만의 가입. {@code block}(받지 않음), {@code guardian-consent}(법정대리인의 동의를 받아 가입. 본인인증 업체 연동이 있어야 한다)
 * @param sessionIdleTimeout
 *            회원 세션의 비활동 만료. 60분보다 길 수 없다(KASL 보안 기준)
 * @param loginFailureLimit
 *            회원 계정을 잠그기까지의 연속 로그인 실패 횟수. 5보다 클 수 없다(KASL 보안 기준)
 * @param loginLockDuration
 *            회원 계정을 잠근 뒤 다시 시도할 수 있을 때까지의 시간. 30분보다 짧을 수 없다(KASL 보안 기준)
 * @param passwordMinLength
 *            비밀번호의 최소 글자 수. 15보다 작을 수 없고(KASL 보안 기준, NIST·OWASP) 128보다 클 수 없다
 * @param passwordPepper
 *            비밀번호 페퍼. 비밀 값 보관소에서 온다. 운영 환경에서는 꼭 있어야 하고 32자 이상이다
 * @param previousPeppers
 *            예전 페퍼({@code kasl.member.previous-peppers.<라벨>}). 라벨은 구분용 이름일 뿐이고 뜻이 없다(예: 변경한 날짜). 예전 페퍼로 저장된 해시와 IP 기록을
 *            확인하는 데만 쓴다
 * @param abandonedPepperIds
 *            남은 회원이 있어도 더 두지 않기로 한 예전 페퍼의 지문(16진수 8자). 그 페퍼로 저장된 해시가 남아 있어도 앱이 시작하고, 그 회원은 비밀번호를 재설정해야 로그인한다
 * @param approvalRetention
 *            처리하지 않은 승인 신청을 파기하기까지의 기간. 권장 값(30일)보다 길면 경고한다
 * @param dormant
 *            장기 미이용 파기
 * @param upload
 *            회원 업로드
 * @param writing
 *            회원이 편집기로 쓰는 글
 * @param identity
 *            본인인증 결과의 보관
 * @param sessionMaxLifetime
 *            회원 세션의 최대 유지 시간. 세션을 연 때부터 재고 활동과 관계없이 끝난다. 기본 24시간이고 비활동 만료보다 짧거나 24시간보다 길 수 없다(제품의 기준이라 법정 값이 아니다)
 * @param keepLogin
 *            로그인 유지
 * @param guardianRequiredDeadline
 *            관리자가 "만 14세 미만 확인됨"으로 표시한 계정이 보호자 동의를 받아야 하는 기한. 기본이자 상한이 5일이고 줄이기만 할 수 있다. 지나면 계정과 정보를 파기한다
 */
@ConfigurationProperties("kasl.member")
@Validated
public record MemberProperties(@DefaultValue("open") @NotNull SignupMode signupMode,
        @DefaultValue("block") @NotNull Under14Policy under14,
        @DefaultValue("60m") @NotNull Duration sessionIdleTimeout,
        @DefaultValue("5") @Min(1) int loginFailureLimit, @DefaultValue("30m") @NotNull Duration loginLockDuration,
        @DefaultValue("15") @Max(128) int passwordMinLength, @Nullable String passwordPepper,
        @DefaultValue Map<String, String> previousPeppers,
        @DefaultValue List<@Pattern(regexp = "[0-9a-f]{8}") String> abandonedPepperIds,
        @DefaultValue("30d") @NotNull Period approvalRetention, @DefaultValue @Valid Dormant dormant,
        @DefaultValue @Valid Upload upload, @DefaultValue @Valid Writing writing,
        @DefaultValue @Valid Identity identity,
        @DefaultValue("24h") @NotNull Duration sessionMaxLifetime, @DefaultValue @Valid KeepLogin keepLogin,
        @DefaultValue("5d") @NotNull Duration guardianRequiredDeadline) {

    /**
     * 처리하지 않은 가입 승인 신청을 파기하기까지의 기간의 권장 값. R-PIPA 제15조 ① 4호 해설(계약이 맺어지지 않으면 파기)에 일수는 없다. 더 길게 두어도 경고만 한다.
     */
    public static final Period APPROVAL_RETENTION_RECOMMENDED = Period.ofDays(30);

    /**
     * 장기 미이용 회원을 파기하기까지의 기간의 권장 값. 2023년 개정으로 휴면 처리는 의무가 아니고 최소 보관 원칙(R-PIPA 제3조, 제21조)을 돕는 기능이다. 더 길게 두어도 경고만 한다.
     */
    public static final Period DORMANT_PERIOD_RECOMMENDED = Period.ofYears(1);

    /**
     * 장기 미이용 파기 전에 미리 알리는 기간의 권장 값. 법령에 일수는 없다. 더 짧게 두어도 경고만 하고, 0보다 커야 하는 것만 강제한다.
     */
    public static final Period DORMANT_NOTICE_RECOMMENDED = Period.ofDays(30);

    /**
     * "만 14세 미만 확인됨"으로 표시한 계정이 보호자 동의를 받아야 하는 기한의 상한: 5일. 나이를 속이고 가입한 계정의 처리 기한은 법에 따로 없지만, 동의 없이 모인 아동의 정보이므로 표준 개인정보
     * 보호지침 제13조 ②의 5일(동의를 기다리는 법정대리인 정보)에 맞춘다 ({@link ComplianceDefaults#CHILD_GUARDIAN_UNCONFIRMED_DEADLINE_MAX}).
     * 사이트는 설정으로 줄일 수만 있다(늘리면 앱이 시작하지 않는다).
     */
    public static final Duration GUARDIAN_REQUIRED_DEADLINE_MAX = ComplianceDefaults.CHILD_GUARDIAN_UNCONFIRMED_DEADLINE_MAX;

    /** 최대 유지 시간의 상한. */
    public static final Duration SESSION_MAX_LIFETIME_LIMIT = Duration.ofHours(24);

    /** 로그인 유지 기간의 상한. */
    public static final Duration KEEP_LOGIN_VALIDITY_LIMIT = Duration.ofDays(30);

    /** 로그인 유지 기간의 하한: 최대 유지 시간보다 짧으면 쓸 까닭이 없다. */
    public static final Duration KEEP_LOGIN_VALIDITY_MIN = Duration.ofDays(1);

    /**
     * 로그인 유지. 회원이 로그인할 때 고른다(기본 꺼짐). 쓸 때마다 토큰이 바뀌고 쓸 때마다 보통의 세션을 새로 연다.
     *
     * @param enabled
     *            사이트가 로그인 유지 기능을 제공할지. 기본 켬. 끄면 로그인 요청의 {@code keepLogin}을 무시하고, 남은 로그인 유지 쿠키로 세션을 열지 않고 쿠키를 지우며, 기기 목록
     *            API는 404다. 남은 행은 정리 작업이 지운다
     * @param validity
     *            로그인 유지의 기간. 켠 때부터 재고 쓸 때 늘리지 않는다. 기본 30일, 1일에서 30일 사이(제품의 기준이라 법정 값이 아니다)
     */
    public record KeepLogin(@DefaultValue("true") boolean enabled, @DefaultValue("30d") @NotNull Duration validity) {
    }

    /**
     * 장기 미이용 파기.
     *
     * @param enabled
     *            장기 미이용 회원의 정보를 자동으로 파기할지. 사이트별로 끌 수 있다
     * @param period
     *            마지막 로그인 뒤 파기하기까지의 기간. 권장 값(1년)보다 길면 경고한다
     * @param notice
     *            파기 전에 미리 알리는 기간. 0보다 커야 하고, 권장 값(30일)보다 짧으면 경고한다
     */
    public record Dormant(@DefaultValue("true") boolean enabled, @DefaultValue("1y") @NotNull Period period,
            @DefaultValue("30d") @NotNull Period notice) {
    }

    /**
     * 회원 업로드. 켜면 media 도메인이 본 사이트와 다른 등록 도메인이어야 앱이 시작한다.
     *
     * @param enabled
     *            회원이 파일을 올리는 기능이 사이트에 있는지. 기본은 없음
     * @param imageMaxSize
     *            회원이 올리는 이미지 하나의 최대 크기. {@code kasl.files.image-max-size}보다 클 수 없다(업로드를 켰을 때 시작 검사)
     * @param quota
     *            회원 한 명이 올릴 수 있는 총 용량
     * @param slots
     *            회원이 쓸 수 있는 이미지 슬롯(기본은 본문용 {@code content}). 관리자용 슬롯을 회원에게 열지 않게 따로 적는다
     * @param rate
     *            올리기 횟수 제한. 이미지와 문서를 합산한다
     * @param documents
     *            문서 올리기
     */
    public record Upload(@DefaultValue("false") boolean enabled, @DefaultValue("10MB") @NotNull DataSize imageMaxSize,
            @DefaultValue("500MB") @NotNull DataSize quota, @DefaultValue("content") @NotNull List<String> slots,
            @DefaultValue @Valid UploadRate rate, @DefaultValue @Valid UploadDocuments documents) {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public Upload {
            slots = List.copyOf(slots);
        }
    }

    /**
     * 회원의 문서 올리기. 이미지 올리기({@code kasl.member.upload.enabled})를 켠 사이트에서만 켤 수 있다.
     *
     * <p>
     * 올린 문서는 관리자의 첨부와 같은 악성프로그램 검사와 형식 판정을 거친다. <b>검사하지 않는 것도 있다</b>: HWP·HWPX 문서에 든 스크립트는 확인하지 않고, 문서의 내용에 개인정보가 있는지도
     * 확인하지 않는다. 옛 오피스 형식(doc, xls, ppt)은 매크로를 담을 수 있어 매크로가 확인되면 거부하지만 기본으로는 받지 않는다. ZIP은 풀어 본 내용을 확인할 수 없어 사이트 전체에서
     * 허용했어도 회원에게는 받지 않는다.
     *
     * @param enabled
     *            회원이 문서를 올리는 기능이 사이트에 있는지. 기본은 없음
     * @param maxSize
     *            문서 하나의 최대 크기. {@code kasl.files.document-max-size}보다 클 수 없다(켰을 때 시작 검사)
     * @param types
     *            받는 형식
     */
    public record UploadDocuments(@DefaultValue("false") boolean enabled,
            @DefaultValue("10MB") @NotNull DataSize maxSize,
            @DefaultValue({
                    "pdf", "hwpx", "docx", "xlsx", "pptx", "txt"}) @NotEmpty Set<DocumentType> types) {

        /**
         * 늘 같은 순서로 안내하게 정렬해 복사한다.
         */
        public UploadDocuments {
            types = types.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(types));
        }
    }

    /**
     * 회원 이미지 올리기의 횟수 제한. 법에서 온 값이 아니라 imaging(사이트 전체가 한 번에 한 장)을 한 회원이 차지하지 못하게 하는 운영 기본값이다. 검사·변환에서 거부된 올리기도 센다(용량에
     * 잡히지 않는 실패를 되풀이하지 못하게). 이와 따로 회원 한 명이 동시에 처리할 수 있는 올리기는 1건이다.
     *
     * @param memberPerMinute
     *            회원 한 명이 1분에 이미지를 올리는 횟수의 상한. 거부된 올리기도 센다
     * @param memberPerDay
     *            회원 한 명이 하루에 이미지를 올리는 횟수의 상한. 거부된 올리기도 센다
     * @param ipPerMinute
     *            방문자 IP(IPv6는 /64) 하나에서 1분에 이미지를 올리는 횟수의 상한. 여러 계정으로 나눠 올리는 것을 막는다. 회사 사무실처럼 여러 회원이 한 주소를 쓰는 경우를 생각해 회원
     *            한도보다 넉넉하다
     * @param ipPerDay
     *            방문자 IP(IPv6는 /64) 하나에서 하루에 이미지를 올리는 횟수의 상한
     */
    public record UploadRate(@DefaultValue("10") @Min(1) int memberPerMinute,
            @DefaultValue("200") @Min(1) int memberPerDay, @DefaultValue("30") @Min(1) int ipPerMinute,
            @DefaultValue("1000") @Min(1) int ipPerDay) {
    }

    /**
     * 회원이 편집기로 쓰는 글({@code MemberBodies}로 저장하는 모든 기능).
     *
     * @param memberPerTenMinutes
     *            회원 한 명이 10분에 글을 쓰고 고치는 횟수의 상한. 거부된 저장도 센다. 법에서 온 값이 아니라 계정 하나로 글을 끝없이 쌓지 못하게 하는 운영 기본값이다
     */
    public record Writing(@DefaultValue("20") @Min(1) int memberPerTenMinutes) {
    }

    /**
     * 본인인증 결과에서 보관할 수 있는 항목.
     */
    public enum IdentityItem {

        /** 중복 가입 방지: DI의 HMAC 값. */
        DI,

        /** 성인 여부: "성인 확인됨"과 확인한 날짜. */
        ADULT,

        /** 실명 확인: 성명. */
        NAME,

        /** 다른 서비스와의 연계: CI. 지원하지 않는다: 이 값을 고르면 앱이 시작하지 않는다. */
        CI
    }

    /**
     * 본인인증 결과의 보관. 업체 연동({@code IdentityVerifier} 빈)을 등록한 사이트에서만 쓰인다.
     *
     * @param store
     *            보관할 항목. 사이트가 실제로 필요한 것만 고른다. 기본은 DI의 HMAC 값뿐이다
     * @param diHmacKey
     *            DI의 HMAC 키. 비밀 값 보관소에서 온다. 업체 연동을 등록한 운영 환경에서는 꼭 있어야 하고 32자 이상이다
     */
    public record Identity(@DefaultValue("DI") @NotNull Set<IdentityItem> store, @Nullable String diHmacKey) {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public Identity {
            store = Set.copyOf(store);
        }

        /**
         * 키가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "Identity[store=" + store + ", diHmacKey=" + (diHmacKey == null ? "없음" : "****") + "]";
        }
    }

    /**
     * 페퍼가 로그에 찍히지 않게 가린다. 라벨과 지문은 비밀이 아니다.
     */
    @Override
    public String toString() {
        return "MemberProperties[signupMode=" + signupMode + ", under14=" + under14 + ", passwordPepper="
                + (passwordPepper == null ? "없음" : "****") + ", previousPeppers=" + previousPeppers.keySet()
                + ", abandonedPepperIds="
                + abandonedPepperIds + "]";
    }
}
