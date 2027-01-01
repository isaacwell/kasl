/**
 * 새 사이트 생성기. 실행 의존성이 없다(JDK만 쓴다).
 *
 * <ul>
 * <li>생성 핵심: {@link dev.isaacwell.kasl.newsite.SiteRequest} → {@link dev.isaacwell.kasl.newsite.SiteGenerator} → 파일 목록
 * ({@link dev.isaacwell.kasl.newsite.SiteFile}). 파일 시스템과 표준 입출력에 기대지 않아 웹 생성기도 같은 코드를 쓴다.</li>
 * <li>질문과 검증: {@link dev.isaacwell.kasl.newsite.SiteQuestions}, 질문의 모양은
 * {@link dev.isaacwell.kasl.newsite.SiteQuestion}. 명령줄과 웹 생성기가 함께 쓰고, 명령줄에만 맞는 말은 {@code QuestionText}가 붙인다.</li>
 * <li>템플릿 원본: jar 안의 {@code kasl/new-site/template.zip}({@link dev.isaacwell.kasl.newsite.SiteTemplate}). {@code .tmpl}
 * 파일의 {@code {{이름}}}과 경로의 {@code __package__}만 채운다({@link dev.isaacwell.kasl.newsite.TemplateRenderer}).</li>
 * <li>KASL이 관리하는 파일: {@link dev.isaacwell.kasl.newsite.ManagedFiles}. kasl-devtools의 {@code upgrade}가 같은 원본을 쓴다.</li>
 * <li>비밀 값(관리자 주소, 첫 관리자 아이디): {@link dev.isaacwell.kasl.newsite.SiteInit}. CLI는 실행한 PC에서, 웹 생성기는 서버에서 만든다. 서버는 두 값을
 * 저장하거나 로그에 남기지 않는다.</li>
 * <li>CLI: {@link dev.isaacwell.kasl.newsite.NewSiteCli}.</li>
 * </ul>
 */
@NullMarked
package dev.isaacwell.kasl.newsite;

import org.jspecify.annotations.NullMarked;
