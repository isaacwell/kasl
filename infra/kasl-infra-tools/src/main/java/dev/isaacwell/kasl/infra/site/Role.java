package dev.isaacwell.kasl.infra.site;

import java.util.List;

/**
 * 권장 인프라에서 자체 구성으로 바꿀 수 있는 역할. {@code deploy/site.conf}의 스위치 값은 {@code recommended}(기본) 또는 {@code external}이다. DB는 따로
 * {@code DB_MODE}·{@code DB_DUMP}로 고른다. {@code EDGE}만 값이 하나 더 있다: {@code direct}(앞단 장비 없이 권장 인프라의 앞단 프록시가 인터넷에서 바로
 * 받는다). 알림 문구는 서버의 {@code common.sh}({@code kasl_role_notices})와 같게 둔다.
 */
public enum Role {

    /** 외부 진입(Cloudflare + 터널). */
    EDGE("edge",
            "CDN·웹 방화벽 장비의 TLS·차단 규칙·캐시, 그 장비가 방문자 IP 헤더를 덮어쓰는지(이 서버는 EDGE_TRUSTED 밖의 출발지만 차단합니다), 캐시 퍼지, 서버 밖 상태 확인"),

    /** 앞단 프록시(Caddy). 외부 진입을 바꿀 때만 바꿀 수 있다. */
    PROXY("proxy", "자체 프록시의 점검 모드 분기와 장애 안내, 방문자 IP 헤더 덮어쓰기, 업로드 한도, 방문자 접속 로그의 3개월 삭제"),

    /** 업로드 검사·서버 백신(호스트 ClamAV). */
    MALWARE_SCAN("malware-scan",
            "업로드 검사기(자체 clamd 또는 사이트의 MalwareScanner 빈), 서버 백신과 서명 갱신, 결과 파일(malware-scan, signature-update)"),

    /** 백업·복원(restic + R2). */
    BACKUP("backup", "자체 백업의 보관 기간(최대 60일)·암호화·삭제할 수 없는 사본, DB와 파일의 시점, 복원 뒤 다시 적용"),

    /** 감사 반출(rclone → R2 잠금 버킷). */
    AUDIT_UPLOAD("audit-upload", "감사 기록의 삭제할 수 없는 3년 보관과 그 뒤 삭제, 다시 적용 기록의 보관 날수 뒤 삭제, 파일 이름·순서·덧붙는 파일의 규칙"),

    /** 국내 IP 목록(APNIC 주 1회). */
    KR_IP("kr-ip", "국내 IP 목록의 형식과 주 1회 갱신, 변화 폭 검사, 결과 파일(kr-ip-ranges)");

    /** 권장 인프라를 쓴다(기본). */
    public static final String RECOMMENDED = "recommended";

    /** 자체 구성으로 바꾼다. */
    public static final String EXTERNAL = "external";

    /** {@code EDGE}만: 앞단 장비 없이 권장 인프라의 앞단 프록시가 인터넷에서 바로 받는다. */
    public static final String DIRECT = "direct";

    /** 스위치 값. */
    public static final List<String> VALUES = List.of(RECOMMENDED, EXTERNAL);

    /** {@code EDGE}의 스위치 값. */
    public static final List<String> EDGE_VALUES = List.of(RECOMMENDED, EXTERNAL, DIRECT);

    /** {@code EDGE=direct}일 때 알리는 한 줄(서버의 {@code KASL_EDGE_DIRECT_NOTICE}와 같은 문구). */
    public static final String DIRECT_NOTICE = "EDGE=direct — CDN·웹 방화벽 보호 없음: 서비스 거부 공격 흡수·웹 방화벽·CDN 캐시가 없습니다."
            + " 리버스 프록시가 인터넷에서 바로 연결을 받고 인증서를 직접 발급받습니다(ACME)."
            + " 갖출 것과 확인하는 법은 KASL 문서 docs/environment/roles/edge.md의 \"CDN·웹 방화벽 없이\"를 보세요";

    private final String document;
    private final String notGuaranteed;

    Role(String document, String notGuaranteed) {
        this.document = document;
        this.notGuaranteed = notGuaranteed;
    }

    /** 이 역할의 스위치 값. */
    public List<String> allowed() {
        return this == EDGE ? EDGE_VALUES : VALUES;
    }

    /** {@code site.conf}의 이름. */
    public String key() {
        return name();
    }

    /** 역할 문서({@code docs/environment/roles/<이름>.md}). */
    public String document() {
        return "docs/environment/roles/" + document + ".md";
    }

    /** {@code external}일 때 알리는 한 줄: KASL이 보증하지 않는 것과 역할 문서. */
    public String notice() {
        String unverified = this == PROXY ? "(확인 전: 실제 서버에서 실행해 보지 않았습니다) " : "";
        return key() + "=external " + unverified + "— KASL이 보증하지 않는 것: " + notGuaranteed
                + ". 대신 갖출 의무와 확인하는 법은 KASL 문서 "
                + document() + "를 보세요";
    }
}
