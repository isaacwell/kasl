package dev.isaacwell.kasl.exposure;

/**
 * 한 자리(필드)에서 찾은 것의 요약. 찾은 값 자체는 담지 않는다.
 *
 * @param field
 *            찾은 자리(예: {@code title}, {@code body})
 * @param kind
 *            종류
 * @param grade
 *            등급
 * @param count
 *            그 종류·등급으로 찾은 건수
 * @param list
 *            같은 종류가 여러 줄에 되풀이되는 명단인지({@link ExposureDetector#LIST_MIN_ROWS}줄 이상)
 */
public record ExposureFinding(String field, ExposureKind kind, ExposureGrade grade, int count, boolean list) {
}
