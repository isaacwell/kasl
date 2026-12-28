package dev.isaacwell.kasl.repotools.linuxcheck;

import java.util.List;

/**
 * 리눅스 검사 컨테이너 안의 파일. {@code check deploy}의 작업 폴더는 컨테이너의 볼륨(리눅스 파일 시스템)에 있고, 이 PC의 검사(Java)는 이것으로만 읽고 쓴다. 이 PC의 공유 폴더를
 * 거치지 않으므로 Windows·macOS에서도 권한과 경로가 리눅스와 같다.
 *
 * <p>
 * 구현은 둘이다: 컨테이너 안의 파일 서버 프로세스와 주고받는 파일 통로({@link LinuxBox#fs()}), 컨테이너가 없을 때와 단위 테스트에서 쓰는 이 PC의 폴더({@link LocalBoxFs}).
 * 실패하면 {@link java.io.UncheckedIOException}을 던진다(없는 파일을 읽을 때도).
 */
public interface BoxFs {

    /** 경로의 종류. */
    enum Kind {
        /** 없음. */
        NONE,
        /** 보통 파일. */
        FILE,
        /** 폴더. */
        DIRECTORY,
        /** 심볼릭 링크(따라가지 않을 때만). */
        LINK,
        /** 그 밖(소켓, FIFO). */
        OTHER
    }

    byte[] readBytes(BoxPath file);

    /** 파일을 쓴다(위 폴더가 없으면 만든다). {@code append}면 끝에 덧붙인다. */
    void writeBytes(BoxPath file, byte[] bytes, boolean append);

    /** 파일을 이 권한(8진수, 예: {@code 755})으로 새로 쓴다. 있던 것(링크도)은 지운다. 이 PC의 파일을 컨테이너에 넣을 때 쓴다. */
    void put(BoxPath file, byte[] bytes, String mode);

    /** {@link #put}할 파일 하나(경로, 내용, 8진수 권한). 내용은 복사하지 않는다(넣을 때 한 번 읽고 버린다). */
    final class Upload {

        private final BoxPath file;
        private final byte[] bytes;
        private final String mode;

        public Upload(BoxPath file, byte[] bytes, String mode) {
            this.file = file;
            this.bytes = bytes;
            this.mode = mode;
        }

        public BoxPath file() {
            return file;
        }

        public byte[] bytes() {
            return bytes;
        }

        public String mode() {
            return mode;
        }
    }

    /** 여러 파일을 {@link #put}한다. 파일 통로는 여러 파일을 한 요청으로 보낸다(Windows의 podman machine에서는 요청 하나가 느리다). */
    default void putAll(List<Upload> uploads) {
        for (Upload upload : uploads) {
            put(upload.file(), upload.bytes(), upload.mode());
        }
    }

    /** 경로의 종류. {@code follow}면 링크를 따라간다({@code Files.exists}와 같다). */
    Kind kind(BoxPath path, boolean follow);

    /** 폴더 안의 이름(정렬). 폴더가 아니면 빈 목록. */
    List<String> list(BoxPath directory);

    /** 폴더 아래의 보통 파일(링크는 따라가지 않는다)을 폴더에 대한 상대 경로로(정렬). 폴더가 아니면 빈 목록. */
    List<String> walk(BoxPath directory);

    void mkdirs(BoxPath directory);

    /** {@code rm -rf}. 권한을 잠근 폴더도 지운다. 없으면 아무것도 하지 않는다. */
    void delete(BoxPath path);

    /** {@code touch}(위 폴더가 없으면 만든다). */
    void touch(BoxPath file);

    /** {@code chmod <8진수>}. */
    void chmod(BoxPath path, String mode);

    /** {@code stat -c %a}(예: {@code 600}). 없으면 빈 문자열. */
    String mode(BoxPath path);

    /** 파일의 크기. 보통 파일이 아니면 -1. */
    long size(BoxPath file);

    /** 파일을 복사한다(대상의 위 폴더를 만든다). {@code attributes}면 권한·시각도. */
    void copy(BoxPath from, BoxPath to, boolean attributes);

    /** {@code cp -R}(권한과 링크를 그대로). */
    void copyTree(BoxPath from, BoxPath to);

    /** {@code mv -f}(대상의 위 폴더를 만든다). */
    void move(BoxPath from, BoxPath to);

    /** {@code ln -s <대상> <링크>}. */
    void symlink(BoxPath link, String target);
}
