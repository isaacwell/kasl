package dev.isaacwell.kasl.moderation;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 신고 모듈의 설정 파일 값({@code kasl.report.*}). 관리자가 화면에서 변경하는 값은 사이트 설정에 있다.
 *
 * @param locationHosts
 *            신고된 글이 다른 도메인에 있을 때 그 전체 주소로 허용하는 호스트 이름({@code shop.example.com}). 주소나 포트는 적지 않는다. 비어 있으면
 *            {@link ReportTarget#publicAddress}의 주소를 기록하지 않는다. {@link ReportLocationHosts} 빈이 있으면 그것을 사용한다
 * @param objection
 *            조치에 대한 게시자의 의견 제출
 */
@ModuleApi
@ConfigurationProperties("kasl.report")
public record ReportProperties(@DefaultValue List<String> locationHosts, @DefaultValue Objection objection) {

    /**
     * 조치에 대한 게시자의 의견 제출.
     *
     * @param pagePath
     *            의견 제출 화면의 경로({@code /report-objection}, 언어 접두어 없이). 프론트의 라우트({@code moderation({ objectionPath })})와
     *            같은 값이다. 설정한 사이트에서만 관리자가 의견 제출 화면을 사용하도록 선택할 수 있다. 없으면 {@code null}이고 게시자에게 문의처를 안내한다
     */
    public record Objection(@Nullable String pagePath) {

        private static final Pattern PATH = Pattern.compile("(/[a-z0-9]+(-[a-z0-9]+)*)+");

        /**
         * 경로의 형식을 검사한다.
         */
        public Objection {
            pagePath = pagePath == null || pagePath.isBlank() ? null : pagePath.strip();
            if (pagePath != null && !PATH.matcher(pagePath)
                    .matches()) {
                throw new IllegalArgumentException(
                        "kasl.report.objection.page-path는 /로 시작하는 소문자·숫자·붙임표의 경로로 설정해 주세요(예: /report-objection): "
                                + pagePath);
            }
        }
    }
}
