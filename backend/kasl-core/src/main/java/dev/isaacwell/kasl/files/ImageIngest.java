package dev.isaacwell.kasl.files;

import java.nio.file.Path;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 이미지 업로드의 처리 단계를 끼우는 자리: 검사를 통과한 원본 → 보관본과 사본 ({@code docs/environment/roles/imaging.md}).
 *
 * <p>
 * 앱은 픽셀을 디코딩하지 않는다. 디코딩, 방향 바로잡기, 보관 폭 맞춤, 다시 인코딩(메타데이터 제거), 사본 생성은 격리된 imaging 컨테이너가 한다. 이 인터페이스의 구현은 매직 바이트와 형식별 원본
 * 한도, 슬롯 규칙을 검사한 뒤 보관본을 먼저, 사본을 그다음에 만든다. 코어의 기본 구현은 {@link ImageProcessor}로 imgproxy를 부른다(한 번에 한 건, 시간 제한). 사이트가 이
 * 인터페이스의 빈을 등록하면 기본 구현 대신 쓰인다. imaging 설정이 없는 개발 환경에서는 {@link #accepts}가 {@code false}라 이미지 업로드를 받지 않는다.
 *
 * <p>
 * {@link FileUploads#uploadImage}가 부르는 순서: {@link #accepts} → 용량 검사 → 악성프로그램 검사 → {@link #ingest} → 결과를 저장소에 넣고
 * {@code file}과 {@code file_variant} 행을 만든다. 구현은 결과를 임시 파일로 돌려주고, 저장소에 넣는 일과 실패했을 때의 정리는 부른 쪽이 한다.
 */
public interface ImageIngest {

    /**
     * 이미지 업로드를 받는지. 코어의 기본 구현은 이미지 처리기를 쓸 수 있을 때({@link ImageProcessor#available()}) 참이다. 받지 않으면 원본을 검사기에 보내기 전에 거부한다.
     */
    boolean accepts();

    /**
     * 원본을 보관본과 사본으로 만든다. 받을 수 없는 원본이면(형식, 화소 한도, 세로 상한, 인터레이스) {@link UploadRejectedException}을 던진다.
     *
     * @param request
     *            검사를 통과한 원본
     * @throws UploadRejectedException
     *             받을 수 없는 원본이거나 처리에 실패했을 때
     */
    IngestedImage ingest(Request request);

    /**
     * 처리할 원본.
     *
     * @param original
     *            원본이 든 임시 파일. 구현은 읽기만 하고 지우거나 옮기지 않는다: 이 파일이 없어지면 업로드 쪽이 서버 백신이 지운 것으로 보고 차단한다
     * @param originalName
     *            올릴 때의 파일 이름
     * @param sizeBytes
     *            원본의 크기
     * @param slot
     *            이미지 슬롯의 이름(예: {@code content}, {@code hero})
     * @param temp
     *            결과를 쓸 임시 파일을 만드는 곳. 저장소와 같은 파일시스템이다
     */
    record Request(Path original, String originalName, long sizeBytes, String slot, FileStore temp) {
    }

    /**
     * 처리 결과.
     *
     * @param archive
     *            보관본. 이것이 {@code file} 행이 된다
     * @param variants
     *            크기별 사본
     */
    record IngestedImage(Rendition archive, List<Rendition> variants) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public IngestedImage {
            variants = List.copyOf(variants);
        }
    }

    /**
     * 만들어진 이미지 한 장.
     *
     * @param name
     *            사본 이름(폭 {@code 960} 등). 보관본은 {@code null}
     * @param content
     *            내용이 든 임시 파일. 부른 쪽이 저장소로 옮긴다
     * @param contentType
     *            {@code image/jpeg} 또는 {@code image/png}
     * @param width
     *            가로(px)
     * @param height
     *            세로(px)
     */
    record Rendition(@Nullable String name, Path content, String contentType, int width, int height) {
    }
}
