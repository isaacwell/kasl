import { NOTICE_BODY_CLASS, ToneIcon } from '../ui/Alert.tsx';
import { useRef, useState } from 'react';
import { isApiError } from '../api/errors.ts';
import { useFocusAfterRender } from '../headless/a11y/focus.tsx';
import { useLocale } from '../i18n/react.tsx';
import { useMemberT } from './messages/index.ts';
import { type PageContext, identityLabel } from './auth-pages.tsx';
import { CheckRow, FailureAlert } from './parts.tsx';
import { TermsLink } from './terms-parts.tsx';
import type { MemberIdentityStart } from './types.ts';

type Translate = ReturnType<typeof useMemberT>;

/** 본인인증에 실패한 까닭을 보호자가 알아볼 글로 바꾼다 */
function verifyFailure(error: unknown, t: Translate): string | null {
  if (!isApiError(error, 'validation')) return null;
  const [first] = error.fieldErrors;
  // 시작한 요청이 없거나 10분이 지났다: 버튼을 다시 누르면 처음부터 다시 한다
  if (first?.field === 'request') return t('kasl.member.guardian.expired');
  return first?.message ?? t('kasl.member.guardian.failed');
}

export interface GuardianConsentStepProps {
  context: PageContext;
  /** 보호자 본인인증에 쓸 수 있는 업체(`signup-options`의 `guardianProviders`) */
  providers: readonly string[];
  /** 보호자가 체크하는 확인 문구의 버전(`signup-options`의 `guardianStatementVersion`) */
  statementVersion: string;
  /** 무엇에 동의하는지 보호자에게 알리는 글(가입, 되살리기, 선택 항목) */
  subject: string;
  /**
   * 계정에 대한 동의(가입, 되살리기)인지. 참이면 이용약관 링크를 보이고, 가입 계약과 개인정보 처리의 확인 문구를 따로 체크한다.
   * 선택 항목의 동의는 개인정보 처리만이라 거짓이고 확인 문구가 하나다
   */
  account?: boolean;
  /** 보호자의 본인인증을 시작한다(까닭마다 API가 다르다) */
  start: (provider: string, statementVersion: string) => Promise<MemberIdentityStart>;
  /** 업체가 돌려준 값을 서버로 보낸다. 성공하면 다음 단계로 간다 */
  finish: (provider: string, response: Record<string, string>) => Promise<void>;
}

/** 확인 문구 하나: 메시지 키의 끝과 입력 칸의 이름 */
interface Statement {
  name: string;
  label:
    | 'kasl.member.guardian.statement'
    | 'kasl.member.guardian.statement.contract'
    | 'kasl.member.guardian.statement.privacy';
}

/** 가입 계약(민법 제5조)과 개인정보 처리의 동의는 구분해 받는다(개인정보 보호법 제22조 ①은 법정대리인의 동의도 같다) */
const ACCOUNT_STATEMENTS: readonly Statement[] = [
  { name: 'guardianStatementContract', label: 'kasl.member.guardian.statement.contract' },
  { name: 'guardianStatementPrivacy', label: 'kasl.member.guardian.statement.privacy' },
];

const CONSENT_STATEMENTS: readonly Statement[] = [
  { name: 'guardianStatement', label: 'kasl.member.guardian.statement' },
];

/**
 * 그 자리 보호자 동의 (개인정보 보호법 제22조의2, 시행령 제17조의2 ① 3호).
 * 보호자가 이 화면에서 법정대리인으로서 동의한다는 확인 문구를 모두 직접 체크하고 휴대폰 본인인증을 한다. 결과가 성인이어야 동의로 받는다.
 * 본인인증 창을 여는 일은 사이트의 업체 연동(`MemberOptions.verifyIdentity`)이 한다. 그 함수나 업체가 없으면 동의를 받을 수 없다고 알린다.
 * 가입, "만 14세 미만 확인됨" 계정의 되살리기, 만 14세가 되기 전의 새 동의가 함께 쓴다.
 */
