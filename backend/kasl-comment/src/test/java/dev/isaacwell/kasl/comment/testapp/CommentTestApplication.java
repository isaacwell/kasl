package dev.isaacwell.kasl.comment.testapp;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 사이트 앱 역할을 하는 테스트용 앱. 코어, 회원 모듈, 기본 게시판, 댓글 모듈의 자동 구성으로 뜬다. 댓글 대상은 게시판 글({@code board-post})이다(댓글 모듈의 게시판 연결이 등록한다).
 */
@SpringBootApplication
public class CommentTestApplication {
}
