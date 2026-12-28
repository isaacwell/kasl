import { NOTICE_BODY_CLASS, ToneIcon } from '../ui/Alert.tsx';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { useMemberT } from './messages/index.ts';
import type { MemberClassNames } from './parts.tsx';

/**
 * 만 14세 미만 가입에서 아동의 정보를 받기 전에 두는 아동 안내 (법 제22조의2 ③, 표준 개인정보 보호지침 제13조 ①):
 * 사이트(처리자)의 이름과 연락처, 보호자가 먼저 동의해야 한다는 것과 그 방법, 동의 전에는 아동의 정보를 받지 않는다는 것을 쉬운 말로 알린다.
 * 끝에 아동용 개인정보 안내(`/privacy/children`)로 가는 링크를 둔다.
 * 가입 화면이 "만 14세 미만"을 고르면 보호자 동의 단계 앞에 이 부품을 그린다(`MemberOptions.guardianNotice`).
 */
export function GuardianNotice({
  siteName,
  contact,
  childPrivacyPath = '/privacy/children',
  classNames = {},
}: {
  /** 사이트(개인정보처리자)의 이름 */
  siteName: string;
  /** 문의할 연락처(전화번호나 이메일) */
  contact: string;
  /** 아동용 개인정보 안내의 주소(언어 접두어 제외). 기본 `/privacy/children`(headless `CHILD_PRIVACY_PATH`) */
  childPrivacyPath?: string;
  classNames?: MemberClassNames;
}) {
  const t = useMemberT();
  const to = useLocalePath();
  return (
    <div className={classNames.notice} data-kasl-guardian-notice="">
      <ToneIcon tone="info" />
      <div className={NOTICE_BODY_CLASS}>
        <p>{t('kasl.member.guardian.childNotice.who', { site: siteName, contact })}</p>
        <p>{t('kasl.member.guardian.childNotice.why')}</p>
        <p>{t('kasl.member.guardian.childNotice.use')}</p>
        <p>{t('kasl.member.guardian.childNotice.later')}</p>
        <p>
          <NewWindowLink href={to(childPrivacyPath)} className={classNames.link}>
            {t('kasl.member.guardian.childNotice.guide')}
          </NewWindowLink>
        </p>
      </div>
    </div>
  );
}
