import { useCallback, useEffect, useRef, useState } from 'react';
import { exposureFindings } from '../../api/exposure.ts';
import { ConfirmDialog } from '../AdminDialog.tsx';
import { useAuth } from '../auth/AuthProvider.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import type { ExposureFinding } from './exposure-api.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';

const FIELD_KEYS: Readonly<
  Record<string, 'kasl.exposure.field.title' | 'kasl.exposure.field.body'>
> = {
  title: 'kasl.exposure.field.title',
  body: 'kasl.exposure.field.body',
};

/** 찾은 것 하나를 "본문: 주민등록번호 1건(확실)"으로 적는 함수. 찾은 값 자체는 서버가 보내지 않는다 */
export function useFindingText(): (finding: ExposureFinding) => string {
  const t = useKaslAdminT();
  return useCallback(
    (finding: ExposureFinding) => {
      const fieldKey = FIELD_KEYS[finding.field];
      const args = {
        field: fieldKey === undefined ? finding.field : t(fieldKey),
        kind: t(`kasl.exposure.kind.${finding.kind}`),
        count: finding.count,
        grade: t(`kasl.exposure.grade.${finding.grade}`),
      };
      return finding.list
        ? t('kasl.exposure.finding.list', args)
        : t('kasl.exposure.finding', args);
    },
    [t],
  );
}

interface Pending {
  findings: ExposureFinding[];
  resolve: (proceed: boolean) => void;
}

/**
 * 글을 저장할 때의 개인정보 노출 경고. API 클라이언트의 `exposureWarning` 처리기로 등록돼, 어느 편집 화면의 저장이든
 * 서버가 422 `exposure-warning`을 내면 찾은 종류·등급·건수를 보이고 [수정](처음 초점)과 [그대로 저장]을 묻는다.
 * [그대로 저장]이면 클라이언트가 확인 헤더를 붙여 같은 요청을 다시 보내고, 서버는 그 사실을 감사 로그와 점검 목록에 남긴다.
 * [수정]이면 원래 오류가 화면으로 가고, 편집 화면은 입력한 내용을 그대로 둔다.
 */
export function ExposureWarning() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const { client } = useAuth();
  const findingText = useFindingText();
  const [pending, setPending] = useState<Pending | null>(null);
  const current = useRef<Pending | null>(null);

  useEffect(
    () =>
      client.use({
        exposureWarning: (error) =>
          new Promise<boolean>((resolve) => {
            // 앞의 경고가 아직 열려 있으면 그것은 [수정]으로 닫는다
            current.current?.resolve(false);
            const next = { findings: exposureFindings(error) ?? [], resolve };
            current.current = next;
            setPending(next);
          }),
      }),
    [client],
  );

  const finish = (proceed: boolean) => {
    current.current?.resolve(proceed);
    current.current = null;
    setPending(null);
  };

  return (
    <ConfirmDialog
      open={pending !== null}
      title={t('kasl.exposure.warning.title')}
      description={
        <>
          <HelpParagraph
            subject={t('kasl.exposure.title')}
            moreHelp={t('kasl.exposure.warning.body.more')}
            basis={lawBasis(
              'pipa',
              t('kasl.exposure.warning.body.basis.article'),
              t('kasl.exposure.warning.body.basis.summary'),
            )}
          >
            {t('kasl.exposure.warning.body')}
          </HelpParagraph>
          <ul className="mt-2 list-disc ps-5">
            {(pending?.findings ?? []).map((finding) => (
              <li key={`${finding.field}-${finding.kind}-${finding.grade}`}>
                {findingText(finding)}
              </li>
            ))}
          </ul>
        </>
      }
      cancelLabel={t('kasl.exposure.warning.fix')}
      confirmLabel={t('kasl.exposure.warning.proceed')}
      onConfirm={() => {
        finish(true);
      }}
      onCancel={() => {
        finish(false);
      }}
    />
  );
}
