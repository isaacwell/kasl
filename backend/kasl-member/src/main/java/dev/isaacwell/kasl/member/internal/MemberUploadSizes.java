package dev.isaacwell.kasl.member.internal;

import org.springframework.util.unit.DataSize;

/**
 * 회원 업로드를 켠 사이트의 이미지 크기 한도 검사.
 */
public final class MemberUploadSizes {

    private MemberUploadSizes() {
    }

    /**
     * 회원 화면이 안내하는 한도를 코어도 받는지 본다.
     *
     * @param member
     *            회원이 올리는 이미지의 한도({@code kasl.member.upload.image-max-size})
     * @param core
     *            코어가 받는 이미지의 한도({@code kasl.files.image-max-size})
     * @throws IllegalStateException
     *             회원의 한도가 코어의 한도보다 클 때
     */
    public static void verify(DataSize member, DataSize core) {
        if (member.compareTo(core) > 0) {
            throw new IllegalStateException("kasl.member.upload.image-max-size(" + member
                    + ")가 kasl.files.image-max-size(" + core + ")보다 큽니다. 그 사이 크기의 이미지는 회원 화면이 된다고 안내하고 "
                    + "서버가 거부합니다. 회원 쪽 값을 낮추거나 두 설정을 함께 올리세요");
        }
    }
}
