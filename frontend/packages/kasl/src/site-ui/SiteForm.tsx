import type { PublicFormView } from '../api/types.ts';
import { apiQuery, isLoadFailed } from '../api/query.ts';
import { PublicForm, publicFormUrl } from '../site/PublicForm.tsx';
import { useApiUrl } from '../routing/RouterShell.tsx';
import {
  alertClass,
  checkClass,
  fieldClassNames,
  noticeBoxClass,
  selectClassNames,
  successClass,
} from './classes.ts';
import { useQuery } from '@tanstack/react-query';
import {
  LoadFailed,
  Loading,
  primaryButtonClass,
  inputClass,
  standaloneLinkClass,
  subtleButtonClass,
} from './parts.tsx';

export interface SiteFormProps {
  /** 백엔드에 등록한 폼의 이름 (`PublicForm.builder("contact", …)`) */
  formKey: string;
}

/**
 * 공개 폼의 모양 (문의, 신청 등). 항목과 개인정보 안내·동의는 코어의 `PublicForm`이 서버의 폼 정의대로 그리고,
 * 여기서는 정의를 받아 오고 클래스만 입힌다. 폼을 더하려면 백엔드에 폼을 정의하고 화면에 `<SiteForm formKey="…">`를 놓는다.
 *
 * 디자인을 바꿀 때 지킬 것: 레이블은 보이는 글자로, 필수 표시는 글자로, 오류는 칸 옆에 둔다.
 * 동의 체크박스와 국외 이전 안내, 동의하지 않을 때의 다른 연락 방법은 코어가 넣으므로 지우지 않는다.
 */
export function SiteForm({ formKey }: SiteFormProps) {
  const apiUrl = useApiUrl();
  const definition = useQuery(apiQuery<PublicFormView>(apiUrl(publicFormUrl(formKey))));

  if (definition.isPending) return <Loading />;
  if (isLoadFailed(definition)) return <LoadFailed onRetry={() => void definition.refetch()} />;
  return (
    <PublicForm
      form={definition.data}
      classNames={{
        // 칸 배치는 관리자 폼과 같다: 레이블 굵기 600, 칸 사이 28px, 폼 폭 48rem까지
        ...fieldClassNames,
        input: inputClass,
        ...selectClassNames,
        checkRow: 'flex items-start gap-2',
        // 직접 그린 체크박스: 24×24px (6.1.3), 마우스 판
        checkbox: checkClass,
        checkLabel: 'min-w-0',
        privacy: 'border-line bg-surface-raised rounded-card flex flex-col gap-2 border p-4',
        privacyTitle: 'text-xl font-bold',
        privacyList: 'flex flex-col',
        privacyTerm: 'font-bold',
        privacyValue: 'mb-2',
        notice: noticeBoxClass,
        policyLink: `${standaloneLinkClass} font-bold`,
        submit: `${primaryButtonClass} self-start`,
        submitError: alertClass,
        done: `${successClass} max-w-prose`,
        doneTitle: 'text-2xl font-bold',
        doneAgain: subtleButtonClass,
      }}
    />
  );
}
