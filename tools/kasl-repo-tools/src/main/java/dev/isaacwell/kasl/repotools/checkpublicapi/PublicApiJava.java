package dev.isaacwell.kasl.repotools.checkpublicapi;

import java.io.IOException;
import java.lang.classfile.AttributedElement;
import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.ClassSignature;
import java.lang.classfile.FieldModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.MethodSignature;
import java.lang.classfile.Signature;
import java.lang.classfile.attribute.InnerClassInfo;
import java.lang.classfile.attribute.RecordComponentInfo;
import java.lang.classfile.attribute.SignatureAttribute;
import java.lang.constant.ClassDesc;
import java.lang.reflect.AccessFlag;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

/**
 * 컴파일된 클래스에서 사이트용 Java API의 목록을 만든다. 따로 관리하는 목록 없이 코드의 경계를 그대로 읽는다.
 *
 * <p>
 * 대상 타입은 다음을 모두 만족하는 것이다.
 * <ul>
 * <li>패키지 이름에 {@code internal}과 {@code autoconfigure}가 없다
 * <li>자신과 감싼 타입이 모두 public이다
 * <li>자신과 감싼 타입에 {@code @ModuleApi}가 없다
 * </ul>
 *
 * <p>
 * 줄의 모양은 타입이 {@code <모듈> <타입> <종류> [속성…]}, 멤버가 {@code <모듈> <타입>#<이름>(<인자>):<반환> [속성…]}이다. 제네릭은 그대로 적는다.
 * <ul>
 * <li>멤버: public·protected의 필드(값은 적지 않는다), 메서드, 생성자, enum 상수, record 구성 요소, 애너테이션 요소
 * <li>대상이 아닌 상위 타입(internal 등)의 public·protected 멤버는 사이트가 하위 타입으로 부를 수 있으므로 하위 타입의 멤버로 적는다
 * <li>빼는 것: {@code @ModuleApi}가 붙은 메서드, 컴파일러가 만든 멤버, {@code equals}·{@code hashCode}·{@code toString}, enum의
 * {@code values}·{@code valueOf}, 인자에 대상이 아닌 KASL 타입이 있는 생성자(자동 구성만 부를 수 있다. 적으면 서비스의 의존을 하나 더할 때마다 API가 바뀐 것이 된다)
 * <li>적지 않는 것: {@code throws}와 null 표시. 이 둘만 바뀐 것은 찾지 못한다
 * </ul>
 */
final class PublicApiJava {

    private static final String MODULE_API = "Ldev/isaacwell/kasl/core/ModuleApi;";

    private static final String DEPRECATED = "Ljava/lang/Deprecated;";

    private static final Set<String> HIDDEN_PACKAGES = Set.of("internal", "autoconfigure");

    /** 줄에 적힌 타입의 전체 이름. */
    private static final Pattern TYPE_NAME = Pattern.compile("\\w+(?:\\.\\w+)+");

    /** 언어가 정해 둔 상위 타입. 종류로 알 수 있어 적지 않는다. */
    private static final Set<String> IMPLIED_SUPERTYPES = Set.of("java/lang/Object", "java/lang/Record",
            "java/lang/Enum", "java/lang/annotation/Annotation");

    /** 모든 타입에 있는 메서드. 다시 정의해도 API가 달라지지 않는다. */
    private static final Set<String> OBJECT_METHODS = Set.of("equals(java.lang.Object)", "hashCode()", "toString()");

    /** 읽은 타입 하나. */
    private record Type(String module, ClassModel model) {

        String name() {
            return model.thisClass()
                    .asInternalName();
        }
    }

    /** 내부 이름({@code a/b/C$D}) → 타입. */
    private final Map<String, Type> types;

    private PublicApiJava(Map<String, Type> types) {
        this.types = types;
    }

    /**
     * 목록의 줄(정렬).
     *
     * @param classes
     *            모듈 이름 → 컴파일된 클래스 폴더
     */
    static List<String> lines(Map<String, Path> classes) throws IOException {
        return new PublicApiJava(read(classes)).lines();
    }

    private static Map<String, Type> read(Map<String, Path> classes) throws IOException {
        Map<String, Type> types = new TreeMap<>();
        for (Map.Entry<String, Path> module : classes.entrySet()) {
            try (Stream<Path> files = Files.walk(module.getValue())) {
                for (Path file : files.filter(path -> path.toString()
                        .endsWith(".class"))
                        .toList()) {
                    Type type = new Type(module.getKey(), ClassFile.of()
                            .parse(file));
                    types.put(type.name(), type);
                }
            }
        }
        return types;
    }

