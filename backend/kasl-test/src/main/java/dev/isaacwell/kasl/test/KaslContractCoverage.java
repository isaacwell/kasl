package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.exposure.ExposureSource;
import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider;
import dev.isaacwell.kasl.moderation.ReportEditPolicy;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.MethodMetadata;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.objenesis.SpringObjenesis;
import org.springframework.util.ClassUtils;

/**
 * 사이트가 등록한 확장마다 그 계약 테스트가 있는지 본다. 사이트의 시작 계약 테스트({@link SiteStartupTest})가 부른다.
 *
 * <ul>
 * <li>자동 삭제 보류의 종류({@link RetentionHoldType} 빈): 사본을 내주는 쪽({@code HoldSnapshotSource})은 종류를 만들 때 필수 인자라 빠뜨리면 컴파일되지 않는다.
 * 그 사본이 등록 순간의 내용을 담고, 고치고 지운 뒤에도 남는지는 {@link HoldSnapshotContractTest}의 하위 클래스가 확인한다. 하위 클래스가 없으면 실패한다.
 * <li>신고를 받는 종류({@code ReportTarget} 빈, 신고 모듈이 있을 때) 가운데 {@code editPolicy()}가 {@code guarded()}인 것: 고치는 경로가 모두 처리 중인
 * 신고를 확인하는지는 {@link ReportEditContractTest}의 하위 클래스가 확인한다. 하위 클래스가 없으면 실패한다.
 * <li>거래 기록({@link TradeRecordSource} 빈, 물건이나 유료 서비스를 파는 사이트): 탈퇴할 때 분리되고 기간이 지나면 지워지는지는
 * {@link TradeRecordContractTest}의 하위 클래스가 확인한다. 구매자 정보가 없는 표시·광고 기록(담는 종류가 {@code ADVERTISEMENT}뿐이고 개인정보 항목이 없는 것)은
 * {@link AdvertisementRecordContractTest}의 하위 클래스도 된다. 둘 다 없으면 실패한다. 하위 클래스의 {@code sourceKey()}로 맞춘다.
 * <li>회원이 편집기로 쓰는 본문({@code withMemberBody}를 붙인 {@link FileOwnerType} 빈): 정화한 본문만 저장하고 내보내는지는
 * {@link MemberBodyContractTest}의 하위 클래스가 확인한다. 하위 클래스가 없으면 실패한다. 하위 클래스의 {@code ownerType()}으로 맞춘다.
 * <li>비회원에게 공개하는 회원 글(위의 본문 가운데 같은 이름의 {@code ReportTarget}이 {@code ContentVisibility.publicContent()}인 것): 글을 숨기는 모든
 * 경로가 이미지 주소까지 차단하는지는 {@link MemberPublicContentContractTest}의 하위 클래스가 확인한다. 하위 클래스가 없으면 실패한다. 하위 클래스의
 * {@code ownerType()}으로 맞춘다.
 * <li>개인정보 노출 점검에 글을 내주는 종류({@link ExposureSource} 빈): 숨긴 글의 자리에 숨긴 사실만 남기고 내용을 내보내지 않는지는
 * {@link ExposureHiddenContractTest}의 하위 클래스가 확인한다. 하위 클래스가 없으면 실패한다.
 * <li>정보주체의 종류({@link DataSubjectKind} 빈): 기록을 맞게 찾고 세고 파기를 알리는지는 {@link DataSubjectKindContractTest}의 하위 클래스가 확인한다. 하위
 * 클래스가 없으면 실패한다. 하위 클래스의 {@code kindType()}으로 맞춘다.
 * <li>외부 서버가 호출하는 주소({@code @InboundCall}): 변조, 재전송, 중복, 실패한 뒤의 재처리를 {@link InboundCallContractTest}의 하위 클래스가 확인한다. 업체의
 * 조회 API로 확인하는 방식이면 {@link InboundLookupContractTest}의 하위 클래스다. 하위 클래스가 없으면 실패한다. 하위 클래스의 {@code caller()}로 맞춘다.
 * <li>결제대행 업체의 구현({@code PaymentProvider} 빈, 주문·결제 모듈이 있을 때): 중복 요청, 금액 변경, 응답 유실, 환급을
 * {@link PaymentProviderContractTest}의 하위 클래스가 확인한다. 정기 결제를 지원하는 구현({@code RecurringPaymentProvider})은
 * {@link RecurringPaymentProviderContractTest}의 하위 클래스도 있어야 한다. 하위 클래스의 {@code providerKey()}로 맞춘다. 설정에서 선택하지 않은 구현도
 * 본다: 저장된 결제의 조회와 환급에 사용하고, 개발 환경의 설정에는 보통 모의 결제를 지정하기 때문이다.
 * </ul>
 *
 * <p>
 * 코어와 KASL 모듈(패키지 {@code dev.isaacwell.kasl.})이 등록한 것은 그 모듈의 테스트가 확인하므로 보지 않는다. 하위 클래스는 사이트 앱의 패키지(와 확장을 선언한 클래스의 패키지)
 * 아래의 테스트 클래스에서 찾고, 하위 클래스의 {@code targetType()}이 돌려주는 종류 이름으로 맞춘다. 추상 클래스는 세지 않는다(돌지 않는다).
 */
