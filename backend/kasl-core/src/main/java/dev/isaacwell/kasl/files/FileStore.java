package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.files.internal.StorageKeys;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Instant;
import java.util.function.Consumer;

/**
 * 파일 내용을 두는 저장소. 지금은 로컬 디스크 구현 하나뿐이다({@code kasl.files.dir}, 운영 {@code /data/uploads}).
 *
 * <p>
 * 키는 {@link StorageKeys}가 만든 저장 경로({@code yyyy/mm/{uuid}/이름})다. 구현은 모양이 다른 키를 받지 않는다(업로드 폴더 밖을 가리키지 못하게). 한 번 쓴 키는 덮어쓰지
 * 않는다: 파일을 바꾸면 새 키가 생기고 옛 키는 지운다.
 */
public interface FileStore {

    /**
     * 올리는 중인 파일을 잠시 둘 임시 파일을 만든다. 저장소와 같은 파일시스템에 두어 {@link #store}가 이름 바꾸기로 끝나게 한다.
     *
     * <p>
     * 받은 업로드를 여기에 두는 일은 {@link FileUploads}만 한다: 서버의 실시간 백신이 임시 파일을 막았는지 판별하는 코드가 거기에만 있다. 이미지 처리와 예약 작업은 스스로 만든 파일을 둘
     * 때 쓴다.
     */
    Path createTempFile() throws IOException;

    /**
     * 임시 파일을 그 키의 자리로 옮긴다. 끝나면 임시 파일은 없다. 다 쓴 파일의 이름을 바꾸는 방식이라 반쯤 쓰인 파일이 키 아래에 보이지 않는다.
     *
     * @throws IllegalArgumentException
     *             키의 모양이 틀렸을 때
     * @throws java.nio.file.FileAlreadyExistsException
     *             그 키에 이미 파일이 있을 때
     */
    void store(String key, Path source) throws IOException;

    /**
     * 내용을 읽는다. 부른 쪽이 닫는다.
     *
     * @throws java.nio.file.NoSuchFileException
     *             파일이 없을 때
     */
    InputStream open(String key) throws IOException;

    /**
     * 그 키에 파일이 있는지.
     */
    boolean exists(String key);

    /**
     * 파일을 지운다. 없으면 아무 일도 하지 않는다(여러 번 불러도 된다).
     *
     * @return 지웠으면 {@code true}, 이미 없었으면 {@code false}
     */
    boolean delete(String key) throws IOException;

    /**
     * 저장소의 모든 파일을 훑는다. 일관성 점검이 쓴다. 임시 파일은 넘기지 않는다.
     */
    void forEach(Consumer<StoredObject> consumer) throws IOException;

    /**
     * 그 시각보다 오래된 임시 파일을 지운다(올리는 중에 앱이 죽어 남은 것). 예약 작업이 하루 지난 것만 지운다: 배포 전환 중에는 앱 둘이 같은 임시 폴더를 쓰므로 최근 파일은 다른 앱이 올리는 중일 수
     * 있다. 기본 구현은 아무것도 하지 않는다(임시 파일을 따로 두지 않는 저장소).
     *
     * @return 지운 파일 수
     */
    default int purgeStaleTempFiles(Instant olderThan) throws IOException {
        return 0;
    }

    /**
     * 저장소의 파일 하나.
     *
     * @param key
     *            저장 경로. 모양이 틀린 파일(누가 손으로 넣은 것)도 저장소 기준 상대 경로로 넘어온다
     * @param sizeBytes
     *            크기
     * @param modifiedAt
     *            마지막으로 쓴 시각
     */
    record StoredObject(String key, long sizeBytes, Instant modifiedAt) {
    }
}
