import { type SyntheticEvent, useId, useLayoutEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { isConflict, isPolicyDraftIncomplete } from '../../api/errors.ts';
import type { PolicyDocumentDetail, PolicySectionsView } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { AdminDialog } from '../AdminDialog.tsx';
import { RadioGroupField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { PolicyDiffBox } from './PolicyDraftSections.tsx';
import { policySectionsPath, useSiteApi } from './site-api.ts';

export interface PolicyApplyDialogProps {
  /** 답을 넣을 초안. 편집기에 이미 내용이 있다. 없으면 닫혀 있다 */
  draft: PolicyDocumentDetail | null;
  onClose: () => void;
  /** 본문을 답으로 만든 초안으로 바꾼 뒤 */
  onComposed: (draft: PolicyDocumentDetail) => void;
}

/**
 * 저장한 답을 내용이 있는 초안에 넣는 방법을 고르는 대화상자. 답은 이미 저장돼 있어 닫아도 잃지 않는다.
 *
 * - 전체 변경: 같은 대화상자의 내용이 차이표로 바뀐다(대화상자를 겹쳐 띄우지 않는다). 새 제목으로 초점을 옮긴다.
 * - 바뀌는 항목만: 도우미를 떠나 항목을 고르는 화면(`PolicySectionsPage`)으로 간다.
 * - 실패는 열린 대화상자 안에 보인다(`useShowFailure`).
 */
export function PolicyApplyDialog({ draft, onClose, onComposed }: PolicyApplyDialogProps) {
  // 열 때마다 처음부터 고른다
  return draft === null ? null : (
    <OpenDialog key={draft.lockVersion} draft={draft} onClose={onClose} onComposed={onComposed} />
  );
}

function OpenDialog({
  draft,
  onClose,
  onComposed,
}: PolicyApplyDialogProps & { draft: PolicyDocumentDetail }) {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const navigate = useNavigate();
  const showFailure = useShowFailure();
  const formId = useId();
  const titleRef = useRef<HTMLHeadingElement>(null);
  const radioRef = useRef<HTMLInputElement>(null);
  const [mode, setMode] = useState('');
  const [error, setError] = useState<string | undefined>(undefined);
  /** 전체 변경의 차이. 있으면 차이를 확인하는 단계다 */
  const [whole, setWhole] = useState<PolicySectionsView | null>(null);
  const [busy, setBusy] = useState(false);
  const reviewing = whole !== null;

  // 내용이 바뀌면 새 제목으로 초점을 옮긴다(누른 버튼은 사라졌다). 처음 열 때는 대화상자가 첫 초점을 정한다
  const lastReviewing = useRef(reviewing);
  useLayoutEffect(() => {
    if (lastReviewing.current === reviewing) return;
    lastReviewing.current = reviewing;
    if (titleRef.current !== null) focusByCode(titleRef.current);
  }, [reviewing]);

  const close = () => {
    if (!busy) onClose();
  };

  const next = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    if (mode === '') {
      setError(t('kasl.policy.apply.mode.required'));
      if (radioRef.current !== null) focusByCode(radioRef.current);
      return;
    }
    if (mode === 'sections') {
      void navigate(policySectionsPath(draft.id, draft.kind));
      return;
    }
    setBusy(true);
    api
      .policySections(draft.id)
      .then(setWhole, (cause: unknown) => {
        showFailure(cause);
      })
      .finally(() => {
        setBusy(false);
      });
  };

  const compose = () => {
    if (busy || whole === null) return;
    setBusy(true);
    api
      .composePolicy(draft.id, { lockVersion: whole.lockVersion })
      .then(onComposed, async (cause: unknown) => {
        if (!isConflict(cause) || isPolicyDraftIncomplete(cause)) {
          showFailure(cause);
          return;
        }
        // 그사이 다른 관리자가 고쳤다. 지금 본문과의 차이를 다시 보이고 다시 누를 수 있게 한다
        const latest = await api.policySections(draft.id).catch(() => null);
        if (latest !== null) setWhole(latest);
        showFailure(cause, { reloaded: latest !== null });
      })
      .finally(() => {
        setBusy(false);
      });
  };

  const same = whole !== null && whole.renderedHtml === whole.regeneratedHtml;
  const busyProps = { 'aria-disabled': busy ? true : undefined };
  return (
    <AdminDialog
      open
      onClose={close}
      title={t(reviewing ? 'kasl.policy.apply.confirm.title' : 'kasl.policy.apply.title')}
      titleRef={titleRef}
      initialFocus={radioRef}
      description={t(
        !reviewing
          ? 'kasl.policy.apply.help'
          : same
            ? 'kasl.policy.apply.noChange'
            : 'kasl.policy.apply.confirm.body',
      )}
      footer={
        <>
          <Button {...busyProps} onClick={close}>
            {t('kasl.confirm.cancel')}
          </Button>
          {reviewing ? (
            <div className="flex flex-wrap gap-3">
              <Button
                {...busyProps}
                onClick={() => {
                  if (!busy) setWhole(null);
                }}
              >
                {t('kasl.policy.apply.back')}
              </Button>
              {!same && (
                <Button variant="primary" {...busyProps} onClick={compose}>
                  {t('kasl.policy.apply.confirm.action')}
                </Button>
              )}
            </div>
          ) : (
            <Button type="submit" form={formId} variant="primary" {...busyProps}>
              {t('kasl.policy.apply.next')}
            </Button>
          )}
        </>
      }
    >
      {whole === null ? (
        <form id={formId} noValidate onSubmit={next}>
          <RadioGroupField
            label={t('kasl.policy.apply.mode')}
            name={`${formId}-mode`}
            required
            value={mode}
            error={error}
            inputRef={radioRef}
            options={[
              {
                value: 'whole',
                label: t('kasl.policy.apply.whole'),
                help: t('kasl.policy.apply.whole.help'),
              },
              {
                value: 'sections',
                label: t('kasl.policy.apply.sections'),
                help: t('kasl.policy.apply.sections.help'),
              },
            ]}
            onChange={(value) => {
              setMode(value);
              setError(undefined);
            }}
          />
        </form>
      ) : (
        !same && (
          <PolicyDiffBox
            before={whole.renderedHtml}
            after={whole.regeneratedHtml}
            caption={t('kasl.policy.apply.diff.caption')}
          />
        )
      )}
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
    </AdminDialog>
  );
}