    /**
     * 목록의 줄 가운데 사이트가 쓸 수 없는 KASL 타입이 나오는 것. 사이트는 그 값을 받아도 쓸 수 없고, 닫아 둔 타입의 모양까지 약속하게 되므로 하나도 없어야 한다.
     *
     * @param classes
     *            모듈 이름 → 컴파일된 클래스 폴더
     */
    static List<String> exposures(Map<String, Path> classes) throws IOException {
        PublicApiJava api = new PublicApiJava(read(classes));
        Set<String> hidden = api.types.keySet()
                .stream()
                .filter(api::hidden)
                .map(PublicApiJava::dotted)
                .collect(Collectors.toSet());
        return api.lines()
                .stream()
                .filter(line -> TYPE_NAME.matcher(line)
                        .results()
                        .anyMatch(name -> hidden.contains(name.group())))
                .toList();
    }

    private List<String> lines() {
        Set<String> lines = new TreeSet<>();
        for (Type type : types.values()) {
            if (listed(type.name())) {
                addType(type, lines);
            }
        }
        return List.copyOf(lines);
    }

    /** 사이트가 쓸 수 있는 타입인가. */
    private boolean listed(String name) {
        Type type = types.get(name);
        if (type == null || has(type.model(), AccessFlag.SYNTHETIC) || annotated(type.model(), MODULE_API)) {
            return false;
        }
        List<String> path = Arrays.asList(name.split("/", -1));
        if (path.subList(0, path.size() - 1)
                .stream()
                .anyMatch(HIDDEN_PACKAGES::contains)
                || path.getLast()
                        .endsWith("-info")) {
            return false;
        }
        InnerClassInfo nested = nested(type);
        if (nested == null) {
            return has(type.model(), AccessFlag.PUBLIC);
        }
        // 이름 없는 타입과 메서드 안의 타입에는 감싼 타입이 적혀 있지 않다
        return nested.has(AccessFlag.PUBLIC) && nested.outerClass()
                .isPresent()
                && listed(nested.outerClass()
                        .get()
                        .asInternalName());
    }

    /** 이 저장소의 타입이지만 사이트가 쓸 수 없는 타입인가. */
    private boolean hidden(String name) {
        return types.containsKey(name) && !listed(name);
    }

    private static @Nullable InnerClassInfo nested(Type type) {
        return type.model()
                .findAttribute(Attributes.innerClasses())
                .stream()
                .flatMap(attribute -> attribute.classes()
                        .stream())
                .filter(info -> info.innerClass()
                        .asInternalName()
                        .equals(type.name()))
                .findFirst()
                .orElse(null);
    }

    private void addType(Type type, Set<String> lines) {
        ClassModel model = type.model();
        String head = type.module() + " " + dotted(type.name());
        boolean isEnum = has(model, AccessFlag.ENUM);
        boolean isInterface = has(model, AccessFlag.INTERFACE);
        boolean isRecord = model.findAttribute(Attributes.record())
                .isPresent();
        boolean isFinal = has(model, AccessFlag.FINAL) || isEnum;
        List<String> words = new ArrayList<>();
        words.add(head);
        words.add(isEnum
                ? "enum"
                : has(model, AccessFlag.ANNOTATION)
                        ? "annotation"
                        : isInterface ? "interface" : isRecord ? "record" : "class");
        if (!isEnum && !isRecord) {
            addIf(words, has(model, AccessFlag.ABSTRACT) && !isInterface, "abstract");
            addIf(words, isFinal, "final");
            addIf(words, model.findAttribute(Attributes.permittedSubclasses())
                    .isPresent(), "sealed");
        }
        ClassSignature signature = signature(model);
        addIf(words, !signature.typeParameters()
                .isEmpty(), typeParameters(signature.typeParameters()));
        words.addAll(new TreeSet<>(supertypes(model)));
        addIf(words, deprecated(model), "@Deprecated");
        lines.add(String.join(" ", words));

        Map<String, String> members = new HashMap<>();
        addMembers(type, type, isFinal, head, members, new HashSet<>());
        lines.addAll(members.values());
    }

    /** 상위 타입. 사이트가 쓸 수 없는 상위 타입은 그 위의 쓸 수 있는 타입으로 바꿔 적는다. */
    private Set<String> supertypes(ClassModel model) {
        Set<String> found = new LinkedHashSet<>();
        ClassSignature signature = signature(model);
        List<Signature.ClassTypeSig> supers = new ArrayList<>(signature.superinterfaceSignatures());
        supers.add(signature.superclassSignature());
        for (Signature.ClassTypeSig type : supers) {
            String name = internalName(type);
            if (hidden(name)) {
                found.addAll(supertypes(typeOf(name).model()));
            } else if (!IMPLIED_SUPERTYPES.contains(name)) {
                found.add("extends:" + text(type));
            }
        }
        return found;
    }