public final class KaslContractCoverage {

    private static final String FRAMEWORK_PACKAGE = "dev.isaacwell.kasl.";

    private static final String REPORT_TARGET = "dev.isaacwell.kasl.moderation.ReportTarget";

    private static final String PAYMENT_PROVIDER = "dev.isaacwell.kasl.commerce.payment.PaymentProvider";

    private KaslContractCoverage() {
    }

    /**
     * 계약 테스트가 없는 확장을 설명하는 문장들. 없으면 빈 목록.
     *
     * @param context
     *            사이트 앱을 띄운 테스트의 앱 컨텍스트
     */
    public static List<String> findProblems(ApplicationContext context) {
        Map<String, String> holdTypes = siteHoldTypes(context);
        Map<String, String> reportTypes = ClassUtils.isPresent(REPORT_TARGET, context.getClassLoader())
                ? ModerationTargets.guardedSiteTypes(context)
                : Map.of();
        Map<String, String> tradeRecords = siteTradeRecords(context);
        Map<String, String> memberBodies = siteMemberBodies(context);
        Map<String, String> publicBodies = new TreeMap<>(memberBodies);
        publicBodies.keySet()
                .retainAll(ClassUtils.isPresent(REPORT_TARGET, context.getClassLoader())
                        ? ModerationTargets.publicTypes(context)
                        : Set.of());
        Map<String, String> exposures = siteExposureSources(context);
        Map<String, String> subjects = siteDataSubjectKinds(context);
        Map<String, String> signedCalls = siteInboundCalls(context, false);
        Map<String, String> lookupCalls = siteInboundCalls(context, true);
        boolean commerce = ClassUtils.isPresent(PAYMENT_PROVIDER, context.getClassLoader());
        Map<String, String> payments = commerce ? PaymentProviders.siteProviders(context, false) : Map.of();
        Map<String, String> recurringPayments = commerce ? PaymentProviders.siteProviders(context, true) : Map.of();
        if (payments.isEmpty() && signedCalls.isEmpty() && lookupCalls.isEmpty() && holdTypes.isEmpty()
                && reportTypes.isEmpty()
                && tradeRecords.isEmpty() && memberBodies.isEmpty()
                && exposures.isEmpty() && subjects.isEmpty()) {
            return List.of();
        }
        Set<String> packages = new LinkedHashSet<>();
        if (context instanceof ConfigurableApplicationContext configurable && AutoConfigurationPackages.has(
                configurable.getBeanFactory())) {
            packages.addAll(AutoConfigurationPackages.get(configurable.getBeanFactory()));
        }
        for (String owner : holdTypes.values()) {
            packages.add(ClassUtils.getPackageName(owner));
        }
        for (String owner : reportTypes.values()) {
            packages.add(ClassUtils.getPackageName(owner));
        }
        for (String owner : tradeRecords.values()) {
            packages.add(ClassUtils.getPackageName(owner));
        }
        for (String owner : memberBodies.values()) {
            packages.add(ClassUtils.getPackageName(owner));
        }
        for (String owner : exposures.values()) {
            packages.add(ClassUtils.getPackageName(owner));
        }
        for (String owner : subjects.values()) {
            packages.add(ClassUtils.getPackageName(owner));
        }
        for (String owner : signedCalls.values()) {
            packages.add(ClassUtils.getPackageName(owner));
        }
        for (String owner : lookupCalls.values()) {
            packages.add(ClassUtils.getPackageName(owner));
        }
        for (String owner : payments.values()) {
            packages.add(ClassUtils.getPackageName(owner));
        }
        Set<String> paymentContracts = new LinkedHashSet<>();
        Set<String> recurringContracts = new LinkedHashSet<>();
        Set<String> signedContracts = new LinkedHashSet<>();
        Set<String> lookupContracts = new LinkedHashSet<>();
        Set<String> subjectContracts = new LinkedHashSet<>();
        Set<String> exposureContracts = new LinkedHashSet<>();
        Set<String> bodyContracts = new LinkedHashSet<>();
        Set<String> publicContracts = new LinkedHashSet<>();
        Set<String> tradeContracts = new LinkedHashSet<>();
        Set<String> advertisementContracts = new LinkedHashSet<>();
        Set<String> holdContracts = new LinkedHashSet<>();
        Set<String> reportContracts = new LinkedHashSet<>();
        for (Class<?> found : contractClasses(context, packages, !publicBodies.isEmpty(), !payments.isEmpty())) {
            Object instance = new SpringObjenesis().newInstance(found);
            if (instance instanceof HoldSnapshotContractTest hold) {
                holdContracts.add(hold.targetType());
            }
            if (instance instanceof TradeRecordContractTest trade) {
                tradeContracts.add(trade.sourceKey());
            }
            if (instance instanceof AdvertisementRecordContractTest advertisement) {
                advertisementContracts.add(advertisement.sourceKey());
            }
            if (instance instanceof MemberBodyContractTest body) {
                bodyContracts.add(body.ownerType());
            }
            if (!publicBodies.isEmpty() && instance instanceof MemberPublicContentContractTest content) {
                publicContracts.add(content.ownerType());
            }
            if (instance instanceof ExposureHiddenContractTest exposure) {
                exposureContracts.add(exposure.targetType());
            }
            if (instance instanceof DataSubjectKindContractTest subject) {
                subjectContracts.add(subject.kindType());
            }
            if (instance instanceof InboundCallContractTest call) {
                signedContracts.add(call.caller());
            }
            if (instance instanceof InboundLookupContractTest call) {
                lookupContracts.add(call.caller());
            }
            if (!payments.isEmpty() && instance instanceof PaymentProviderContractTest payment) {
                paymentContracts.add(payment.providerKey());
            }
            if (!payments.isEmpty() && instance instanceof RecurringPaymentProviderContractTest payment) {
                recurringContracts.add(payment.providerKey());
            }
            if (instance instanceof ReportEditContractTest report) {
                reportContracts.add(report.targetType());
            }
        }
        List<String> problems = new ArrayList<>(problems(holdTypes, reportTypes, holdContracts, reportContracts));
        problems.addAll(tradeProblems(tradeRecords, recordsWithoutBuyer(context), tradeContracts,
                advertisementContracts));
        problems.addAll(memberBodyProblems(memberBodies, bodyContracts));
        problems.addAll(publicContentProblems(publicBodies, publicContracts));
        problems.addAll(exposureProblems(exposures, exposureContracts));
        problems.addAll(subjectProblems(subjects, subjectContracts));
        problems.addAll(inboundProblems(signedCalls, signedContracts, InboundCallContractTest.class));
        problems.addAll(inboundProblems(lookupCalls, lookupContracts, InboundLookupContractTest.class));
        problems.addAll(paymentProblems(payments, paymentContracts, "결제대행 업체의 구현",
                "PaymentProviderContractTest"));
        problems.addAll(paymentProblems(recurringPayments, recurringContracts, "정기 결제를 지원하는 결제대행 업체의 구현",
                "RecurringPaymentProviderContractTest"));
        return problems;
    }

