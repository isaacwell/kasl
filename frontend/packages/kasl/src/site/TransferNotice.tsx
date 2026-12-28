import { Fragment, createElement } from 'react';
import type { PublicFormView } from '../api/types.ts';
import { useKaslT } from '../i18n/react.tsx';
import { ToneIcon } from '../ui/Alert.tsx';

/** 국외 이전 안내의 줄 하나마다의 이름과 값(개인정보 보호법 제28조의8 ②의 사항) */
const TRANSFER_ROWS = [
  ['kasl.publicForm.transfer.country', 'country'],
  ['kasl.publicForm.transfer.sentItems', 'sentItems'],
  ['kasl.publicForm.transfer.whenHow', 'whenHow'],
  ['kasl.publicForm.transfer.purpose', 'purpose'],
  ['kasl.publicForm.transfer.retention', 'retention'],
] as const;

export interface TransferNoticeClassNames {
  privacy?: string | undefined;
  privacyTitle?: string | undefined;
  privacyList?: string | undefined;
  privacyTerm?: string | undefined;
  privacyValue?: string | undefined;
  notice?: string | undefined;
}

/**
 * 국외 이전 안내: 시행 중인 처리방침에 적힌 이전 가운데 이 화면에서 입력한 정보에 닿는 것마다 한 묶음. 공개 양식(`PublicForm`)과
 * 연락처를 받는 신고 화면(`ReportForm`)이 함께 쓴다
 */
export function TransferNotice({
  id,
  transfer,
  lead,
  headingLevel,
  classNames,
}: {
  /** 안내 글의 id. 동의 체크박스가 설명으로 가리킬 때 준다 */
  id?: string;
  transfer: Omit<NonNullable<PublicFormView['transfer']>, 'consentRequired'>;
  /** 누가 무엇을 누구에게 보내는지 적은 첫 문장 */
  lead: string;
  headingLevel: 2 | 3 | 4;
  classNames: TransferNoticeClassNames;
}) {
  const t = useKaslT();
  return (
    <div className={classNames.privacy} data-kasl-form-transfer="">
      {createElement(
        `h${headingLevel}`,
        { className: classNames.privacyTitle },
        t('kasl.publicForm.transfer.title'),
      )}
      <div id={id} style={{ display: 'contents' }}>
        <p>{lead}</p>
        {transfer.items.map((item, index) => (
          <dl key={index} className={classNames.privacyList}>
            <dt className={classNames.privacyTerm}>{t('kasl.publicForm.transfer.recipient')}</dt>
            <dd className={classNames.privacyValue}>{`${item.recipient} (${item.contact})`}</dd>
            {TRANSFER_ROWS.map(([label, name]) => (
              <Fragment key={name}>
                <dt className={classNames.privacyTerm}>{t(label)}</dt>
                <dd className={classNames.privacyValue}>{item[name]}</dd>
              </Fragment>
            ))}
          </dl>
        ))}
        <p className={classNames.notice}>
          <ToneIcon tone="info" />
          {transfer.refusal}
        </p>
      </div>
    </div>
  );
}