    private Type typeOf(String name) {
        Type type = types.get(name);
        if (type == null) {
            throw new IllegalStateException("읽지 않은 타입입니다: " + name);
        }
        return type;
    }

    /**
     * {@code source}가 선언한 멤버를 {@code target}의 줄로 더하고, 사이트가 쓸 수 없는 상위 타입으로 올라간다. 먼저 적은(더 아래의) 선언이 이긴다.
     */
    private void addMembers(Type target, Type source, boolean isFinal, String head, Map<String, String> members,
            Set<String> visited) {
        if (!visited.add(source.name())) {
            return;
        }
        boolean own = target.name()
                .equals(source.name());
        ClassModel model = source.model();
        boolean isEnum = has(model, AccessFlag.ENUM);
        boolean isInterface = has(model, AccessFlag.INTERFACE);
        for (FieldModel field : model.fields()) {
            if (!visible(field.flags()
                    .flags(), isFinal)) {
                continue;
            }
            String name = field.fieldName()
                    .stringValue();
            List<String> words = new ArrayList<>();
            if (field.flags()
                    .has(AccessFlag.ENUM)) {
                words.add(head + "#" + name);
                words.add("constant");
            } else {
                words.add(head + "#" + name + ":" + text(signature(field, field.fieldTypeSymbol())));
                addIf(words, field.flags()
                        .has(AccessFlag.PROTECTED), "protected");
                addIf(words, field.flags()
                        .has(AccessFlag.STATIC), "static");
                addIf(words, field.flags()
                        .has(AccessFlag.FINAL), "final");
            }
            addIf(words, deprecated(field), "@Deprecated");
            members.putIfAbsent(name, String.join(" ", words));
        }
        for (MethodModel method : model.methods()) {
            addMethod(method, own, isFinal, isEnum, isInterface, head, members);
        }
        if (own) {
            model.findAttribute(Attributes.record())
                    .ifPresent(record -> {
                        for (RecordComponentInfo component : record.components()) {
                            String name = component.name()
                                    .stringValue();
                            members.put(name + " component", head + "#" + name + ":" + text(signature(component,
                                    component.descriptorSymbol())) + " component");
                        }
                    });
        }
        Stream.concat(model.superclass()
                .stream(),
                model.interfaces()
                        .stream())
                .map(entry -> entry.asInternalName())
                .filter(this::hidden)
                .forEach(name -> addMembers(target, typeOf(name), isFinal, head, members, visited));
    }

    private void addMethod(MethodModel method, boolean own, boolean isFinal, boolean isEnum, boolean isInterface,
            String head, Map<String, String> members) {
        Set<AccessFlag> flags = method.flags()
                .flags();
        String name = method.methodName()
                .stringValue();
        boolean constructor = name.equals("<init>");
        boolean isStatic = flags.contains(AccessFlag.STATIC);
        if (!visible(flags, isFinal) || flags.contains(AccessFlag.BRIDGE) || annotated(method, MODULE_API)
                || (!own && (constructor
                        || (isStatic && isInterface)))) {
            return;
        }
        MethodSignature signature = method.findAttribute(Attributes.signature())
                .map(SignatureAttribute::asMethodSignature)
                .orElseGet(() -> MethodSignature.of(method.methodTypeSymbol()));
        List<Signature> parameters = signature.arguments(); // process-info-allowed: 클래스 파일의 메서드 시그니처다. 프로세스가 아니다
        if (constructor && parameters.stream()
                .anyMatch(this::mentionsHidden)) {
            return;
        }
        String arguments = parameters.stream()
                .map(this::text)
                .collect(Collectors.joining(","));
        if (flags.contains(AccessFlag.VARARGS)) {
            arguments = arguments.substring(0, arguments.length() - 2) + "...";
        }
        String key = name + "(" + arguments + ")";
        if (OBJECT_METHODS.contains(key) || (isEnum && isStatic && (key.equals("values()") || key.equals(
                "valueOf(java.lang.String)")))) {
            return;
        }
        List<String> words = new ArrayList<>();
        words.add(head + "#" + key + (constructor ? "" : ":" + text(signature.result())));
        addIf(words, !signature.typeParameters()
                .isEmpty(), typeParameters(signature.typeParameters()));
        addIf(words, flags.contains(AccessFlag.PROTECTED), "protected");
        addIf(words, isStatic, "static");
        // 애너테이션 요소는 기본값이 있으면 사이트가 적지 않아도 된다
        boolean isAbstract = flags.contains(AccessFlag.ABSTRACT) && method.findAttribute(Attributes.annotationDefault())
                .isEmpty();
        addIf(words, isAbstract, "abstract");
        addIf(words, isInterface && !isAbstract && !isStatic, "default");
        addIf(words, flags.contains(AccessFlag.FINAL) && !isFinal && !isStatic, "final");
        addIf(words, deprecated(method), "@Deprecated");
        members.putIfAbsent(key, String.join(" ", words));
    }

