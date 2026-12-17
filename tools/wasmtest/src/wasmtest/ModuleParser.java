package wasmtest;

import java.util.ArrayList;
import java.util.List;

/**
 * Parses the fields of a text-format module and encodes them into the
 * WebAssembly binary format. This step covers type, import, function, export
 * and start fields, including the inline import/export abbreviations and the
 * implicit type insertion for inline function signatures.
 * <p>
 * 텍스트 형식 모듈의 필드를 해석해 WebAssembly 바이너리 형식으로 인코딩한다.
 * 이 단계는 type·import·func·export·start 필드를 다루며, 인라인 import/export 축약과
 * 인라인 함수 시그니처의 암시적 타입 삽입을 포함한다.
 */
public final class ModuleParser {
    /** Code of the empty block type. / 빈 블록 타입의 코드. */
    public static final int EMPTY_TYPE = 0x40;

    /** Function type form byte. / 함수 타입 형식 바이트. */
    private static final int FUNC_FORM = 0x60;

    /** Prevents construction of the parser utility. / 해석기 유틸리티의 인스턴스 생성을 막는다. */
    private ModuleParser() {
    }

    /**
     * Parses one {@code (module ...)} field and returns its binary encoding.
     * {@code (module ...)} 필드 하나를 해석해 바이너리 인코딩을 반환한다.
     *
     * @param cursor token cursor positioned at the module field / 모듈 필드에 놓인 토큰 커서
     * @return encoded binary module / 인코딩한 바이너리 모듈
     */
    public static byte[] parse(TokenCursor cursor) {
        cursor.expectLparen();
        cursor.expectAtom("module");
        if (cursor.atOtherAtom() && cursor.peek().getText().startsWith("$")) {
            cursor.next(); // 모듈 이름은 바이너리에 들어가지 않는다.
        }
        List<Field> fields = new ArrayList<Field>();
        while (!cursor.atRparen()) {
            fields.add(parseField(cursor));
        }
        cursor.expectRparen();
        return encode(fields);
    }

    /**
     * Parses one parenthesized module field.
     * 괄호로 묶인 모듈 필드 하나를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return parsed field / 해석한 필드
     */
    private static Field parseField(TokenCursor cursor) {
        cursor.expectLparen();
        String keyword = cursor.expectAtomValue();
        Field field;
        if ("type".equals(keyword)) {
            field = parseTypeField(cursor);
        } else if ("import".equals(keyword)) {
            field = parseImportField(cursor);
        } else if ("func".equals(keyword)) {
            field = parseFuncField(cursor);
        } else if ("export".equals(keyword)) {
            field = parseExportField(cursor);
        } else if ("start".equals(keyword)) {
            StartField start = new StartField();
            start.function = cursor.expectAtomValue();
            field = start;
        } else {
            throw new WastParseException("Unsupported module field '" + keyword + "'");
        }
        cursor.expectRparen();
        return field;
    }

    /**
     * Parses {@code (type $id? (func (param ..)* (result ..)*))}.
     * {@code (type ...)} 필드를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return type field / 타입 필드
     */
    private static TypeField parseTypeField(TokenCursor cursor) {
        TypeField field = new TypeField();
        field.name = optionalName(cursor);
        cursor.expectLparen();
        cursor.expectAtom("func");
        TypeUse use = parseTypeUse(cursor, false);
        cursor.expectRparen();
        field.params = use.params;
        field.results = use.results;
        return field;
    }

    /**
     * Parses {@code (import "m" "n" (func $id? typeuse))}.
     * {@code (import ...)} 필드를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return import field / 가져오기 필드
     */
    private static ImportField parseImportField(TokenCursor cursor) {
        ImportField field = new ImportField();
        field.module = decodeName(cursor.expectString());
        field.name = decodeName(cursor.expectString());
        cursor.expectLparen();
        String kind = cursor.expectAtomValue();
        if (!"func".equals(kind)) {
            throw new WastParseException("Unsupported import kind '" + kind + "' in this step");
        }
        field.kind = 0;
        field.functionName = optionalName(cursor);
        field.typeUse = parseTypeUse(cursor, true);
        cursor.expectRparen();
        return field;
    }

