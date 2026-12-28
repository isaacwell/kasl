import { useEffect } from 'react';
import { Link, useLocation } from 'react-router';
import { announce } from '../headless/a11y/live-region.tsx';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import { useCommentT } from './messages/index.ts';
import type { CommentClassNames } from './parts.tsx';

/*
 * 댓글 자리의 로그인·약관 링크와, 쓰는 사이 로그인이 끝났다는 안내. 댓글 모듈은 회원 모듈 없이도 돌므로 주소만 둔다.
 */

/** 회원 로그인 화면의 주소(회원 모듈 `MemberFeature.LOGIN_PAGE`와 같은 글자) */
const MEMBER_LOGIN_PATH = '/member/login';
const MEMBER_ME_PATH = '/member/me';

export interface HintLinkProps {
  classNames: CommentClassNames;
  message: string;
  /** 쓰던 댓글이 있으면 새 창으로 연다: 이 화면의 글이 남고, 새 창에서 로그인하면 이어서 등록할 수 있다 */
  newWindow?: boolean;
}

export function LoginLink(props: HintLinkProps) {
  const t = useCommentT();
  // 로그인하면 보던 글로 돌아온다. 주소의 조각(`#comment-12`)도 싣는다
  const { pathname, search, hash } = useLocation();
  const next = encodeURIComponent(`${pathname}${search}${hash}`);
  return (
    <HintLink
      {...props}
      path={`${MEMBER_LOGIN_PATH}?next=${next}`}
      // 누구나 보는 글에서 스스로 로그인하러 간다: 로그인 화면이 "로그인이 필요한 화면"이라고 하지 않는다
      state={{ kaslLoginChosen: true }}
      label={t('kasl.comment.loginLink')}
    />
  );
}

export function TermsLink(props: HintLinkProps) {
  const t = useCommentT();
  return <HintLink {...props} path={MEMBER_ME_PATH} label={t('kasl.comment.termsLink')} />;
}

function HintLink({
  classNames,
  message,
  newWindow = false,
  path,
  state,
  label,
}: HintLinkProps & {
  path: string;
  /** 링크가 여는 화면에 넘길 이동 상태(새 창에는 넘기지 못한다) */
  state?: unknown;
  label: string;
}) {
  const to = useLocalePath();
  return (
    <>
      {message}{' '}
      {newWindow ? (
        <NewWindowLink href={to(path)} className={classNames.link}>
          {label}
        </NewWindowLink>
      ) : (
        <Link to={to(path)} state={state} className={classNames.link}>
          {label}
        </Link>
      )}
    </>
  );
}

/** 앞서 쓰던 회원과 같은 회원인지 아직 모르는 까닭: 바뀐 약관에 동의해야 알 수 있음, 확인하는 중, 확인하지 못함 */
export type ConcealReason = 'terms' | 'checking' | 'failed';

export const CONCEALED_KEYS = {
  terms: 'kasl.comment.write.concealed',
  checking: 'kasl.comment.write.concealed.checking',
  failed: 'kasl.comment.write.concealed.failed',
} as const;

/**
 * 앞서 쓰던 회원과 같은 회원인지 모르는 동안 쓴 글 대신 보이는 안내와, 확인하는 길(새 창에서 약관에 동의하기, 다시 확인하기).
 * 알리는 일은 목록이 한 번만 한다: 가린 폼이 여럿일 수 있다
 */
export function ConcealedNotice({
  reason,
  onRetry,
  classNames,
}: {
  reason: ConcealReason;
  onRetry: () => void;
  classNames: CommentClassNames;
}) {
  const t = useCommentT();
  const message = t(CONCEALED_KEYS[reason]);
  return (
    <>
      <p className={classNames.notice} data-kasl-comment-concealed={reason}>
        <ToneIcon tone="info" />
        <span>
          {reason === 'terms' ? (
            <TermsLink classNames={classNames} message={message} newWindow />
          ) : (
            message
          )}
        </span>
      </p>
      {reason !== 'terms' && (
        <p>
          <button type="button" className={classNames.secondaryButton} onClick={onRetry}>
            {t('kasl.comment.write.concealed.retry')}
          </button>
        </p>
      )}
    </>
  );
}

/**
 * 회원이 쓰는 사이 로그인이 끝났다(다른 탭의 로그아웃, 세션 만료)는 안내와 새 창의 로그인 링크. 쓴 글은 폼에 남아 있다. 누른 것이 아니라
 * 뒤에서 바뀐 것일 수 있으므로 초점은 옮기지 않고 한 번 읽어 준다
 */
export function SignedOutNotice({
  message,
  classNames,
}: {
  message: string;
  classNames: CommentClassNames;
}) {
  useEffect(() => {
    announce(message);
  }, [message]);
  return (
    <p className={classNames.notice} data-kasl-comment-signed-out="">
      <ToneIcon tone="info" />
      <span>
        <LoginLink classNames={classNames} message={message} newWindow />
      </span>
    </p>
  );
}
