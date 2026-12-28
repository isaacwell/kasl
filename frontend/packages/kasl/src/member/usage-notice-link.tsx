import { ToneIcon } from '../ui/Alert.tsx';
import { type SyntheticEvent, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { isApiError } from '../api/errors.ts';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { useMemberT } from './messages/index.ts';
import { memberMeTabPath } from './api.ts';
import { Frame, type PageContext, ReopenLink, SubmitButton, useLinkToken } from './auth-pages.tsx';
import { FailureAlert } from './parts.tsx';
import type { MemberUsageNoticeLinkState } from './types.ts';

/**
 * `/member/usage-notice#토큰`: 개인정보 이용·제공 내역 통지 메일의 "이 통지를 받지 않기" 링크 (시행령 제15조의3
 * 제2항 제1호). 로그인 없이 연다. **링크를 열기만 해서는 바뀌지 않는다**: 지금 상태를 보이고 사람이 버튼을 눌러야 바뀐다
 * (메일 보안 검사기가 링크를 미리 열어도 거부가 되지 않게). 이 화면에서는 받지 않기와 다시 받기만 할 수 있고, 링크가
 * 누구의 것인지(이름·이메일)는 서버가 주지 않으므로 보이지 않는다. 쓸 수 없는 링크면 내 정보에서 바꾸는 길을 알린다.
 */
export function UsageNoticeLinkPage(context: PageContext) {
  const { api, classNames, options } = context;
  const { loading: Loading, failed: Failed } = options;
  const t = useMemberT();
  const to = useLocalePath();
  const token = useLinkToken();
  const [state, setState] = useState<MemberUsageNoticeLinkState | null>(null);
  const [checkError, setCheckError] = useState<unknown>(null);
  const [attempt, setAttempt] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<unknown>(null);
  const [done, setDone] = useState<string>('');

  useEffect(() => {
    if (typeof token !== 'string') return undefined;
    let alive = true;
    // 확인은 읽기만 한다(바꾸지 않는다). 그래서 화면을 열 때 바로 묻는다
    api.checkUsageNoticeLink(token).then(
      (view) => {
        if (alive) setState(view);
      },
      (error: unknown) => {
        if (alive) setCheckError(error);
      },
    );
    return () => {
      alive = false;
    };
  }, [api, token, attempt]);

  const title = t('kasl.member.usageNoticeLink.title');
  const meLink = (
    <Link to={to(memberMeTabPath('records'))} className={classNames.link}>
      {t('kasl.member.usageNoticeLink.me')}
    </Link>
  );
  if (token === undefined) {
    return (
      <Frame name="usage-notice" title={title} classNames={classNames}>
        <Loading />
      </Frame>
    );
  }
  if (token === null) {
    return (
      <Frame name="usage-notice" title={title} classNames={classNames}>
        <ReopenLink classNames={classNames} />
        <p className={classNames.actions}>{meLink}</p>
      </Frame>
    );
  }
  if (isApiError(checkError, 'not-found')) {
    return (
      <Frame name="usage-notice" title={title} classNames={classNames}>
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {t('kasl.member.usageNoticeLink.unusable')}
        </p>
        <p className={classNames.actions}>{meLink}</p>
      </Frame>
    );
  }
  if (isApiError(checkError, 'conflict')) {
    return (
      <Frame name="usage-notice" title={title} classNames={classNames}>
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {t('kasl.member.usageNoticeLink.notTarget')}
        </p>
      </Frame>
    );
  }
  if (checkError !== null) {
    return (
      <Failed
        onRetry={() => {
          setCheckError(null);
          setAttempt((value) => value + 1);
        }}
      />
    );
  }
  if (state === null) {
    return (
      <Frame name="usage-notice" title={title} classNames={classNames}>
        <Loading />
      </Frame>
    );
  }

  const refuse = !state.refused;
  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (submitting) return;
    setSubmitting(true);
    setSubmitError(null);
    api.chooseUsageNoticeLink(token, refuse).then(
      (next) => {
        setState(next);
        setDone(
          t(
            next.refused
              ? 'kasl.member.usageNotice.refusedDone'
              : 'kasl.member.usageNotice.accepted',
          ),
        );
        setSubmitting(false);
      },
      (error: unknown) => {
        setSubmitError(error);
        setSubmitting(false);
      },
    );
  };
  return (
    <Frame
      name="usage-notice"
      title={title}
      lead={t('kasl.member.usageNoticeLink.lead')}
      classNames={classNames}
    >
      <p data-kasl-member-usage-notice-link="">
        {t(
          state.refused
            ? 'kasl.member.usageNoticeLink.refused'
            : 'kasl.member.usageNoticeLink.receiving',
        )}
      </p>
      <p role="status" className={done === '' ? undefined : classNames.notice}>
        {done !== '' ? <ToneIcon tone="info" /> : null}
        {done}
      </p>
      <form noValidate onSubmit={submit}>
        <FailureAlert error={submitError} classNames={classNames} />
        <p className={classNames.actions}>
          <SubmitButton submitting={submitting} classNames={classNames}>
            {t(
              refuse ? 'kasl.member.usageNoticeLink.refuse' : 'kasl.member.usageNoticeLink.accept',
            )}
          </SubmitButton>
        </p>
      </form>
      <p className={classNames.help}>
        {t('kasl.member.usageNoticeLink.alternative')} {meLink}
      </p>
    </Frame>
  );
}
