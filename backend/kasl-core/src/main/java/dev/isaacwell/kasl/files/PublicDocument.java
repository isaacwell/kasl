package dev.isaacwell.kasl.files;

/**
 * 공개 API가 내보내는 첨부 문서 하나. 기능은 {@link StoredFiles#publicDocuments}가 준 값을 응답에 그대로 넣는다(모양을 기능마다 따로 정하지 않는다).
 *
 * @param name
 *            올릴 때의 파일 이름
 * @param url
 *            내려받는 주소(media 도메인까지). 미리보기 응답에서는 서명된 임시 주소다
 * @param sizeBytes
 *            크기
 * @param contentType
 *            내용 형식
 */
public record PublicDocument(String name, String url, long sizeBytes, String contentType) {
}