    /**
     * Parses a function field with inline exports or imports.
     * 인라인 export/import 가 있는 함수 필드를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return function field / 함수 필드
     */
    private static FuncField parseFuncField(TokenCursor cursor) {
        FuncField field = new FuncField();
        field.name = optionalName(cursor);
        while (cursor.atLparenAtom("export")) {
            cursor.expectLparen();
            cursor.expectAtom("export");
            field.inlineExports.add(decodeName(cursor.expectString()));
            cursor.expectRparen();
        }
        if (cursor.atLparenAtom("import")) {
            cursor.expectLparen();
            cursor.expectAtom("import");
            field.importModule = decodeName(cursor.expectString());
            field.importName = decodeName(cursor.expectString());
            cursor.expectRparen();
        }
        field.typeUse = parseTypeUse(cursor, true);
        while (cursor.atLparenAtom("local")) {
            cursor.expectLparen();
            cursor.expectAtom("local");
            parseParams(cursor, field.locals);
            cursor.expectRparen();
        }
        if (cursor.atRparen()) {
            return field;
        }
        throw new WastParseException("Function instructions are handled by the next step");
    }

    /**
     * Parses {@code (export "name" (func|table|memory|global index))}.
     * {@code (export ...)} 필드를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return export field / 내보내기 필드
     */
    private static ExportField parseExportField(TokenCursor cursor) {
        ExportField field = new ExportField();
        field.name = decodeName(cursor.expectString());
        cursor.expectLparen();
        String kind = cursor.expectAtomValue();
        if ("func".equals(kind)) {
            field.kind = 0;
        } else if ("table".equals(kind)) {
            field.kind = 1;
        } else if ("memory".equals(kind)) {
            field.kind = 2;
        } else if ("global".equals(kind)) {
            field.kind = 3;
        } else {
            throw new WastParseException("Unknown export kind '" + kind + "'");
        }
        field.target = cursor.expectAtomValue();
        cursor.expectRparen();
        return field;
    }

    /**
     * Parses a type use: an optional {@code (type x)} followed by inline
     * parameter and result declarations.
     * 타입 사용을 해석한다: 선택적 {@code (type x)} 뒤에 인라인 매개변수·결과 선언.
     *
     * @param cursor token cursor / 토큰 커서
     * @param withNames whether parameters may carry identifiers / 매개변수 이름 허용 여부
     * @return type use / 타입 사용
     */
    private static TypeUse parseTypeUse(TokenCursor cursor, boolean withNames) {
        TypeUse use = new TypeUse();
        if (cursor.acceptLparenAtom("type")) {
            use.typeRef = cursor.expectAtomValue();
            cursor.expectRparen();
        }
        while (cursor.atLparenAtom("param")) {
            cursor.expectLparen();
            cursor.expectAtom("param");
            parseParams(cursor, use.params);
            cursor.expectRparen();
        }
        while (cursor.atLparenAtom("result")) {
            cursor.expectLparen();
            cursor.expectAtom("result");
            while (!cursor.atRparen()) {
                use.results.add(Integer.valueOf(valueTypeCode(cursor.expectAtomValue())));
            }
            cursor.expectRparen();
        }
        return use;
    }

    /**
     * Parses type atoms inside a param or local declaration, binding an
     * identifier to the first following type.
     * param·local 선언 안의 타입 원자를 해석하고, 이름을 뒤따르는 첫 타입에 연결한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @param into destination list / 대상 목록
     */
    private static void parseParams(TokenCursor cursor, List<Param> into) {
        String pendingName = null;
        while (!cursor.atRparen()) {
            String atom = cursor.expectAtomValue();
            if (atom.startsWith("$")) {
                pendingName = atom;
            } else {
                into.add(new Param(pendingName, valueTypeCode(atom)));
                pendingName = null;
            }
        }
    }

    /**
     * Parses a value type keyword or fails.
     * 값 타입 키워드를 해석하거나 실패한다.
     *
     * @param atom keyword / 키워드
     * @return binary code / 바이너리 코드
     */
    private static int valueTypeCode(String atom) {
        int code = Numbers.parseValueTypeCode(atom);
        if (code < 0) {
            throw new WastParseException("Unknown value type: " + atom);
        }
        return code;
    }

    /**
     * Reads an optional identifier.
     * 선택적 이름을 읽는다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return {@code $name} or null / {@code $name} 또는 null
     */
    private static String optionalName(TokenCursor cursor) {
        if (cursor.atOtherAtom() && cursor.peek().getText().startsWith("$")) {
            return cursor.next().getText();
        }
        return null;
    }

