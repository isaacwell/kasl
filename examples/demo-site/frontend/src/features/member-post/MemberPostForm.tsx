import { isApiError, isSessionEnded } from '@isaacwell/kasl/api';
import {
  type FormErrors,
  type FormState,
  NewWindowLink,
  unplacedFieldErrorText,
  useField,
  useT,
} from '@isaacwell/kasl/headless';
import {
  MEMBER_LOGIN_PATH,
  MemberBodyField,
  type MemberBodyFieldHandle,
  isWriterChanged,
} from '@isaacwell/kasl/member';
import { useLocalePath } from '@isaacwell/kasl/site';
import {
  ExposureWarning,
  alertClass,
  fieldClassNames,
  fieldErrorClass,
  inputClass,
  standaloneLinkClass,
  type useExposureWarning,
} from '@isaacwell/kasl/site-ui';
import { FieldErrorIcon, ToneIcon } from '@isaacwell/kasl/ui';
import type { RefObject } from 'react';
import type { BodyView } from './api.ts';
import { i18n } from '../../i18n.ts';

/*
 * 글 쓰기와 글 수정 화면이 함께 쓰는 폼 조각. 화면과 저장은 `MemberPostWritePages.tsx`에 있다.
 */

/** 글 쓰기·고치기 폼의 값. 본문은 편집기가 갖고 있고 저장할 때 `body.current.read()`로 꺼낸다 */
export interface PostValues {
  title: string;
}

/** 제목의 글자 수 한도. 서버의 `MemberPostRequest`와 같다 */
const TITLE_MAX = 100;

/**
 * 보내기 전의 검사: 쓰기와 고치기가 같다. 제목이 막히면 폼이 본문도 검사해 그 이유를 함께 보인다(`checkBody`. 본문만 틀렸으면 `read()`가
 * 이유를 보이고 고칠 자리로 초점을 옮긴다)
 */
export function usePostValidate() {
  const t = useT(i18n);
  return (values: PostValues): FormErrors<PostValues> => {
    const over = values.title.trim().length - TITLE_MAX;
    if (values.title.trim() !== '' && over <= 0) return {};
    // 브라우저 maxLength로 자르지 않는다: 붙여 넣은 제목의 뒤가 말없이 사라진다
    return {
      title:
        over > 0
          ? t('site.member-post.error.titleTooLong', { max: TITLE_MAX, over })
          : t('site.member-post.error.title'),
    };
  };
}

/** 레이블 끝의 "(필수)" */
function Required() {
  const t = useT(i18n);
  return <span className={fieldClassNames.required}>{` (${t('site.member-post.required')})`}</span>;
}

/** 본문 칸이 폼과 주고받는 것 */
export interface PostBody {
  handle: RefObject<MemberBodyFieldHandle | null>;
  /** 고칠 글의 본문과 버전. 새 글이면 null */
  initial: { body: BodyView | null; version: number | null } | null;
  /** 저장하지 못한 오류. 본문을 거부한 것이면 칸 아래에 이유가 보인다 */
  saveError: unknown;
  onChange: () => void;
}

/**
 * 제목·내용 칸과 개인정보 노출 경고: 글 쓰기와 고치기가 함께 쓴다. 칸 배치는 코어의 공개 폼과 같다: 레이블 굵기 600, 칸 사이 28px,
 * 도움말 `--text-help`. 내용 칸은 관리자와 같은 편집기(`MemberBodyField`)다: 이미지·표·동영상도 여기서 넣는다
 */
export function PostFields({
  form,
  body,
  exposure,
}: {
  form: FormState<PostValues>;
  body: PostBody;
  exposure: ReturnType<typeof useExposureWarning>;
}) {
  const t = useT(i18n);
  const { inputRef: titleRef, error: titleError } = form.field('title');
  const titleField = useField({ error: titleError, required: true });
  return (
    <>
      {/* 제목은 내용 칸(편집기)과 같은 너비다. 나머지 칸과 글은 폼 폭(48rem)까지다 */}
      <div className={`${fieldClassNames.field} max-w-none`}>
        <label {...titleField.labelProps} className={fieldClassNames.label}>
          {t('site.member-post.field.title')}
          <Required />
        </label>
        <input
          {...titleField.controlProps}
          ref={titleRef}
          type="text"
          name="title"
          autoComplete="off"
          value={form.values.title}
          className={inputClass}
          onChange={(event) => {
            form.setValue('title', event.target.value);
          }}
        />
        {titleError !== undefined && (
          <p {...titleField.errorProps} className={fieldErrorClass}>
            <FieldErrorIcon />
            {titleError}
          </p>
        )}
      </div>
      <MemberBodyField
        label={t('site.member-post.field.body')}
        required
        initialValue={body.initial?.body}
        version={body.initial?.version}
        saveError={body.saveError}
        handleRef={body.handle}
        onChange={body.onChange}
        draftTitle={form.values.title}
        onRestoreTitle={(title) => {
          form.setValue('title', title);
        }}
      />
      <ExposureWarning
        state={exposure}
        onFix={() => {
          body.handle.current?.focus();
        }}
      />
    </>
  );
}

/**
 * 폼 끝의 실패 알림. `message`가 null이면 비어 있는 알림 자리만 둔다(나중에 채우면 낭독기가 읽는다). `error`가 로그인이 끝난 것이면
 * 로그인 화면을 새 창으로 여는 링크를 붙인다: 이 창에서 열면 쓰던 글을 떠난다
 */
export function SubmitAlert({ message, error }: { message: string | null; error: unknown }) {
  const t = useT(i18n);
  const to = useLocalePath();
  return (
    <p role="alert" className={message === null ? undefined : alertClass}>
      {message === null ? null : <ToneIcon tone="danger" />}
      {message !== null && isSessionEnded(error) ? (
        <span>
          {message}{' '}
          <NewWindowLink href={to(MEMBER_LOGIN_PATH)} className={standaloneLinkClass}>
            {t('site.member-post.error.signedOut.login')}
          </NewWindowLink>
        </span>
      ) : (
        (message ?? '')
      )}
    </p>
  );
}

/**
 * 저장하지 못한 까닭. 이 폼에 없는 칸의 까닭이나 서버가 거절한 까닭(신고 처리 중, 약관이 바뀜 등)이 있으면 그대로 보이고, 폼은 저장되지
 * 않았다는 것을 덧붙인다. 서버 오류·연결 문제처럼 까닭이 없으면 다시 시도하라고 한다
 */
export function saveFailureText(
  error: unknown,
  kept: string,
  unknown: string,
  writerChanged: string,
  signedOut: string,
): string {
  // 쓰는 사이 로그인이 끝났다(세션 만료, 다른 탭의 로그아웃)
  if (isSessionEnded(error)) return signedOut;
  // 다른 탭에서 다른 회원이 로그인했다: 쓴 글은 이 화면에 남아 있고, 어떻게 하면 저장되는지 알린다
  if (isWriterChanged(error)) return writerChanged;
  const field = unplacedFieldErrorText(error);
  if (field !== null) return field;
  return isApiError(error) &&
    error.detail !== undefined &&
    error.kind !== 'server' &&
    error.kind !== 'network'
    ? `${error.detail} ${kept}`
    : unknown;
}