    /**
     * 계약 테스트가 빠진 결제대행 업체의 구현을 설명하는 문장들.
     *
     * @param providers
     *            계약 테스트가 있어야 할 구현: 이름 → 클래스
     * @param contracts
     *            찾은 하위 클래스의 {@code providerKey()}
     * @param what
     *            구현을 부르는 말
     * @param contract
     *            상속할 계약 테스트의 이름
     */
    static List<String> paymentProblems(Map<String, String> providers, Set<String> contracts, String what,
            String contract) {
        List<String> problems = new ArrayList<>();
        new TreeMap<>(providers).forEach((key, owner) -> {
            if (!contracts.contains(key)) {
                problems.add(what + " '" + key + "'(" + owner + ")의 계약 테스트가 없습니다: " + contract
                        + "를 상속하고 providerKey()가 '" + key + "'을 돌려주는 테스트를 사이트 패키지 아래에 두세요");
            }
        });
        return problems;
    }

    /**
     * 계약 테스트가 빠진 외부 서버의 주소를 설명하는 문장들.
     *
     * @param calls
     *            계약 테스트가 있어야 할 호출자: 이름 → 처리기의 클래스
     * @param contracts
     *            찾은 하위 클래스의 호출자 이름
     * @param contract
     *            상속할 계약 테스트. 확인하는 방식마다 다르다
     */
    static List<String> inboundProblems(Map<String, String> calls, Set<String> contracts, Class<?> contract) {
        List<String> problems = new ArrayList<>();
        new TreeMap<>(calls).forEach((caller, owner) -> {
            if (!contracts.contains(caller)) {
                problems.add("외부 서버가 호출하는 주소 '" + caller + "'(" + owner + ")의 계약 테스트가 없습니다: " + contract
                        .getSimpleName() + "를 상속하고 caller()가 '" + caller + "'을 돌려주는 테스트를 사이트 패키지 아래에 두세요");
            }
        });
        return problems;
    }

