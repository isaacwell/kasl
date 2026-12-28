package dev.isaacwell.kasl.release.internal;

import java.util.List;

/**
 * 오픈소스 고지의 구조. 빌드가 평문 고지 파일과 같은 원본에서 쓴 JSON(서버는 사이트 Gradle 플러그인, 화면은 Vite 플러그인)을 읽은 것이다. 관리자 화면이 표와 원문으로 그린다.
 *
 * @param components
 *            구성 요소
 * @param dataSources
 *            구성 요소 목록에 나오지 않는 데이터의 출처
 * @param texts
 *            라이선스·NOTICE 원문. 같은 글은 한 번만 있고 쓰는 구성 요소를 모은다
 */
public record ThirdPartyNotices(List<NoticeComponent> components, List<NoticeDataSource> dataSources,
        List<NoticeText> texts) {

    /**
     * 구성 요소 하나.
     *
     * @param name
     *            이름(Maven은 {@code group:name}, npm은 패키지 이름)
     * @param version
     *            버전. 모르면 빈 글자
     * @param license
     *            라이선스
     * @param texts
     *            이 구성 요소가 담은 원문의 id. 없으면 빈 목록
     */
    public record NoticeComponent(String name, String version, String license, List<String> texts) {
    }

    /**
     * 데이터 출처 하나.
     *
     * @param name
     *            이름
     * @param provider
     *            데이터를 담은 구성 요소 이름
     * @param description
     *            설명(출처 주소, 만든 날짜 등). 원문은 {@code texts}에 있다
     * @param texts
     *            원문의 id
     */
    public record NoticeDataSource(String name, String provider, String description, List<String> texts) {
    }

    /**
     * 원문 하나.
     *
     * @param id
     *            id(본문의 해시 앞부분)
     * @param kind
     *            라이선스 종류(SPDX 식별자, {@code NOTICE}, 모르면 {@code other})
     * @param text
     *            본문
     * @param owners
     *            이 글을 담은 구성 요소(이름과 버전)나 데이터 출처 이름
     */
    public record NoticeText(String id, String kind, String text, List<String> owners) {
    }
}
