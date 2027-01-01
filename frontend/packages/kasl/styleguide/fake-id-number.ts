import { fieldError } from './fake-http.ts';

/** 확인한 방법처럼 신분증의 번호를 적으면 안 되는 칸(서버의 `ExposureDetector.refuseIdNumber`를 흉내 낸다) */
export function refuseIdNumber(field: string, value: string | null): void {
  if (value !== null && /\d{6}(?: ?- ?| )?[1-8]\d{6}/.test(value)) {
    throw fieldError(
      field,
      '주민등록번호, 여권번호 등 신분증의 번호나 카드번호로 보이는 값이 있습니다. 번호를 삭제하고 방법만 입력해 주세요. 접수 번호처럼 신분증이나 카드와 관계없는 번호이면 세 자리씩 띄어 입력해 주세요(예: S 202 612 25).',
    );
  }
}
