import { copyText } from '../copy-text.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { Alert } from '../../ui/Alert.tsx';
import { CheckboxField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { Notice } from '../Notice.tsx';

/** 인쇄할 때 이 표시가 있는 영역만 찍는다 (`styles/admin.css`의 인쇄 규칙) */
const PRINT_ROOT_ATTRIBUTE = 'data-kasl-print';

export interface RecoveryCodeListProps {
  /** 방금 발급한 복구 코드. 화면은 어디에도 저장하지 않는다 */
  codes: readonly string[];
}

/**
 * 복구 코드를 **한 번만** 보이는 상자. 설정 완료 화면, 복구 완료 화면, 재발급 화면이 함께 쓴다.
 *
 * 인쇄하면 코드와 안내만 나온다: 이 상자가 화면에 있는 동안 `<html>`에 표시를 붙이고, 인쇄 스타일이 상자 밖을 모두 감춘다.
 * 복사는 사용자가 누른 때만 클립보드에 쓴다. 결과(복사함, 실패하면 직접 선택해 복사하라는 안내)는 버튼 아래 알림 상자로
 * 보이고 화면 낭독기에도 읽힌다.
 */
export function RecoveryCodeList({ codes }: RecoveryCodeListProps) {
  const t = useKaslAdminT();
  // 복사 결과. 화면에 글로 보이고(성공·실패 색조 이름과 아이콘이 함께 붙는다) 알림 영역으로 읽힌다
  const [copy, setCopy] = useState<{ ok?: boolean; attempt: number }>({ attempt: 0 });

  useEffect(() => {
    const root = document.documentElement;
    root.setAttribute(PRINT_ROOT_ATTRIBUTE, '');
    return () => {
      root.removeAttribute(PRINT_ROOT_ATTRIBUTE);
    };
  }, []);

  return (
    <section
      data-kasl-print-area=""
      aria-label={t('kasl.setup.codes.title')}
      className="border-line-strong rounded-card flex flex-col gap-3 border p-4"
    >
      <h3 className="text-lg font-bold">{t('kasl.setup.codes.title')}</h3>
      <Notice tone="warning">{t('kasl.setup.codes.body')}</Notice>
      <ul className="grid grid-cols-1 gap-x-6 gap-y-1 sm:grid-cols-2 print:grid-cols-2">
        {codes.map((code) => (
          <li key={code}>
            <code className="font-mono text-lg">{code}</code>
          </li>
        ))}
      </ul>
      <p className="text-text-muted">{t('kasl.setup.codes.usage')}</p>
      <div className="flex flex-wrap gap-2 print:hidden">
        <Button
          onClick={() => {
            window.print();
          }}
        >
          {t('kasl.setup.codes.print')}
        </Button>
        <Button
          onClick={() => {
            void copyText(codes.join('\n')).then((ok) => {
              setCopy((current) => ({ ok, attempt: current.attempt + 1 }));
            });
          }}
        >
          {t('kasl.setup.codes.copy')}
        </Button>
      </div>
      {copy.ok !== undefined && (
        <div className="print:hidden">
          {/* 누를 때마다 새로 그려 같은 결과도 다시 읽힌다(Alert는 같은 글을 한 번만 알린다) */}
          <Alert key={copy.attempt} tone={copy.ok ? 'success' : 'danger'}>
            {copy.ok
              ? t('kasl.setup.codes.copied', { count: codes.length })
              : t('kasl.setup.codes.copyFailed')}
          </Alert>
        </div>
      )}
    </section>
  );
}

export interface CodesSavedGateProps {
  /** 체크한 뒤 버튼이 옮겨 갈 주소 */
  to: string;
  /** 버튼 글자 */
  label: string;
}

/**
 * "복구 코드를 보관했습니다" 체크와 다음 화면으로 가는 버튼. 설정 완료·복구 완료 화면이 복구 코드 상자 뒤에 둔다.
 *
 * 체크하기 전의 버튼은 `aria-disabled`로 남아 초점을 받고(`disabled`는 왜 못 누르는지 알 수 없다), 누르면 체크 칸에
 * 이유를 오류로 붙이고 초점을 그 칸으로 옮긴다. 화면을 떠나면 코드를 다시 볼 수 없으므로 보관을 한 번 더 확인한다.
 */
export function CodesSavedGate({ to, label }: CodesSavedGateProps) {
  const t = useKaslAdminT();
  const navigate = useNavigate();
  const [saved, setSaved] = useState(false);
  const [error, setError] = useState<string | undefined>(undefined);
  const checkRef = useRef<HTMLInputElement>(null);
  return (
    <div className="flex flex-col items-start gap-3 print:hidden">
      <CheckboxField
        label={t('kasl.setup.codes.saved')}
        value={saved}
        error={error}
        inputRef={checkRef}
        onChange={(next) => {
          setSaved(next);
          if (next) setError(undefined);
        }}
      />
      <Button
        variant="primary"
        aria-disabled={saved ? undefined : true}
        onClick={() => {
          if (saved) {
            void navigate(to);
            return;
          }
          setError(t('kasl.setup.codes.savedRequired'));
          if (checkRef.current !== null) focusByCode(checkRef.current);
        }}
      >
        {label}
      </Button>
    </div>
  );
}
