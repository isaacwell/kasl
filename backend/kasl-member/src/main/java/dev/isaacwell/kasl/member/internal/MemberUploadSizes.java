package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.files.DocumentType;
import org.springframework.util.unit.DataSize;

/**
 * 회원 업로드를 켠 사이트의 크기 한도와 받는 형식의 검사.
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
                    + "서버가 거부합니다. 회원 쪽 값을 낮추거나 두 설정을 함께 높이세요");
        }
    }

    /**
     * 문서 올리기의 설정이 서로 맞는지 확인한다. 켜지 않았으면 확인하지 않는다.
     *
     * @param uploadEnabled
     *            회원 업로드를 켰는지({@code kasl.member.upload.enabled})
     * @param documents
     *            문서 올리기의 설정
     * @param core
     *            코어가 받는 문서의 한도({@code kasl.files.document-max-size})
     * @throws IllegalStateException
     *             회원 업로드를 켜지 않았거나, 한도가 코어보다 크거나, ZIP을 받게 했을 때
     */
    public static void verifyDocuments(boolean uploadEnabled, MemberProperties.UploadDocuments documents,
            DataSize core) {
        if (!documents.enabled()) {
            return;
        }
        if (!uploadEnabled) {
            throw new IllegalStateException("kasl.member.upload.documents.enabled는 회원 업로드를 활성화한 사이트에서만 사용할 수 있습니다. "
                    + "kasl.member.upload.enabled=true를 함께 지정하세요");
        }
        if (documents.maxSize()
                .compareTo(core) > 0) {
            throw new IllegalStateException("kasl.member.upload.documents.max-size(" + documents.maxSize()
                    + ")가 kasl.files.document-max-size(" + core + ")보다 큽니다. 회원 쪽 값을 낮추거나 두 설정을 함께 높이세요");
        }
        if (documents.types()
                .contains(DocumentType.ZIP)) {
            throw new IllegalStateException(
                    "kasl.member.upload.documents.types에 zip을 넣을 수 없습니다: 압축 안의 파일은 매크로 확인을 거치지 않아 "
                            + "회원에게는 받지 않습니다");
        }
    }
}
