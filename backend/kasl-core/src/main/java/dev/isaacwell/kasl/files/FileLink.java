package dev.isaacwell.kasl.files;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * 파일과 글의 연결 한 개 ({@code kasl.file_link}): 누가 이 파일을 쓰는지, 그 글에서의 설명과 기준점, 그 글의 공개 범위.
 *
 * @param file
 *            연결된 파일
 * @param owner
 *            파일을 쓰는 글
 * @param role
 *            글 안에서의 자리(예: {@code cover}, {@code attachment}, {@code body})
 * @param sortOrder
 *            같은 자리 안의 순서(0부터)
 * @param focalX
 *            잘라 보여 줄 기준점의 가로 위치(0~1). 정하지 않았으면 {@code null}
 * @param focalY
 *            기준점의 세로 위치(0~1)
 * @param altState
 *            이미지의 설명 상태. 아직 정하지 않았거나 문서이면 {@code null}
 * @param altText
 *            대체 텍스트
 * @param longDescription
 *            이미지 내용을 옮긴 글(포스터의 글자, 도표의 내용)
 * @param ownerVisibility
 *            글의 공개 범위
 */
public record FileLink(StoredFile file, Owner owner, String role, int sortOrder, @Nullable BigDecimal focalX,
        @Nullable BigDecimal focalY, @Nullable AltState altState, @Nullable String altText,
        @Nullable String longDescription, OwnerVisibility ownerVisibility) {
}