    /**
     * Decodes a name string as UTF-8.
     * 이름 문자열을 UTF-8 로 해독한다.
     *
     * @param bytes raw name bytes / 원시 이름 바이트
     * @return text / 문자열
     */
    private static String decodeName(byte[] bytes) {
        try {
            return new String(bytes, "UTF-8");
        } catch (java.io.UnsupportedEncodingException impossible) {
            throw new IllegalStateException("UTF-8 is unavailable");
        }
    }

    /**
     * Encodes parsed fields into a binary module.
     * 해석한 필드를 바이너리 모듈로 인코딩한다.
     *
     * @param fields module fields in source order / 원본 순서의 모듈 필드
     * @return binary module / 바이너리 모듈
     */
    private static byte[] encode(List<Field> fields) {
        // 1. 타입 공간과 함수 공간을 만든다.
        List<FunctionSignature> types = new ArrayList<FunctionSignature>();
        NameSpace typeNames = new NameSpace();
        NameSpace functionNames = new NameSpace();
        NameSpace tableNames = new NameSpace();
        NameSpace memoryNames = new NameSpace();
        NameSpace globalNames = new NameSpace();
        List<TypeField> explicitTypes = new ArrayList<TypeField>();
        List<FuncEntry> functions = new ArrayList<FuncEntry>();
        List<ExportEntry> exports = new ArrayList<ExportEntry>();
        StartField start = null;
        List<ImportField> imports = new ArrayList<ImportField>();
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field instanceof TypeField) {
                TypeField type = (TypeField) field;
                typeNames.define(type.name);
                explicitTypes.add(type);
                types.add(new FunctionSignature(type.params, type.results));
            }
        }
        // 함수 인덱스는 가져온 함수가 먼저, 정의된 함수가 뒤에 온다.
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field instanceof ImportField) {
                ImportField entry = (ImportField) field;
                imports.add(entry);
                functions.add(new FuncEntry(functionNames.define(entry.functionName), entry, null));
            } else if (field instanceof FuncField && ((FuncField) field).importModule != null) {
                FuncField entry = (FuncField) field;
                functions.add(new FuncEntry(functionNames.define(entry.name), null, entry));
            }
        }
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field instanceof FuncField && ((FuncField) field).importModule == null) {
                FuncField entry = (FuncField) field;
                functions.add(new FuncEntry(functionNames.define(entry.name), null, entry));
            }
        }
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field instanceof ExportField) {
                ExportField entry = (ExportField) field;
                exports.add(new ExportEntry(entry.name, entry.kind, entry.target));
            } else if (field instanceof StartField) {
                start = (StartField) field;
            }
        }
        // 2. 각 함수의 타입을 확정하며 인라인 타입을 뒤에 삽입한다.
        List<Integer> definedTypeIndices = new ArrayList<Integer>();
        for (int index = 0; index < functions.size(); index++) {
            FuncEntry entry = functions.get(index);
            TypeUse use = entry.importEntry != null ? entry.importEntry.typeUse : entry.definition.typeUse;
            int typeIndex = resolveTypeUse(use, typeNames, types);
            entry.typeIndex = typeIndex;
            if (entry.definition != null && entry.definition.importModule == null) {
                definedTypeIndices.add(Integer.valueOf(typeIndex));
            }
        }
        // 인라인 내보내기를 함수 인덱스와 함께 등록한다.
        for (int index = 0; index < functions.size(); index++) {
            FuncEntry entry = functions.get(index);
            if (entry.definition != null) {
                for (int item = 0; item < entry.definition.inlineExports.size(); item++) {
                    exports.add(new ExportEntry(entry.definition.inlineExports.get(item), 0,
                            Integer.toString(entry.index)));
                }
            }
        }
        // 3. 섹션을 차례로 만든다.
        BinaryWriter module = new BinaryWriter();
        module.raw(new byte[] { 0, 'a', 's', 'm', 1, 0, 0, 0 });
        BinaryWriter typeSection = new BinaryWriter();
        typeSection.u32(types.size());
        for (int index = 0; index < types.size(); index++) {
            FunctionSignature signature = types.get(index);
            typeSection.u8(FUNC_FORM);
            typeSection.u32(signature.params.size());
            for (int item = 0; item < signature.params.size(); item++) {
                typeSection.u8(signature.params.get(item).intValue());
            }
            typeSection.u32(signature.results.size());
            for (int item = 0; item < signature.results.size(); item++) {
                typeSection.u8(signature.results.get(item).intValue());
            }
        }
        writeSection(module, 1, typeSection);
        if (!imports.isEmpty() || hasInlineImports(functions)) {
            BinaryWriter importSection = new BinaryWriter();
            int count = 0;
            for (int index = 0; index < functions.size(); index++) {
                if (functions.get(index).importEntry != null || functions.get(index).definition != null
                        && functions.get(index).definition.importModule != null) {
                    count++;
                }
            }
            importSection.u32(count);
            for (int index = 0; index < functions.size(); index++) {
                FuncEntry entry = functions.get(index);
                String moduleName;
                String fieldName;
                if (entry.importEntry != null) {
                    moduleName = entry.importEntry.module;
                    fieldName = entry.importEntry.name;
                } else if (entry.definition != null && entry.definition.importModule != null) {
                    moduleName = entry.definition.importModule;
                    fieldName = entry.definition.importName;
                } else {
                    continue;
                }
                importSection.name(moduleName);
                importSection.name(fieldName);
                importSection.u8(0);
                importSection.u32(entry.typeIndex);
            }
            writeSection(module, 2, importSection);
        }
        if (!definedTypeIndices.isEmpty()) {
            BinaryWriter functionSection = new BinaryWriter();
            functionSection.u32(definedTypeIndices.size());
            for (int index = 0; index < definedTypeIndices.size(); index++) {
                functionSection.u32(definedTypeIndices.get(index).intValue());
            }
            writeSection(module, 3, functionSection);
        }
        if (!exports.isEmpty()) {
            BinaryWriter exportSection = new BinaryWriter();
            exportSection.u32(exports.size());
            for (int index = 0; index < exports.size(); index++) {
                ExportEntry entry = exports.get(index);
                exportSection.name(entry.name);
                exportSection.u8(entry.kind);
                int target;
                if (entry.target instanceof Integer) {
                    target = ((Integer) entry.target).intValue();
                } else if (entry.kind == 0) {
                    target = functionNames.resolve((String) entry.target);
                } else if (entry.kind == 1) {
                    target = tableNames.resolve((String) entry.target);
                } else if (entry.kind == 2) {
                    target = memoryNames.resolve((String) entry.target);
                } else {
                    target = globalNames.resolve((String) entry.target);
                }
                exportSection.u32(target);
            }
            writeSection(module, 7, exportSection);
        }
        if (start != null) {
            BinaryWriter startSection = new BinaryWriter();
            startSection.u32(functionNames.resolve(start.function));
            writeSection(module, 8, startSection);
        }
        BinaryWriter codeSection = new BinaryWriter();
        int defined = 0;
        for (int index = 0; index < functions.size(); index++) {
            if (functions.get(index).definition != null && functions.get(index).definition.importModule == null) {
                defined++;
            }
        }
        codeSection.u32(defined);
        for (int index = 0; index < functions.size(); index++) {
            FuncEntry entry = functions.get(index);
            if (entry.definition == null || entry.definition.importModule != null) {
                continue;
            }
            BinaryWriter body = new BinaryWriter();
            writeLocals(body, entry.definition.locals);
            body.u8(0x0b);
            codeSection.vector(body.toByteArray());
        }
        if (defined > 0) {
            writeSection(module, 10, codeSection);
        }
        return module.toByteArray();
    }

    /**
     * Checks whether any function carries an inline import.
     * 인라인 가져오기가 있는 함수가 있는지 확인한다.
     *
     * @param functions function entries / 함수 항목
     * @return true when one exists / 하나라도 있으면 true
     */
    private static boolean hasInlineImports(List<FuncEntry> functions) {
        for (int index = 0; index < functions.size(); index++) {
            FuncEntry entry = functions.get(index);
            if (entry.definition != null && entry.definition.importModule != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * Resolves a type use to an existing or appended type index.
     * 타입 사용을 기존 또는 새로 붙인 타입 인덱스로 확정한다.
     *
     * @param use type use / 타입 사용
     * @param typeNames explicit type names / 명시 타입 이름
     * @param types current type list / 현재 타입 목록
     * @return type index / 타입 인덱스
     */
    private static int resolveTypeUse(TypeUse use, NameSpace typeNames, List<FunctionSignature> types) {
        FunctionSignature inline = new FunctionSignature(use.params, use.results);
        if (use.typeRef != null) {
            int index = typeNames.resolve(use.typeRef);
            if (index < 0 || index >= types.size()) {
                throw new WastParseException("Unknown type index " + use.typeRef);
            }
            if ((!use.params.isEmpty() || !use.results.isEmpty()) && !types.get(index).equals(inline)) {
                throw new WastParseException("Inline function type does not match type " + use.typeRef);
            }
            return index;
        }
        for (int index = 0; index < types.size(); index++) {
            if (types.get(index).equals(inline)) {
                return index;
            }
        }
        types.add(inline);
        return types.size() - 1;
    }

    /**
     * Encodes local declarations as groups.
     * 지역 변수 선언을 그룹으로 인코딩한다.
     *
     * @param body function body writer / 함수 몸체 기록기
     * @param locals local declarations / 지역 변수 선언
     */
    private static void writeLocals(BinaryWriter body, List<Param> locals) {
        List<int[]> groups = new ArrayList<int[]>();
        for (int index = 0; index < locals.size(); index++) {
            int code = locals.get(index).type;
            if (!groups.isEmpty() && groups.get(groups.size() - 1)[1] == code) {
                groups.get(groups.size() - 1)[0]++;
            } else {
                groups.add(new int[] { 1, code });
            }
        }
        body.u32(groups.size());
        for (int index = 0; index < groups.size(); index++) {
            body.u32(groups.get(index)[0]);
            body.u8(groups.get(index)[1]);
        }
    }

    /**
     * Writes one section with its id and payload length.
     * 섹션 하나를 번호와 본문 길이와 함께 쓴다.
     *
     * @param module module writer / 모듈 기록기
     * @param id section id / 섹션 번호
     * @param payload section payload / 섹션 본문
     */
    private static void writeSection(BinaryWriter module, int id, BinaryWriter payload) {
        module.u8(id);
        module.u32(payload.size());
        module.raw(payload.toByteArray());
    }

    /** Marker interface for parsed module fields. / 해석한 모듈 필드의 표식 인터페이스. */
    private interface Field {
    }

    /** Explicit type field. / 명시 타입 필드. */
    private static final class TypeField implements Field {
        /** Optional identifier. / 선택적 이름. */
        private String name;

        /** Parameter declarations. / 매개변수 선언. */
        private List<Param> params;

        /** Result type codes. / 결과 타입 코드. */
        private List<Integer> results;
    }

    /** Import field. / 가져오기 필드. */
    private static final class ImportField implements Field {
        /** Module name. / 모듈 이름. */
        private String module;

        /** Field name. / 필드 이름. */
        private String name;

        /** External kind byte. / 외부 종류 바이트. */
        private int kind;

        /** Imported function identifier. / 가져온 함수 이름. */
        private String functionName;

        /** Imported function type. / 가져온 함수 타입. */
        private TypeUse typeUse;
    }

    /** Function field. / 함수 필드. */
    private static final class FuncField implements Field {
        /** Optional identifier. / 선택적 이름. */
        private String name;

        /** Inline export names. / 인라인 내보내기 이름. */
        private final List<String> inlineExports = new ArrayList<String>();

        /** Inline import module name or null. / 인라인 가져오기 모듈 이름 또는 null. */
        private String importModule;

        /** Inline import field name. / 인라인 가져오기 필드 이름. */
        private String importName;

        /** Function type use. / 함수 타입 사용. */
        private TypeUse typeUse;

        /** Local declarations without the parameters. / 매개변수를 뺀 지역 변수 선언. */
        private final List<Param> locals = new ArrayList<Param>();
    }

    /** Export field. / 내보내기 필드. */
    private static final class ExportField implements Field {
        /** Export name. / 내보내기 이름. */
        private String name;

        /** External kind byte. / 외부 종류 바이트. */
        private int kind;

        /** Target identifier or number. / 대상 이름 또는 숫자. */
        private String target;
    }

    /** Start field. / 시작 필드. */
    private static final class StartField implements Field {
        /** Start function identifier or number. / 시작 함수 이름 또는 숫자. */
        private String function;
    }

    /** Type use with an optional index and inline declarations. / 인덱스와 인라인 선언이 있는 타입 사용. */
    private static final class TypeUse {
        /** Referenced type identifier or number, or null. / 참조 타입 이름·숫자 또는 null. */
        private String typeRef;

        /** Inline parameters. / 인라인 매개변수. */
        private final List<Param> params = new ArrayList<Param>();

        /** Inline results. / 인라인 결과. */
        private final List<Integer> results = new ArrayList<Integer>();
    }

    /** One parameter or local declaration. / 매개변수 또는 지역 변수 선언 하나. */
    private static final class Param {
        /** Optional identifier. / 선택적 이름. */
        private final String name;

        /** Value type code. / 값 타입 코드. */
        private final int type;

        /**
         * Creates a declaration.
         * 선언을 만든다.
         *
         * @param name optional name / 선택적 이름
         * @param type value type code / 값 타입 코드
         */
        Param(String name, int type) {
            this.name = name;
            this.type = type;
        }
    }

    /** Function signature used for type deduplication. / 타입 중복 제거에 쓰는 함수 시그니처. */
    private static final class FunctionSignature {
        /** Parameter type codes. / 매개변수 타입 코드. */
        private final List<Integer> params;

        /** Result type codes. / 결과 타입 코드. */
        private final List<Integer> results;

        /**
         * Creates a signature from declarations.
         * 선언으로 시그니처를 만든다.
         *
         * @param params parameters / 매개변수
         * @param results results / 결과
         */
        FunctionSignature(List<Param> params, List<Integer> results) {
            this.params = new ArrayList<Integer>();
            for (int index = 0; index < params.size(); index++) {
                this.params.add(Integer.valueOf(params.get(index).type));
            }
            this.results = new ArrayList<Integer>(results);
        }

        /**
         * Compares parameter and result codes.
         * 매개변수와 결과 코드를 비교한다.
         *
         * @param other other object / 다른 객체
         * @return true when equal / 같으면 true
         */
        public boolean equals(Object other) {
            if (!(other instanceof FunctionSignature)) {
                return false;
            }
            FunctionSignature that = (FunctionSignature) other;
            return params.equals(that.params) && results.equals(that.results);
        }

        /**
         * Hashes parameter and result codes.
         * 매개변수와 결과 코드로 해시한다.
         *
         * @return hash value / 해시 값
         */
        public int hashCode() {
            return params.hashCode() * 31 + results.hashCode();
        }
    }

    /** One function in the index space, imported or defined. / 인덱스 공간의 함수 하나, 가져왔거나 정의됨. */
    private static final class FuncEntry {
        /** Function index. / 함수 인덱스. */
        private final int index;

        /** Import field when imported by an import field. / import 필드로 가져온 경우 그 필드. */
        private final ImportField importEntry;

        /** Function field when defined or inline-imported. / 정의되었거나 인라인 가져오기인 경우 함수 필드. */
        private final FuncField definition;

        /** Resolved type index. / 확정한 타입 인덱스. */
        private int typeIndex;

        /**
         * Creates an entry.
         * 항목을 만든다.
         *
         * @param index function index / 함수 인덱스
         * @param importEntry import field or null / 가져오기 필드 또는 null
         * @param definition function field or null / 함수 필드 또는 null
         */
        FuncEntry(int index, ImportField importEntry, FuncField definition) {
            this.index = index;
            this.importEntry = importEntry;
            this.definition = definition;
        }
    }

    /** One export to encode. / 인코딩할 내보내기 하나. */
    private static final class ExportEntry {
        /** Export name. / 내보내기 이름. */
        private final String name;

        /** External kind byte. / 외부 종류 바이트. */
        private final int kind;

        /** Target identifier, number text or resolved function index. / 대상 이름, 숫자 텍스트, 확정 함수 인덱스. */
        private final Object target;

        /**
         * Creates an export entry.
         * 내보내기 항목을 만든다.
         *
         * @param name export name / 내보내기 이름
         * @param kind external kind / 외부 종류
         * @param target target / 대상
         */
        ExportEntry(String name, int kind, Object target) {
            this.name = name;
            this.kind = kind;
            this.target = target;
        }
    }
}
