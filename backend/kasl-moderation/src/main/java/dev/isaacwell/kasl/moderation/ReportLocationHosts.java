package dev.isaacwell.kasl.moderation;

/**
 * 신고된 글의 전체 주소({@link ReportTarget#publicAddress})로 허용하는 호스트. 고객마다 도메인이 달라 설정 파일({@code kasl.report.location-hosts})에
 * 모두 적을 수 없는 사이트가 빈으로 등록한다. 등록하면 설정의 목록은 사용하지 않는다.
 *
 * <p>
 * 이 주소는 신고 기록의 유통 위치와 게시자·신고인에게 보내는 메일에 남으므로, 사이트가 관리하는 도메인만 허용한다. 아무 호스트나 허용하면 기능의 결함이나 조작된 값으로 메일에 외부의 피싱 주소가 들어갈 수
 * 있다.
 */
@FunctionalInterface
public interface ReportLocationHosts {

    /**
     * 허용하는 호스트인지.
     *
     * @param host
     *            소문자의 퓨니코드로 바꾼 호스트 이름({@code xn--…}). 포트는 없다
     */
    boolean allowed(String host);
}
