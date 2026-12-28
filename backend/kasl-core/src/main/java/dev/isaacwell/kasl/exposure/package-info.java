/**
 * 개인정보 노출 예방 (개인정보 보호법 제34조의2 ①). 글의 제목과 본문에서 고유식별정보·카드번호·계좌번호 등의 노출 후보를
 * 찾아({@link dev.isaacwell.kasl.exposure.ExposureDetector}) 저장하기 전에 경고하고, 밤마다 공개된 글을 다시 보아 관리자 메뉴 "개인정보 노출 점검"에 올린다.
 *
 * <p>
 * 찾은 값은 어디에도 저장하지 않는다. 결과는 종류·등급·건수·명단 여부와 찾은 자리(필드)뿐이다. 첨부 파일의 내용은 검사하지 않는다. AI 모듈은 쓰지 않는다.
 */
@NullMarked
package dev.isaacwell.kasl.exposure;

import org.jspecify.annotations.NullMarked;
