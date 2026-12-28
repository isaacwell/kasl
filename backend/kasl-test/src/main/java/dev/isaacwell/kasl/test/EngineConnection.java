package dev.isaacwell.kasl.test;

import org.testcontainers.DockerClientFactory;

/**
 * 컨테이너 엔진 API에 POST(컨테이너 안 명령 만들기, 파일 넣기, 컨테이너 만들기)를 보내기 전에, 엔진이 이미 닫은 keep-alive 연결을 풀에서 걷어 낸다.
 *
 * <p>
 * Podman의 API 서비스({@code podman system service})는 10초쯤 쉰 keep-alive 연결을 닫는다(Docker Engine은 닫지 않는다). 그런데 Testcontainers가
 * 쓰는 docker-java의 HTTP 클라이언트({@code ApacheDockerHttpClientImpl})는 풀의 연결을 다시 쓰기 전에 살아 있는지 보지 않는다
 * ({@code ConnectionConfig.setValidateAfterInactivity(TimeValue.NEG_ONE_SECOND)}). 그래서 JDBC로만 일하다 엔진 API를 다시 부르면 첫 요청이
 * 닫힌 연결에 실린다. HTTP 클라이언트는 멱등 요청(GET)만 새 연결로 한 번 다시 보내므로 POST는 실패한다: 리눅스에서는 {@code IOException: 파이프가 깨어짐}(Broken pipe),
 * Windows(podman machine)에서는 {@code NoHttpResponseException: localhost:2375 failed to respond}다.
 *
 * <p>
 * 그래서 POST 앞에 {@code GET /_ping}을 보낸다. 연결이 닫혀 있으면 그 GET이 새 연결로 다시 가고, 풀은 마지막에 돌려받은 연결부터 다시 쓰므로(LIFO) 뒤따르는 POST가 그 새 연결을
 * 쓴다. docker-java의 연결 풀 설정은 Testcontainers가 바꿀 수 있게 내놓지 않는다.
 */
public final class EngineConnection {

    private EngineConnection() {
    }

    /** 엔진이 닫은 쉬던 연결이 풀에 남아 있으면 걷어 낸다. 엔진 API에 POST를 보내기 바로 앞에 부른다. */
    public static void dropClosedIdle() {
        DockerClientFactory.instance()
                .client()
                .pingCmd()
                .exec();
    }
}
