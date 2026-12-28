import { EXPOSURE_CONFIRM_HEADER, EXPOSURE_WARNING, type RequestOptions } from './client.ts';
import { isApiError } from './errors.ts';

/** 노출 후보의 종류 (`ExposureKind`) */
export const EXPOSURE_KINDS = [
  'RESIDENT_NUMBER',
  'FOREIGNER_NUMBER',
  'PASSPORT_NUMBER',
  'DRIVER_LICENSE',
  'CARD_NUMBER',
  'ACCOUNT_NUMBER',
  'PHONE',
  'EMAIL',
] as const;
export type ExposureKindName = (typeof EXPOSURE_KINDS)[number];

/** 등급: 확실, 의심 (`ExposureGrade`) */
export const EXPOSURE_GRADES = ['CERTAIN', 'SUSPECT'] as const;
export type ExposureGradeName = (typeof EXPOSURE_GRADES)[number];

/** 422 `exposure-warning`의 찾은 것 하나. 찾은 값 자체는 서버가 보내지 않는다 */
export interface ExposureWarningFinding {
  /** 찾은 자리(`title`, `body` 등) */
  field: string;
  kind: ExposureKindName;
  grade: ExposureGradeName;
  count: number;
  /** 같은 종류가 여러 줄에 되풀이된 명단으로 보인다 */
  list: boolean;
}

/**
 * 저장 요청의 오류가 개인정보 노출 경고(422 `exposure-warning`)면 찾은 것들을, 아니면 `null`을 돌려준다.
 * 모양이 다른 항목은 버린다(서버가 새 종류를 더해도 화면이 깨지지 않게).
 */
export function exposureFindings(error: unknown): ExposureWarningFinding[] | null {
  if (!isApiError(error) || error.status !== 422 || error.code !== EXPOSURE_WARNING) return null;
  const raw = error.problem['findings'];
  if (!Array.isArray(raw)) return [];
  return raw.flatMap((item: unknown): ExposureWarningFinding[] => {
    if (typeof item !== 'object' || item === null) return [];
    const { field, kind, grade, count, list } = item as Record<string, unknown>;
    if (
      typeof field !== 'string' ||
      !EXPOSURE_KINDS.includes(kind as ExposureKindName) ||
      !EXPOSURE_GRADES.includes(grade as ExposureGradeName) ||
      typeof count !== 'number'
    ) {
      return [];
    }
    return [
      {
        field,
        kind: kind as ExposureKindName,
        grade: grade as ExposureGradeName,
        count,
        list: list === true,
      },
    ];
  });
}

/**
 * 경고를 보고 [그대로 저장]·[그대로 등록]을 고른 뒤 다시 보낼 요청 옵션: 확인 헤더를 더한다.
 * 관리자 앱은 API 클라이언트의 처리기(`exposureWarning`)가 이것을 대신하고, 공개 화면(회원 글 등)의 폼은 직접 붙인다.
 */
export function withExposureConfirmed(options: RequestOptions = {}): RequestOptions {
  return { ...options, headers: { ...options.headers, [EXPOSURE_CONFIRM_HEADER]: 'true' } };
}
