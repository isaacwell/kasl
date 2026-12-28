import type { ReactNode } from 'react';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';

/** 수탁자 질문과, 내부 관리계획의 운영 위탁 질문 */
export const TRUSTEES = 'trustees';
/** 아동용 안내의 수탁자 질문. 처리방침의 답으로 미리 채우지만 답은 따로다 */
export const CHILD_TRUSTEES = 'child-trustees';
export const PLAN_AGENCY = 'plan-agency';

/**
 * 수탁자는 없다고 하고 홈페이지 운영은 맡겼다고 답했는지(서버 `InternalPlanQuestionsB.agencyMismatch`와 같은 판정). 이대로면 처리방침과
 * 내부 관리계획이 서로 다르게 쓴다
 */
export const isAgencyMismatch = (trustees: unknown, agency: unknown) =>
  trustees === 'none' && agency === 'agency';

/**
 * 두 답이 어긋난다는 경고. 어느 쪽이 틀렸는지는 관리자만 알므로 두 경우를 모두 적고 각각의 질문으로 보낸다. 운영 업체를 수탁자로 대신
 * 적지는 않는다
 */
export function PolicyAgencyMismatchNotice({
  child,
  trustees,
  agency,
}: {
  /** 아동용 안내인지: 어느 문서와 어느 질문이 어긋나는지가 다르다 */
  child: boolean;
  /** 수탁자 질문으로 가는 링크나 버튼 */
  trustees: ReactNode;
  /** 운영 위탁 질문으로 가는 링크나 버튼 */
  agency: ReactNode;
}) {
  const t = useKaslAdminT();
  return (
    <Notice tone="warning" title={t('kasl.policy.questions.agencyMismatch.title')}>
      <div className="flex flex-col gap-2" data-kasl-policy-agency-mismatch="">
        <p>
          {t(
            child
              ? 'kasl.policy.questions.agencyMismatch.child.body'
              : 'kasl.policy.questions.agencyMismatch.body',
          )}
        </p>
        <ul className="flex list-disc flex-col gap-2 ps-5">
          <li>
            {t(
              child
                ? 'kasl.policy.questions.agencyMismatch.child.outsourced'
                : 'kasl.policy.questions.agencyMismatch.outsourced',
            )}{' '}
            {trustees}
          </li>
          <li>
            {t('kasl.policy.questions.agencyMismatch.own')} {agency}
          </li>
        </ul>
      </div>
    </Notice>
  );
}
