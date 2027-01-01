package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.payment.StoredCredential;
import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.security.SealedColumn;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/** 정기 결제에 사용하는 결제 수단의 식별값의 암호화. 저장하는 쪽과 결제에 사용하는 쪽이 같은 키와 자리를 사용한다. */
public class CredentialSeal {

    private static final String TABLE = "kasl.commerce_payment_credential";

    private static final String COLUMN = "sealed_value";

    private final Sealer sealer;

    /**
     * @param keys
     *            서버 키
     */
    public CredentialSeal(ServerKeys keys) {
        this.sealer = new Sealer(keys, "kasl.commerce.credential", TABLE + "." + COLUMN);
    }

    /** 저장할 값으로 암호화한다. 다른 행에 옮긴 값은 풀리지 않는다. */
    public String seal(long credentialId, StoredCredential credential) {
        return sealer.seal(TABLE + "." + COLUMN, context(credentialId), credential.value());
    }

    /** 저장된 값을 푼다. 마스터 키가 없거나 값이 손상되었으면 비어 있다. */
    public Optional<StoredCredential> open(long credentialId, String sealed) {
        return sealer.open(context(credentialId), sealed)
                .map(StoredCredential::of);
    }

    /** 마스터 키를 변경했을 때 다시 암호화할 대상. */
    public RekeyTarget rekeyTarget(JdbcClient jdbcClient, PlatformTransactionManager transactionManager) {
        return SealedColumn.of(sealer, "kasl.commerce.rekey.credential")
                .column(TABLE, COLUMN)
                .context(row -> context(row.get("id")))
                .build(jdbcClient, transactionManager);
    }

    private static String context(@Nullable Object credentialId) {
        return "commerce-credential:" + credentialId;
    }
}