export function GuardianConsentStep({
  context,
  providers,
  statementVersion,
  subject,
  account = false,
  start,
  finish,
}: GuardianConsentStepProps) {
  const { classNames, options } = context;
  const t = useMemberT();
  const locale = useLocale();
  const statements = account ? ACCOUNT_STATEMENTS : CONSENT_STATEMENTS;
  /** 체크한 문구와 체크하지 않아 오류를 보이는 문구(칸의 이름) */
  const [agreed, setAgreed] = useState<readonly string[]>([]);
  const [missing, setMissing] = useState<readonly string[]>([]);
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  // 보호자가 인증 창을 닫거나 취소했는지. 오류가 아니므로 상태 글로 알린다
  const [cancelled, setCancelled] = useState(false);
  // 체크하지 않고 누르면 오류를 보인 첫 체크 칸으로 초점을 옮긴다 (KWCAG 7.3.1)
  const boxes = useRef(new Map<string, HTMLElement | null>());
  const focusAfterRender = useFocusAfterRender();
  const verify = options.verifyIdentity;
  const ready = verify !== undefined && providers.length > 0;
  const consent = (provider: string) => {
    if (busy || verify === undefined) return;
    // 확인 문구는 보호자가 직접 체크한다: 체크하지 않으면 본인인증을 시작하지 않는다
    const unchecked = statements.map(({ name }) => name).filter((name) => !agreed.includes(name));
    const [first] = unchecked;
    if (first !== undefined) {
      setMissing(unchecked);
      focusAfterRender(() => boxes.current.get(first) ?? null);
      return;
    }
    setBusy(true);
    setFailure(null);
    setCancelled(false);
    // 누를 때마다 요청을 새로 시작한다: 결과는 그 요청에 묶여 10분 안에 한 번만 받는다
    start(provider, statementVersion)
      .then((started) => verify(started))
      .then((response) => {
        if (response !== null) return finish(provider, response);
        setCancelled(true);
        return undefined;
      })
      .catch((error: unknown) => {
        setFailure(error);
      })
      .finally(() => {
        setBusy(false);
      });
  };
  const failureText = verifyFailure(failure, t);
  return (
    <div className={classNames.fieldset} data-kasl-member-guardian-consent="">
      <div className={classNames.notice} data-kasl-member-guardian-terms="">
        <ToneIcon tone="info" />
        <div className={NOTICE_BODY_CLASS}>
          <p>{t('kasl.member.guardian.forGuardian')}</p>
          <p>{subject}</p>
          <p>{t('kasl.member.guardian.law')}</p>
          <p>{t('kasl.member.guardian.method')}</p>
          <p>{t('kasl.member.guardian.keep')}</p>
        </div>
      </div>
      {ready ? (
        <>
          {account && (
            <p>
              <TermsLink classNames={classNames}>{t('kasl.member.guardian.terms')}</TermsLink>
            </p>
          )}
          {statements.map(({ name, label }) => (
            <CheckRow
              key={name}
              label={t(label)}
              name={name}
              value={agreed.includes(name)}
              onChange={(value) => {
                setAgreed((current) =>
                  value ? [...current, name] : current.filter((checked) => checked !== name),
                );
                if (value) setMissing((current) => current.filter((item) => item !== name));
              }}
              error={
                missing.includes(name) ? t('kasl.member.guardian.statementRequired') : undefined
              }
              inputRef={(element) => {
                boxes.current.set(name, element);
              }}
              classNames={classNames}
              required
            />
          ))}
          {failureText === null ? (
            <FailureAlert error={failure} classNames={classNames} />
          ) : (
            <p role="alert" className={classNames.alert}>
              <ToneIcon tone="danger" />
              {failureText}
            </p>
          )}
          <p role="status" className={cancelled ? classNames.help : undefined}>
            {cancelled ? t('kasl.member.identity.cancelled') : ''}
          </p>
          <p className={classNames.actions}>
            {providers.map((provider) => (
              <button
                key={provider}
                type="button"
                className={classNames.button}
                aria-disabled={busy ? true : undefined}
                onClick={() => {
                  consent(provider);
                }}
              >
                {t('kasl.member.guardian.consent', {
                  provider: identityLabel(options, provider, locale),
                })}
              </button>
            ))}
          </p>
        </>
      ) : (
        <p className={classNames.notice} data-kasl-member-guardian-unavailable="">
          <ToneIcon tone="info" />
          {t('kasl.member.guardian.unavailable')}
        </p>
      )}
    </div>
  );
}
