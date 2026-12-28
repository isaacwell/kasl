package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.files.ImageProcessingException;
import dev.isaacwell.kasl.files.ImageProcessor;
import dev.isaacwell.kasl.files.ImageTransform;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;

/**
 * 테스트용 이미지 처리기. {@code @KaslIntegrationTest}가 {@link ImageProcessor} 빈으로 등록한다.
 *
 * <p>
 * 이미지 처리기(imgproxy) 없이 이미지를 다루는 테스트를 위한 것이다. <b>디코딩하지 않는다</b>: 원본의 바이트를 그대로 결과로 삼고, 결과의 크기는 변환 규칙으로 계산한 값을 돌려준다. 그래서
 * 올리기의 나머지 경로(머리 검사, 형식별 원본 한도, 슬롯 규칙, 보관본과 사본의 저장, {@code file_variant} 행, 공유 이미지 사본)는 운영과 같은 코드로 돈다. 저장된 사본의 바이트는 원본과
 * 같으므로 실제 축소·방향 바로잡기·메타데이터 제거는 확인할 수 없다(그것은 코어가 실제 imgproxy 컨테이너로 테스트한다). 운영 환경에서는 이 처리기로 앱이 시작하지 않는다.
 *
 * <pre>
 * &#64;Autowired
 * FakeImageProcessor imaging;
 *
 * imaging.failWith(ImageProcessingException.Reason.FAILED); // imaging이 멈춘 상황
 * // … 글 저장은 되고 og 사본만 나중에 만들어지는지 확인 …
 * </pre>
 *
 * <p>
 * 스위치는 테스트끼리 이어지므로 쓰는 테스트가 앞에서 {@link #reset()}을 부른다.
 */
public final class FakeImageProcessor implements ImageProcessor {

    private volatile boolean available = true;

    private volatile ImageProcessingException.@Nullable Reason failure;

    private final List<ImageTransform> rendered = new CopyOnWriteArrayList<>();

    @Override
    public boolean testOnly() {
        return true;
    }

    @Override
    public boolean available() {
        return available;
    }

    @Override
    public Rendered render(Source source, ImageTransform transform, Path target) {
        ImageProcessingException.Reason reason = failure;
        if (!available) {
            throw new ImageProcessingException(ImageProcessingException.Reason.UNAVAILABLE, "테스트가 imaging 설정을 없앴습니다");
        }
        if (reason != null) {
            throw new ImageProcessingException(reason, "테스트가 imaging 실패로 바꿨습니다");
        }
        try {
            Files.copy(source.content(), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        rendered.add(transform);
        ImageTransform.Size size = transform.resultSize(source.width(), source.height());
        return new Rendered(size.width(), size.height());
    }

    /**
     * imaging 설정이 없는 서버(개발 환경의 기본)를 흉내 내거나 되돌린다. 켜 두면 이미지 올리기가 거부된다.
     */
    public FakeImageProcessor unavailable(boolean value) {
        this.available = !value;
        return this;
    }

    /**
     * 처리가 그 이유로 실패하게 한다(imaging이 멈춤, 바쁨, 처리할 수 없는 이미지). {@code null}이면 되돌린다.
     */
    public FakeImageProcessor failWith(ImageProcessingException.@Nullable Reason reason) {
        this.failure = reason;
        return this;
    }

    /**
     * 지금까지 처리한 변환(순서대로). 보관본을 먼저 만들었는지, 어떤 사본을 만들었는지 확인할 때 쓴다.
     */
    public List<ImageTransform> rendered() {
        return List.copyOf(rendered);
    }

    /**
     * 스위치와 기록을 처음으로 돌린다.
     */
    public void reset() {
        available = true;
        failure = null;
        rendered.clear();
    }
}
