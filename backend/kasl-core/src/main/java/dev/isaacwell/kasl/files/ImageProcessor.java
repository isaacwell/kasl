package dev.isaacwell.kasl.files;

import java.nio.file.Path;

/**
 * 이미지를 디코딩해 다시 인코딩하는 처리기 ({@code docs/environment/roles/imaging.md}). 기본 구현은 격리된 이미지 처리기(권장 인프라의 imgproxy 컨테이너)를 부른다.
 * 사이트가 이 타입의 빈을 두면 그것으로 바꾼다({@code docs/environment/README.md}). 운영 환경에서는 {@link #testOnly()}가 참인 구현으로 앱이 시작하지 않는다.
 *
 * <p>
 * 앱은 픽셀을 디코딩하지 않으므로 보관본 만들기, 크기별 사본, 공유 이미지({@code og}) 사본, 사본 다시 만들기가 모두 이 인터페이스를 거친다. 구현이 지켜야 할 약속:
 *
 * <ul>
 * <li><b>디코딩은 앱 밖의 격리된 곳에서</b> 한다. 디코더의 취약점이 앱 프로세스·데이터에 닿지 않게, 인터넷에 나갈 수 없고(SSRF) 원본은 앱이 내준 것만 받는 곳이어야 한다.
 * <li><b>한 번에 한 건</b>만 처리한다. 큰 원본 두 건이 겹치면 처리기가 메모리 초과로 죽는다.
 * <li><b>화소 한도</b>: 부른 쪽이 형식별 원본 화소 한도({@code kasl.imaging.limits})를 넘는 원본을 미리 거부하지만, 처리기 쪽에도 같은 값 이상의 한도를 둬 그보다 큰 원본을
 * 디코딩하지 않는다(메모리 상한에 맞춘다).
 * <li><b>시간 제한</b>을 스스로 건다: 호출 한 번이 접속부터 결과를 다 받을 때까지 정해진 시간({@code kasl.imaging.timeout}) 안에 끝나지 않으면 끊고 실패로 끝낸다.
 * <li>실패한 처리를 <b>스스로 다시 시도하지 않는다</b>. 처리기를 죽인 원본을 다시 보내면 또 죽는다.
 * <li><b>결과의 형식과 크기를 확인한 뒤에</b> 돌려준다. 메타데이터(EXIF 등)를 지우고 방향을 바로잡은 결과여야 한다.
 * <li>처리하지 못하면 {@link ImageProcessingException}(이유: 처리할 수 없는 이미지, 실패, 바쁨, 쓸 수 없음)을 던진다. 결과 파일을 반쯤 쓴 채 성공으로 돌려주지 않는다.
 * </ul>
 *
 * <p>
 * 테스트는 {@code kasl-test}의 테스트용 처리기를 쓴다(디코딩 없이 원본을 그대로 결과로 삼는다).
 */
public interface ImageProcessor {

    /**
     * 처리기를 쓸 수 있는지(설정이 있는지). 쓸 수 없으면 이미지 올리기를 받지 않고 {@code og} 사본도 만들지 않는다.
     */
    boolean available();

    /**
     * 원본에 변환을 적용한 결과를 파일에 쓴다.
     *
     * @param source
     *            원본. 호출하는 쪽이 매직 바이트와 화소 한도를 이미 확인한 JPEG·PNG여야 한다
     * @param transform
     *            변환
     * @param target
     *            결과를 쓸 파일. 이미 있으면 덮어쓴다
     * @return 결과의 크기
     * @throws ImageProcessingException
     *             처리하지 못했을 때
     */
    Rendered render(Source source, ImageTransform transform, Path target);

    /**
     * 웹 앱이 시작할 때 한 번 부른다(요청을 받기 전). 원본을 내줄 포트를 미리 여는 등, 시작할 때 드러나야 할 문제를 여기서 드러낸다. 실패하면 예외를 던져 앱의 시작을 막는다. 기본은 아무것도 하지
     * 않는다.
     */
    default void start() {
    }

    /**
     * 테스트·개발 전용 구현인지. 참이면 운영 환경({@code kasl.environment=production})에서 앱이 시작하지 않는다. 디코딩하지 않는 구현은 참을 돌려준다.
     */
    default boolean testOnly() {
        return false;
    }

    /**
     * 처리할 원본.
     *
     * @param content
     *            내용이 든 파일
     * @param format
     *            형식
     * @param width
     *            방향을 바로잡은 뒤의 가로(px)
     * @param height
     *            방향을 바로잡은 뒤의 세로(px)
     */
    record Source(Path content, ImageFormat format, int width, int height) {
    }

    /**
     * 처리 결과.
     *
     * @param width
     *            결과의 가로(px)
     * @param height
     *            결과의 세로(px)
     */
    record Rendered(int width, int height) {
    }
}
