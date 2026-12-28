package dev.isaacwell.kasl.files;

import java.util.List;

/**
 * 앞단(Cloudflare)의 캐시를 지운다.
 *
 * <p>
 * media 응답은 엣지에 1년 동안 캐시되므로, 파일을 지우거나 공개에서 비공개로 바꾸면 그 주소를 바로 지워야 한다. 기능 코드는 이 인터페이스를 직접 부르지 않는다. 파일 영역이 커밋 뒤에 부르고 실패하면
 * 1분마다(하루 뒤에는 1시간마다) 다시 한다({@code file_purge_job}). 테스트는 {@code kasl-test}의 기록형 구현으로 무엇을 지웠는지 본다.
 */
public interface CachePurger {

    /**
     * 주소들을 캐시에서 지운다. 한 번에 보낼 수 있는 수의 제한은 구현이 나눠 보내 맞춘다.
     *
     * @param urls
     *            지울 주소(쿼리 없는 media 주소 전체)
     * @throws CachePurgeException
     *             지우지 못했을 때. 부른 쪽이 다시 시도한다
     */
    void purge(List<String> urls);

    /**
     * 캐시 전체를 지운다. 백업을 복원하고 기록을 다시 적용한 뒤에 쓴다.
     *
     * @throws CachePurgeException
     *             지우지 못했을 때
     */
    void purgeAll();

    /**
     * 캐시를 지우지 못했다.
     */
    class CachePurgeException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        /**
         * @param message
         *            개발자용 설명. 토큰이나 응답 본문을 넣지 않는다
         * @param cause
         *            원인
         */
        public CachePurgeException(String message, Throwable cause) {
            super(message, cause);
        }

        /**
         * @param message
         *            개발자용 설명
         */
        public CachePurgeException(String message) {
            super(message);
        }
    }
}
