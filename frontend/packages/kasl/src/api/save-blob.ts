/** 내려받은 파일을 브라우저의 저장으로 넘긴다. 임시 링크를 눌렀다가 바로 지운다 */
export function saveBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.hidden = true;
  document.body.append(link);
  link.click();
  link.remove();
  // 저장이 시작된 뒤에 주소를 거둔다
  setTimeout(() => {
    URL.revokeObjectURL(url);
  }, 1000);
}