    /** 사이트가 선언한 외부 서버의 주소: 호출자 → 처리기의 클래스. 코어·모듈의 것은 제외한다. */
    private static Map<String, String> siteInboundCalls(ApplicationContext context, boolean lookup) {
        Map<String, String> found = new TreeMap<>();
        for (InboundContract.Declaration declaration : InboundContract.declarations(context)) {
            String owner = declaration.controller()
                    .getName();
            if (!owner.startsWith(FRAMEWORK_PACKAGE) && InboundContract.isLookup(context, declaration.call()
                    .verifier()) == lookup) {
                found.put(declaration.call()
                        .caller(), owner);
            }
        }
        return found;
    }

    /**
     * 계약 테스트가 빠진 정보주체의 종류를 설명하는 문장들.
     *
     * @param subjects
     *            계약 테스트가 있어야 할 종류: 이름 → 선언한 클래스
     * @param subjectContracts
     *            찾은 {@link DataSubjectKindContractTest} 하위 클래스의 종류 이름
     */
    static List<String> subjectProblems(Map<String, String> subjects, Set<String> subjectContracts) {
        List<String> problems = new ArrayList<>();
        new TreeMap<>(subjects).forEach((type, owner) -> {
            if (!subjectContracts.contains(type)) {
                problems.add("정보주체의 종류 '" + type + "'(" + owner
                        + ")의 계약 테스트가 없습니다: DataSubjectKindContractTest를 상속하고 kindType()이 '" + type
                        + "'을 돌려주는 테스트를 사이트 패키지 아래에 두세요");
            }
        });
        return problems;
    }

