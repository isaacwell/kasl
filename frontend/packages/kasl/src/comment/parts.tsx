import { Fragment, type ReactNode, type RefObject } from 'react';
import { isApiError, isRateLimited } from '../api/errors.ts';
import type { PaginationClassNames } from '../headless/Pagination.tsx';
import { type FormFieldBinding, unplacedFieldErrorText, useField } from '../headless/form.ts';
import type { ReportClassNames } from '../moderation/parts.tsx';
import type { CodeStepClassNames } from '../site/code-step.tsx';
import { FieldErrorIcon } from '../ui/form.tsx';
import { splitLinks } from './links.ts';
import { useCommentT } from './messages/index.ts';

/** 댓글 부품의 모양. 코어는 동작만 정하고 클래스는 사이트가 넘긴다 */
export interface CommentClassNames extends ReportClassNames {
  root?: string | undefined;
  title?: string | undefined;
  /** 메일의 링크로 여는 화면(`/comment-delete`, `/comment-notice-off`)의 틀. 글 아래에 붙는 `root`와 따로 둔다 */
  page?: string | undefined;
  /** 메일의 링크로 여는 화면의 제목(`<h1>`) */
  pageTitle?: string | undefined;
  /** 제목 옆의 "12개" */
  count?: string | undefined;
  list?: string | undefined;
  item?: string | undefined;
  article?: string | undefined;
  header?: string | undefined;
  author?: string | undefined;
  /** 작성자 종류·승인 대기·수정됨 배지(글자로 알린다, KWCAG 5.4.1) */
  tag?: string | undefined;
  time?: string | undefined;
  body?: string | undefined;
  footer?: string | undefined;
  /** 답글·고치기·지우기·신고 버튼 */
  actionButton?: string | undefined;
  /** 작성자 줄 끝의 내 댓글 관리 동작(고치기·지우기)을 묶는 칸. 답글·신고(본문 아래)와 위치로 나눈다 */
  ownActions?: string | undefined;
  /** 동작 이름 속 작성자 이름("홍길동의 댓글에 답글"의 "홍길동"). 기본은 `<b>`의 굵은 글자다 */
  actionName?: string | undefined;
  replies?: string | undefined;
  /** 자리만 남은 댓글의 한 줄 */
  placeholder?: string | undefined;
  textarea?: string | undefined;
  counter?: string | undefined;
  /** 폼 위의 상태 문단(승인 대기 안내) */
  status?: string | undefined;
  /** 삭제 확인 대화상자의 [삭제](없으면 `button`) */
  dangerButton?: string | undefined;
  pagination?: PaginationClassNames | undefined;
}

/** 댓글의 모양을 인증 코드 단계의 모양으로. 단계의 제목은 대화상자의 제목(`<h2>`) 아래의 `<h3>`이다 */
export function codeStepClassNames(classNames: CommentClassNames): CodeStepClassNames {
  return { ...classNames, subsectionTitle: classNames.sectionTitle };
}

type Translate = ReturnType<typeof useCommentT>;

/** 이름 자리 표시. 사용자 정의 영역 글자라 문구나 이름에 나오지 않는다 */
const NAME_MARK = '\uE000';

/**
 * 작성자 이름이 든 문구("홍길동의 댓글에 답글")를 그린다. 이름과 조사를 붙여 쓰므로 이름만 `<b>`로 굵게 해
 * 이름임을 드러낸다(색만 쓰지 않는다, KWCAG 5.4.1). 접근 가능한 이름은 문구 그대로 이어진 글이다.
 * `<strong>`은 쓰지 않는다: 역할(`strong`)이 있는 자식은 Playwright의 이름 계산에서 버튼 이름을 비게 만든다.
 */
export function NamedText({
  format,
  name,
  className,
}: {
  /** 이름 자리에 받은 값을 넣은 문구 */
  format: (name: string) => string;
  name: string;
  className?: string | undefined;
}) {
  const pieces = format(NAME_MARK).split(NAME_MARK);
  // 한 `span`으로 감싼다: 버튼이 flex면 자식 하나하나가 블록이 되어 이름 계산이 "홍길동 의"처럼 사이를 띄운다
  return (
    <span>
      {pieces.map((piece, index) => (
        <Fragment key={index}>
          {index > 0 && <b className={className}>{name}</b>}
          {piece}
        </Fragment>
      ))}
    </span>
  );
}

/**
 * 본문: 텍스트 노드로 넣고 링크만 `rel="nofollow ugc noopener noreferrer"`의 같은 창 링크로 그린다.
 * HTML로 해석하지 않는다(`dangerouslySetInnerHTML`을 쓰지 않는다).
 */
