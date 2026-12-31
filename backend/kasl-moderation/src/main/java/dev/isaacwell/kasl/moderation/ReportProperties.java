package dev.isaacwell.kasl.moderation;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 신고 모듈의 설정 파일 값({@code kasl.report.*}). 관리자가 화면에서 변경하는 값은 사이트 설정에 있다.
 *
 * @param locationHosts
 *            신고된 글이 다른 도메인에 있을 때 그 전체 주소로 허용하는 호스트 이름({@code shop.example.com}). 주소나 포트는 적지 않는다. 비어 있으면
 *            {@link ReportTarget#publicAddress}의 주소를 기록하지 않는다. {@link ReportLocationHosts} 빈이 있으면 그것을 사용한다
 */
@ModuleApi
@ConfigurationProperties("kasl.report")
public record ReportProperties(@DefaultValue List<String> locationHosts) {
}