    /** 사이트가 등록한 정보주체의 종류: 이름 → 선언한 클래스. 코어·모듈의 것은 뺀다. */
    private static Map<String, String> siteDataSubjectKinds(ApplicationContext context) {
        Map<String, String> found = new TreeMap<>();
        for (Map.Entry<String, DataSubjectKind> entry : context.getBeansOfType(DataSubjectKind.class)
                .entrySet()) {
            String owner = declaringClass(context, entry.getKey());
            if (owner == null || !owner.startsWith(FRAMEWORK_PACKAGE)) {
                found.put(entry.getValue()
                        .type(), owner == null ? "?" : owner);
            }
        }
        return found;
    }

    /**
     * 계약 테스트가 빠진 노출 점검 대상을 설명하는 문장들.
     *
     * @param exposures
     *            계약 테스트가 있어야 할 종류: 이름 → 클래스
     * @param exposureContracts
     *            찾은 {@link ExposureHiddenContractTest} 하위 클래스의 종류 이름
     */
    static List<String> exposureProblems(Map<String, String> exposures, Set<String> exposureContracts) {
        List<String> problems = new ArrayList<>();
        new TreeMap<>(exposures).forEach((type, owner) -> {
            if (!exposureContracts.contains(type)) {
                problems.add("개인정보 노출 점검의 대상 '" + type + "'(" + owner
                        + ")의 계약 테스트가 없습니다: ExposureHiddenContractTest를 상속하고 targetType()이 '" + type
                        + "'을 돌려주는 테스트를 사이트 패키지 아래에 두세요");
            }
        });
        return problems;
    }

    /** 사이트가 노출 점검에 내준 종류: 이름 → 클래스. 코어·모듈의 것은 뺀다. */
    private static Map<String, String> siteExposureSources(ApplicationContext context) {
        Map<String, String> found = new TreeMap<>();
        for (ExposureSource source : context.getBeansOfType(ExposureSource.class)
                .values()) {
            String owner = AopUtils.getTargetClass(source)
                    .getName();
            if (!owner.startsWith(FRAMEWORK_PACKAGE)) {
                found.put(source.type(), owner);
            }
        }
        return found;
    }

    /**
     * 계약 테스트가 빠진 회원 본문을 설명하는 문장들.
     *
     * @param memberBodies
     *            계약 테스트가 있어야 할 소유자 종류: 이름 → 선언한 클래스
     * @param bodyContracts
     *            찾은 {@link MemberBodyContractTest} 하위 클래스의 종류 이름
     */
    static List<String> memberBodyProblems(Map<String, String> memberBodies, Set<String> bodyContracts) {
        List<String> problems = new ArrayList<>();
        new TreeMap<>(memberBodies).forEach((type, owner) -> {
            if (!bodyContracts.contains(type)) {
                problems.add("회원이 쓰는 본문 '" + type + "'(" + owner
                        + ")의 계약 테스트가 없습니다: MemberBodyContractTest를 상속하고 ownerType()이 '" + type
                        + "'을 돌려주는 테스트를 사이트 패키지 아래에 두세요");
            }
        });
        return problems;
    }

    /**
     * 계약 테스트가 없는 공개 회원 글을 설명하는 문장들.
     *
     * @param publicBodies
     *            계약 테스트가 있어야 할 소유자 종류: 이름 → 선언한 클래스
     * @param publicContracts
     *            찾은 {@link MemberPublicContentContractTest} 하위 클래스의 종류 이름
     */
    static List<String> publicContentProblems(Map<String, String> publicBodies, Set<String> publicContracts) {
        List<String> problems = new ArrayList<>();
        new TreeMap<>(publicBodies).forEach((type, owner) -> {
            if (!publicContracts.contains(type)) {
                problems.add("비회원에게 공개하는 회원 글 '" + type + "'(" + owner
                        + ")의 계약 테스트가 없습니다: 숨긴 글의 이미지 주소가 차단되는지 확인해야 합니다. MemberPublicContentContractTest를 상속하고 ownerType()이 '"
                        + type + "'을 돌려주는 테스트를 사이트 패키지 아래에 두세요. 회원만 열람하는 글이면 ReportTarget의 visibility()를 "
                        + "ContentVisibility.membersOnly(…)로 선언하세요");
            }
        });
        return problems;
    }