export function BodyText({ text, className }: { text: string; className?: string | undefined }) {
  return (
    <p className={className} style={{ whiteSpace: 'pre-line', overflowWrap: 'anywhere' }}>
      {splitLinks(text).map((piece, index) =>
        piece.kind === 'link' ? (
          <a key={index} href={piece.text} rel="nofollow ugc noopener noreferrer">
            {piece.text}
          </a>
        ) : (
          <Fragment key={index}>{piece.text}</Fragment>
        ),
      )}
    </p>
  );
}

/**
 * 폼의 보내기 버튼. 보내는 동안 다시 누르지 못하게 하되 초점을 잃지 않게 `disabled` 대신 `aria-disabled`를 쓴다:
 * `disabled`가 붙는 순간 브라우저가 초점을 문서로 옮긴다 (KWCAG 6.1.2)
 */
export function SubmitButton({
  submitting,
  buttonRef,
  opensDialog = false,
  classNames,
  children,
}: {
  submitting: boolean;
  buttonRef?: RefObject<HTMLButtonElement | null>;
  /** 누르면 대화상자가 열리는지(비회원의 댓글 등록). 낭독기에 미리 알린다 */
  opensDialog?: boolean;
  classNames: CommentClassNames;
  children: ReactNode;
}) {
  return (
    <button
      ref={buttonRef}
      type="submit"
      aria-haspopup={opensDialog ? 'dialog' : undefined}
      className={classNames.button}
      aria-disabled={submitting ? true : undefined}
      onClick={(event) => {
        if (submitting) event.preventDefault();
      }}
    >
      {children}
    </button>
  );
}

/** 보내기가 칸 오류가 아닌 이유로 실패했을 때의 안내 문구. 429는 언제 다시 쓸 수 있는지 글로 알린다 */
export function describeCommentFailure(error: unknown, t: Translate, locale: string): string {
  const unplaced = unplacedFieldErrorText(error);
  if (unplaced !== null) return unplaced;
  if (isApiError(error) && error.code === 'comment-password-locked') {
    const until = (error.problem as { lockedUntil?: unknown }).lockedUntil;
    const time =
      typeof until === 'string'
        ? new Intl.DateTimeFormat(locale, { timeStyle: 'short', timeZone: 'Asia/Seoul' }).format(
            new Date(until),
          )
        : '';
    return t('kasl.comment.error.locked', { time });
  }
  if (isRateLimited(error)) {
    return t('kasl.comment.error.rateLimited', { seconds: error.retryAfter ?? 60 });
  }
  if (isApiError(error, 'network')) return t('kasl.comment.error.network');
  if (isApiError(error) && error.detail !== undefined && error.kind !== 'server') {
    return error.detail;
  }
  if (isApiError(error) && error.traceId !== undefined) {
    return t('kasl.comment.error.unknownTrace', { traceId: error.traceId });
  }
  return t('kasl.comment.error.unknown');
}

/** 개인정보 패턴 경고(422 `comment-personal-data`)의 종류 */
export function personalDataKinds(error: unknown): string[] | null {
  if (!isApiError(error) || error.code !== 'comment-personal-data') return null;
  const kinds = (error.problem as { kinds?: unknown }).kinds;
  return Array.isArray(kinds)
    ? kinds.filter((kind): kind is string => typeof kind === 'string')
    : [];
}

/** 글자 수(코드 포인트). 서버와 같이 센다 */
export const lengthOf = (text: string) => Array.from(text).length;

/** 비밀번호 칸. 붙여넣기와 브라우저 저장을 막지 않는다 (KWCAG 7.3.3, WCAG 3.3.8) */
export function PasswordField({
  name,
  value,
  onChange,
  error,
  inputRef,
  label,
  help,
  autoComplete,
  classNames,
}: FormFieldBinding<string> & {
  label: string;
  help?: string | undefined;
  autoComplete: 'new-password' | 'current-password';
  classNames: CommentClassNames;
}) {
  const t = useCommentT();
  const field = useField({ error, hasHelp: help !== undefined, required: true });
  return (
    <div className={classNames.field}>
      <label {...field.labelProps} className={classNames.label}>
        {label}
        <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>
      </label>
      <input
        {...field.controlProps}
        ref={inputRef}
        type="password"
        name={name}
        value={value}
        autoComplete={autoComplete}
        className={classNames.input}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
      {help !== undefined && (
        <p {...field.helpProps} className={classNames.help}>
          {help}
        </p>
      )}
      {error !== undefined && (
        <p {...field.errorProps} className={classNames.error}>
          <FieldErrorIcon />
          {error}
        </p>
      )}
    </div>
  );
}
