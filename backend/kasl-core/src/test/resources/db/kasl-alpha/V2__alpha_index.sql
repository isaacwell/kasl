-- 트랜잭션 밖에서만 실행할 수 있는 문장. 파일에 이 문장만 두면 Flyway가 트랜잭션 없이 실행한다.
CREATE INDEX CONCURRENTLY alpha_item_zeta_id_ix ON kasl.alpha_item (zeta_id);