    /** 사이트가 등록한, 회원이 쓰는 본문의 소유자 종류: 이름 → 선언한 클래스. */
    private static Map<String, String> siteMemberBodies(ApplicationContext context) {
        Map<String, String> found = new TreeMap<>();
        for (Map.Entry<String, FileOwnerType> entry : context.getBeansOfType(FileOwnerType.class)
                .entrySet()) {
            String owner = declaringClass(context, entry.getKey());
            if (entry.getValue()
                    .memberBody() && (owner == null || !owner.startsWith(FRAMEWORK_PACKAGE))) {
                found.put(entry.getValue()
                        .type(), owner == null ? "?" : owner);
            }
        }
        return found;
    }

    /**
     * 계약 테스트가 빠진 거래 기록을 설명하는 문장들.
     *
     * @param tradeRecords
     *            계약 테스트가 있어야 할 거래 기록: 이름 → 클래스
     * @param withoutBuyer
     *            그 가운데 구매자 정보가 없는 표시·광고 기록의 이름
     * @param tradeContracts
     *            찾은 {@link TradeRecordContractTest} 하위 클래스의 이름
     * @param advertisementContracts
     *            찾은 {@link AdvertisementRecordContractTest} 하위 클래스의 이름
     */
    static List<String> tradeProblems(Map<String, String> tradeRecords, Set<String> withoutBuyer,
            Set<String> tradeContracts, Set<String> advertisementContracts) {
        List<String> problems = new ArrayList<>();
        new TreeMap<>(tradeRecords).forEach((key, owner) -> {
            if (tradeContracts.contains(key) || (withoutBuyer.contains(key) && advertisementContracts.contains(key))) {
                return;
            }
            String required = withoutBuyer.contains(key)
                    ? "AdvertisementRecordContractTest(구매자 정보가 없는 표시·광고 기록)나 TradeRecordContractTest를"
                    : "TradeRecordContractTest를";
            String wrong = advertisementContracts.contains(key) && !withoutBuyer.contains(key)
                    ? ". AdvertisementRecordContractTest는 kinds()가 ADVERTISEMENT뿐이고 items()가 비어 있을 때만 됩니다"
                    : "";
            problems.add("거래 기록 '" + key + "'(" + owner + ")의 계약 테스트가 없습니다: " + required + " 상속하고 sourceKey()가 '"
                    + key + "'을 돌려주는 테스트를 사이트 패키지 아래에 두세요" + wrong);
        });
        return problems;
    }

    /** 구매자 정보가 없는 표시·광고 기록의 이름. */
    private static Set<String> recordsWithoutBuyer(ApplicationContext context) {
        Set<String> found = new LinkedHashSet<>();
        for (TradeRecordSource source : context.getBeansOfType(TradeRecordSource.class)
                .values()) {
            if (TradeRecordSource.withoutBuyer(source)) {
                found.add(source.key());
            }
        }
        return found;
    }

    /** 사이트가 등록한 거래 기록: 이름 → 클래스. */
    private static Map<String, String> siteTradeRecords(ApplicationContext context) {
        Map<String, String> found = new TreeMap<>();
        for (TradeRecordSource source : context.getBeansOfType(TradeRecordSource.class)
                .values()) {
            String owner = AopUtils.getTargetClass(source)
                    .getName();
            if (!owner.startsWith(FRAMEWORK_PACKAGE)) {
                found.put(source.key(), owner);
            }
        }
        return found;
    }

