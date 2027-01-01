-- kasl:compatible-with-previous-app: V2가 추가한 제약을 확인만 한다. 읽기와 쓰기를 차단하지 않고 이전 앱이 저장한 행은 새 열이 비어 있어 통과한다
-- V2가 더한 제약을 이미 있는 유출 사고에 대해 확인한다. 읽기와 쓰기를 차단하지 않는다.
ALTER TABLE kasl.privacy_incident VALIDATE CONSTRAINT privacy_incident_intrusion_incident_id_fkey;
ALTER TABLE kasl.privacy_incident VALIDATE CONSTRAINT privacy_incident_intrusion_link_ck;