    /** 사이트 코드가 닿는 멤버인가. 상속할 수 없는 타입의 protected는 같은 패키지에서만 보인다. */
    private static boolean visible(Set<AccessFlag> flags, boolean isFinal) {
        return !flags.contains(AccessFlag.SYNTHETIC) && (flags.contains(AccessFlag.PUBLIC) || (flags.contains(
                AccessFlag.PROTECTED) && !isFinal));
    }

    private static void addIf(List<String> words, boolean condition, String word) {
        if (condition) {
            words.add(word);
        }
    }

    private static boolean has(ClassModel model, AccessFlag flag) {
        return model.flags()
                .has(flag);
    }

    private static boolean annotated(AttributedElement element, String descriptor) {
        return element.findAttribute(Attributes.runtimeVisibleAnnotations())
                .stream()
                .flatMap(attribute -> attribute.annotations()
                        .stream())
                .anyMatch(annotation -> annotation.className()
                        .equalsString(descriptor));
    }

    private static boolean deprecated(AttributedElement element) {
        return annotated(element, DEPRECATED);
    }

    private static ClassSignature signature(ClassModel model) {
        return model.findAttribute(Attributes.signature())
                .map(SignatureAttribute::asClassSignature)
                .orElseGet(() -> ClassSignature.of(
                        Signature.ClassTypeSig.of(model.superclass()
                                .map(entry -> entry.asSymbol())
                                .orElse(ClassDesc.of("java.lang.Object"))),
                        model.interfaces()
                                .stream()
                                .map(entry -> Signature.ClassTypeSig.of(entry.asSymbol()))
                                .toArray(Signature.ClassTypeSig[]::new)));
    }

    private static Signature signature(AttributedElement element, ClassDesc type) {
        return element.findAttribute(Attributes.signature())
                .map(SignatureAttribute::asTypeSignature)
                .orElseGet(() -> Signature.of(type));
    }

    private boolean mentionsHidden(Signature signature) {
        return switch (signature) {
            case Signature.ArrayTypeSig array -> mentionsHidden(array.componentSignature());
            case Signature.ClassTypeSig type -> hidden(internalName(type)) || type.typeArgs()
                    .stream()
                    .anyMatch(argument -> argument instanceof Signature.TypeArg.Bounded bounded && mentionsHidden(
                            bounded.boundType()));
            default -> false;
        };
    }

    private static String internalName(Signature.ClassTypeSig type) {
        return type.outerType()
                .map(outer -> internalName(outer) + "$" + type.className())
                .orElse(type.className());
    }

    private static String dotted(String internalName) {
        return internalName.replace('/', '.')
                .replace('$', '.');
    }

    private String typeParameters(List<Signature.TypeParam> parameters) {
        return parameters.stream()
                .map(parameter -> {
                    String bounds = Stream.concat(parameter.classBound()
                            .stream(),
                            parameter.interfaceBounds()
                                    .stream())
                            .map(this::text)
                            .filter(bound -> !bound.equals("java.lang.Object"))
                            .collect(Collectors.joining(" & "));
                    return parameter.identifier() + (bounds.isEmpty() ? "" : " extends " + bounds);
                })
                .collect(Collectors.joining(",", "<", ">"));
    }

    private String text(Signature signature) {
        return switch (signature) {
            case Signature.BaseTypeSig base -> ClassDesc.ofDescriptor(String.valueOf(base.baseType()))
                    .displayName();
            case Signature.TypeVarSig variable -> variable.identifier();
            case Signature.ArrayTypeSig array -> text(array.componentSignature()) + "[]";
            case Signature.ClassTypeSig type -> {
                Optional<Signature.ClassTypeSig> outer = type.outerType();
                String name = outer.isPresent() ? text(outer.get()) + "." + type.className() : dotted(type.className());
                yield type.typeArgs()
                        .isEmpty()
                                ? name
                                : name + type.typeArgs()
                                        .stream()
                                        .map(this::text)
                                        .collect(Collectors.joining(",", "<", ">"));
            }
        };
    }

    private String text(Signature.TypeArg argument) {
        return switch (argument) {
            case Signature.TypeArg.Unbounded unbounded -> "?";
            case Signature.TypeArg.Bounded bounded -> switch (bounded.wildcardIndicator()) {
                case NONE -> text(bounded.boundType());
                case EXTENDS -> "? extends " + text(bounded.boundType());
                case SUPER -> "? super " + text(bounded.boundType());
            };
        };
    }
}