    /**
     * 빠진 계약 테스트를 설명하는 문장들.
     *
     * @param holdTypes
     *            계약 테스트가 있어야 할 보류 종류: 이름 → 선언한 클래스
     * @param reportTypes
     *            계약 테스트가 있어야 할 신고 대상 종류: 이름 → 선언한 클래스
     * @param holdContracts
     *            찾은 {@link HoldSnapshotContractTest} 하위 클래스의 종류 이름
     * @param reportContracts
     *            찾은 {@link ReportEditContractTest} 하위 클래스의 종류 이름
     */
    static List<String> problems(Map<String, String> holdTypes, Map<String, String> reportTypes,
            Set<String> holdContracts, Set<String> reportContracts) {
        List<String> problems = new ArrayList<>();
        new TreeMap<>(holdTypes).forEach((type, owner) -> {
            if (!holdContracts.contains(type)) {
                problems.add("보류 종류 '" + type + "'(" + owner
                        + ")의 사본 계약 테스트가 없습니다: HoldSnapshotContractTest를 상속하고 targetType()이 '"
                        + type + "'을 돌려주는 테스트를 사이트 패키지 아래에 두세요");
            }
        });
        new TreeMap<>(reportTypes).forEach((type, owner) -> {
            if (!reportContracts.contains(type)) {
                problems.add("신고 대상 '" + type + "'(" + owner
                        + ")은 editPolicy()가 guarded()인데 신고 중 수정 계약 테스트가 없습니다: ReportEditContractTest를 상속하고 targetType()이 '"
                        + type
                        + "'을 돌려주는 테스트를 사이트 패키지 아래에 두세요. 고치는 경로가 없으면 notEditable(이유)로 밝히세요");
            }
        });
        return problems;
    }

    /** 사이트가 등록한 보류 종류: 이름 → 선언한 클래스. 코어·모듈의 것은 뺀다. */
    private static Map<String, String> siteHoldTypes(ApplicationContext context) {
        Map<String, String> found = new TreeMap<>();
        for (Map.Entry<String, RetentionHoldType> entry : context.getBeansOfType(RetentionHoldType.class)
                .entrySet()) {
            RetentionHoldType type = entry.getValue();
            String owner = declaringClass(context, entry.getKey());
            if (owner == null) {
                owner = type.snapshotSource()
                        .map(HoldSnapshotSource::getClass)
                        .map(Class::getName)
                        .orElse("?");
            }
            if (!owner.startsWith(FRAMEWORK_PACKAGE)) {
                found.put(type.type(), owner);
            }
        }
        return found;
    }

    /** 빈을 만든 {@code @Bean} 메소드가 있는 클래스, 없으면 빈 정의의 클래스. 모르면 {@code null}. */
    private static @Nullable String declaringClass(ApplicationContext context, String beanName) {
        if (!(context instanceof ConfigurableApplicationContext configurable)) {
            return null;
        }
        ConfigurableListableBeanFactory factory = configurable.getBeanFactory();
        if (!factory.containsBeanDefinition(beanName)) {
            return null;
        }
        BeanDefinition definition = factory.getMergedBeanDefinition(beanName);
        if (definition instanceof AnnotatedBeanDefinition annotated) {
            MethodMetadata method = annotated.getFactoryMethodMetadata();
            if (method != null) {
                return method.getDeclaringClassName();
            }
        }
        return definition.getBeanClassName();
    }

    /** 사이트 패키지 아래의 계약 테스트의 하위 클래스(추상이 아닌 것). */
    private static List<Class<?>> contractClasses(ApplicationContext context, Set<String> packages,
            boolean publicContent, boolean payments) {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false,
                context.getEnvironment());
        scanner.setResourceLoader(context);
        scanner.addIncludeFilter(new AssignableTypeFilter(HoldSnapshotContractTest.class));
        scanner.addIncludeFilter(new AssignableTypeFilter(ReportEditContractTest.class));
        scanner.addIncludeFilter(new AssignableTypeFilter(TradeRecordContractTest.class));
        scanner.addIncludeFilter(new AssignableTypeFilter(AdvertisementRecordContractTest.class));
        scanner.addIncludeFilter(new AssignableTypeFilter(MemberBodyContractTest.class));
        if (publicContent) {
            // 회원 모듈의 타입을 사용하는 계약이라, 회원 모듈이 없는 사이트에서는 읽지 않는다
            scanner.addIncludeFilter(new AssignableTypeFilter(MemberPublicContentContractTest.class));
        }
        if (payments) {
            // 주문·결제 모듈의 타입을 사용하는 계약이라, 이 모듈이 없는 사이트에서는 읽지 않는다
            scanner.addIncludeFilter(new AssignableTypeFilter(PaymentProviderContractTest.class));
            scanner.addIncludeFilter(new AssignableTypeFilter(RecurringPaymentProviderContractTest.class));
        }
        scanner.addIncludeFilter(new AssignableTypeFilter(ExposureHiddenContractTest.class));
        scanner.addIncludeFilter(new AssignableTypeFilter(DataSubjectKindContractTest.class));
        scanner.addIncludeFilter(new AssignableTypeFilter(InboundCallContractTest.class));
        scanner.addIncludeFilter(new AssignableTypeFilter(InboundLookupContractTest.class));
        Set<String> names = new LinkedHashSet<>();
        for (String base : packages) {
            for (BeanDefinition candidate : scanner.findCandidateComponents(base)) {
                String name = candidate.getBeanClassName();
                if (name != null) {
                    names.add(name);
                }
            }
        }
        List<Class<?>> classes = new ArrayList<>();
        for (String name : names) {
            classes.add(ClassUtils.resolveClassName(name, context.getClassLoader()));
        }
        return classes;
    }

    /** 주문·결제 모듈이 있을 때만 불러온다(없는 사이트에서는 이 클래스를 읽지 않는다). */
    private static final class PaymentProviders {

        private PaymentProviders() {
        }

        /** 사이트가 등록한 결제대행 업체의 구현: 이름 → 클래스. KASL의 모의 결제는 뺀다. {@code recurring}이면 정기 결제를 지원하는 것만 찾는다. */
        static Map<String, String> siteProviders(ApplicationContext context, boolean recurring) {
            Map<String, String> found = new TreeMap<>();
            for (PaymentProvider provider : context.getBeansOfType(PaymentProvider.class)
                    .values()) {
                String owner = AopUtils.getTargetClass(provider)
                        .getName();
                if (!owner.startsWith(FRAMEWORK_PACKAGE) && (!recurring
                        || provider instanceof RecurringPaymentProvider)) {
                    found.put(provider.key(), owner);
                }
            }
            return found;
        }
    }

    /** 신고 모듈이 있을 때만 불러온다(없는 사이트에서는 이 클래스를 읽지 않는다). */
    private static final class ModerationTargets {

        private ModerationTargets() {
        }

        /** 사이트가 등록한, 고치는 경로가 있는 신고 대상: 이름 → 클래스. 코어·모듈의 것은 뺀다. */
        static Map<String, String> guardedSiteTypes(ApplicationContext context) {
            Map<String, String> found = new TreeMap<>();
            for (ReportTarget target : context.getBeansOfType(ReportTarget.class)
                    .values()) {
                String owner = AopUtils.getTargetClass(target)
                        .getName();
                if (!owner.startsWith(FRAMEWORK_PACKAGE) && target.editPolicy() instanceof ReportEditPolicy.Guarded) {
                    found.put(target.type(), owner);
                }
            }
            return found;
        }

        /** 비회원에게 공개하는 신고 대상의 종류. */
        static Set<String> publicTypes(ApplicationContext context) {
            Set<String> found = new LinkedHashSet<>();
            for (ReportTarget target : context.getBeansOfType(ReportTarget.class)
                    .values()) {
                if (!target.visibility()
                        .membersOnly()) {
                    found.add(target.type());
                }
            }
            return found;
        }
    }
}
