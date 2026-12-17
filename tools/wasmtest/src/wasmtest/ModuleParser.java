package wasmtest;

import java.util.ArrayList;
import java.util.List;

/**
 * Parses the fields of a text-format module and encodes them into the
 * WebAssembly binary format. It covers type, import, function, table, memory,
 * global, export, start, element and data fields, including the inline
 * import/export abbreviations, inline data and element segments, and the
 * implicit type insertion for inline function signatures.
 * <p>
 * 텍스트 형식 모듈의 필드를 해석해 WebAssembly 바이너리 형식으로 인코딩한다.
 * type·import·func·table·memory·global·export·start·elem·data 필드를 다루며,
 * 인라인 import/export 축약, 인라인 데이터·요소 세그먼트, 인라인 함수 시그니처의
 * 암시적 타입 삽입을 포함한다.
 */
public final class ModuleParser {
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
        } else if ("table".equals(keyword)) {
            field = parseTableField(cursor);
        } else if ("memory".equals(keyword)) {
            field = parseMemoryField(cursor);
        } else if ("global".equals(keyword)) {
            field = parseGlobalField(cursor);
        } else if ("export".equals(keyword)) {
            field = parseExportField(cursor);
        } else if ("start".equals(keyword)) {
            StartField start = new StartField();
            start.function = cursor.expectAtomValue();
            field = start;
        } else if ("elem".equals(keyword)) {
            field = parseElemField(cursor);
        } else if ("data".equals(keyword)) {
            field = parseDataField(cursor);
        } else {
            throw new WastParseException("Unsupported module field: " + keyword);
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
        TypeUse use = parseTypeUse(cursor);
        cursor.expectRparen();
        field.params = use.params;
        field.results = use.results;
        return field;
    }

    /**
     * Parses {@code (import "m" "n" (kind $id? descriptor))}.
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
        if ("func".equals(kind)) {
            field.kind = 0;
            field.targetName = optionalName(cursor);
            field.typeUse = parseTypeUse(cursor);
        } else if ("table".equals(kind)) {
            field.kind = 1;
            field.targetName = optionalName(cursor);
            field.tableType = parseTableType(cursor);
        } else if ("memory".equals(kind)) {
            field.kind = 2;
            field.targetName = optionalName(cursor);
            field.memoryLimits = parseLimits(cursor);
        } else if ("global".equals(kind)) {
            field.kind = 3;
            field.targetName = optionalName(cursor);
            field.globalType = parseGlobalType(cursor);
        } else {
            throw new WastParseException("Unsupported import kind: " + kind);
        }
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
        parseInlineExports(cursor, field.inlineExports);
        parseInlineImport(cursor, field);
        field.typeUse = parseTypeUse(cursor);
        while (cursor.atLparenAtom("local")) {
            cursor.expectLparen();
            cursor.expectAtom("local");
            parseParams(cursor, field.locals);
            cursor.expectRparen();
        }
        while (cursor.atLparen()) {
            parseFolded(cursor, field.body);
        }
        if (cursor.atOtherAtom()) {
            throw new WastParseException("Flat instructions are handled by the next step");
        }
        return field;
    }

    /**
     * Parses a table field, including the inline element abbreviation.
     * 인라인 요소 축약을 포함한 테이블 필드를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return table field / 테이블 필드
     */
    private static TableField parseTableField(TokenCursor cursor) {
        TableField field = new TableField();
        field.name = optionalName(cursor);
        parseInlineExports(cursor, field.inlineExports);
        parseInlineImport(cursor, field);
        if (cursor.atOtherAtom() && !isNumber(cursor.peek().getText())) {
            // (table $id? reftype (elem funcidx*)) 축약
            field.elementType = valueTypeCode(cursor.next().getText());
            cursor.expectLparen();
            cursor.expectAtom("elem");
            while (!cursor.atRparen()) {
                field.inlineElem.add(cursor.expectAtomValue());
            }
            cursor.expectRparen();
        } else {
            field.tableType = parseTableType(cursor);
        }
        return field;
    }

    /**
     * Parses a memory field, including the inline data abbreviation.
     * 인라인 데이터 축약을 포함한 메모리 필드를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return memory field / 메모리 필드
     */
    private static MemoryField parseMemoryField(TokenCursor cursor) {
        MemoryField field = new MemoryField();
        field.name = optionalName(cursor);
        parseInlineExports(cursor, field.inlineExports);
        parseInlineImport(cursor, field);
        if (cursor.atLparenAtom("data")) {
            // (memory $id? (data string*)) 축약: 길이에 맞는 최소·최대 페이지
            cursor.expectLparen();
            cursor.expectAtom("data");
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            while (!cursor.atRparen()) {
                byte[] part = cursor.expectString();
                bytes.write(part, 0, part.length);
            }
            cursor.expectRparen();
            field.inlineData = bytes.toByteArray();
            int pages = (field.inlineData.length + 65535) / 65536;
            field.limits = new int[] { pages, pages };
        } else {
            field.limits = parseLimits(cursor);
        }
        return field;
    }

    /**
     * Parses a global field.
     * 전역 필드를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return global field / 전역 필드
     */
    private static GlobalField parseGlobalField(TokenCursor cursor) {
        GlobalField field = new GlobalField();
        field.name = optionalName(cursor);
        parseInlineExports(cursor, field.inlineExports);
        parseInlineImport(cursor, field);
        field.globalType = parseGlobalType(cursor);
        if (field.importModule == null) {
            while (cursor.atLparen()) {
                parseFolded(cursor, field.init);
            }
        }
        return field;
    }

    /**
     * Parses {@code (export "name" (kind index))}.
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
            throw new WastParseException("Unknown export kind: " + kind);
        }
        field.target = cursor.expectAtomValue();
        cursor.expectRparen();
        return field;
    }

    /**
     * Parses an element segment in index or expression form.
     * 인덱스 또는 식 형식의 요소 세그먼트를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return element field / 요소 필드
     */
    private static ElemField parseElemField(TokenCursor cursor) {
        ElemField field = new ElemField();
        field.name = optionalName(cursor);
        if (cursor.atOtherAtom() && "declare".equals(cursor.peek().getText())) {
            cursor.next();
            field.mode = 2;
        }
        if (field.mode != 2 && cursor.atLparenAtom("table")) {
            cursor.expectLparen();
            cursor.expectAtom("table");
            field.tableRef = cursor.expectAtomValue();
            cursor.expectRparen();
        }
        if (field.mode != 2 && cursor.atLparen() && !cursor.atLparenAtom("item") && !cursor.atLparenAtom("ref.func")) {
            if (cursor.atLparenAtom("offset")) {
                cursor.expectLparen();
                cursor.expectAtom("offset");
                while (cursor.atLparen()) {
                    parseFolded(cursor, field.offset);
                }
                cursor.expectRparen();
            } else {
                parseFolded(cursor, field.offset);
            }
            field.mode = 0;
        } else if (field.mode != 2) {
            field.mode = 1;
        }
        if (cursor.atOtherAtom() && "func".equals(cursor.peek().getText())) {
            cursor.next();
            field.type = 0x70;
            while (!cursor.atRparen()) {
                field.funcRefs.add(cursor.expectAtomValue());
            }
        } else if (cursor.atOtherAtom() && ("funcref".equals(cursor.peek().getText())
                || "externref".equals(cursor.peek().getText()))) {
            field.type = valueTypeCode(cursor.expectAtomValue());
            while (!cursor.atRparen()) {
                field.expressions.add(parseFoldedItem(cursor));
            }
        } else if (cursor.atLparen()) {
            field.type = 0x70;
            while (!cursor.atRparen()) {
                field.expressions.add(parseFoldedItem(cursor));
            }
        } else {
            field.type = 0x70;
            while (!cursor.atRparen()) {
                field.funcRefs.add(cursor.expectAtomValue());
            }
        }
        return field;
    }

    /**
     * Parses one element expression, unwrapping {@code (item ...)}.
     * {@code (item ...)} 를 벗겨 요소 식 하나를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return expression instructions / 식 명령
     */
    private static List<Instr> parseFoldedItem(TokenCursor cursor) {
        List<Instr> parsed = new ArrayList<Instr>();
        parseFolded(cursor, parsed);
        if (parsed.size() == 1 && "item".equals(parsed.get(0).getOp())) {
            return parsed.get(0).getBody();
        }
        return parsed;
    }

    /**
     * Parses a data segment.
     * 데이터 세그먼트를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return data field / 데이터 필드
     */
    private static DataField parseDataField(TokenCursor cursor) {
        DataField field = new DataField();
        field.name = optionalName(cursor);
        if (cursor.atLparenAtom("memory")) {
            cursor.expectLparen();
            cursor.expectAtom("memory");
            field.memoryRef = cursor.expectAtomValue();
            cursor.expectRparen();
        }
        if (cursor.atLparen()) {
            field.mode = 0;
            if (cursor.atLparenAtom("offset")) {
                cursor.expectLparen();
                cursor.expectAtom("offset");
                while (cursor.atLparen()) {
                    parseFolded(cursor, field.offset);
                }
                cursor.expectRparen();
            } else {
                parseFolded(cursor, field.offset);
            }
        } else {
            field.mode = 1;
        }
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        while (!cursor.atRparen()) {
            byte[] part = cursor.expectString();
            bytes.write(part, 0, part.length);
        }
        field.bytes = bytes.toByteArray();
        return field;
    }

    /**
     * Parses inline export clauses.
     * 인라인 내보내기 절을 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @param into destination names / 대상 이름 목록
     */
    private static void parseInlineExports(TokenCursor cursor, List<String> into) {
        while (cursor.atLparenAtom("export")) {
            cursor.expectLparen();
            cursor.expectAtom("export");
            into.add(decodeName(cursor.expectString()));
            cursor.expectRparen();
        }
    }

    /**
     * Parses an optional inline import clause.
     * 선택적 인라인 가져오기 절을 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @param field function, table, memory or global field / 함수·테이블·메모리·전역 필드
     */
    private static void parseInlineImport(TokenCursor cursor, Importable field) {
        if (cursor.atLparenAtom("import")) {
            cursor.expectLparen();
            cursor.expectAtom("import");
            field.setImportModule(decodeName(cursor.expectString()));
            field.setImportName(decodeName(cursor.expectString()));
            cursor.expectRparen();
        }
    }

    /**
     * Parses a type use: an optional {@code (type x)} followed by inline
     * parameter and result declarations.
     * 타입 사용을 해석한다: 선택적 {@code (type x)} 뒤에 인라인 매개변수·결과 선언.
     *
     * @param cursor token cursor / 토큰 커서
     * @return type use / 타입 사용
     */
    private static TypeUse parseTypeUse(TokenCursor cursor) {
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
     * Parses a table type: limits followed by a reference type.
     * 테이블 타입을 해석한다: 한도 뒤에 참조 타입.
     *
     * @param cursor token cursor / 토큰 커서
     * @return element type code and limits / 원소 타입 코드와 한도
     */
    private static TableTypeText parseTableType(TokenCursor cursor) {
        int first = Numbers.parseI32(cursor.expectAtomValue());
        int second = -1;
        if (cursor.atOtherAtom() && isNumber(cursor.peek().getText())) {
            second = Numbers.parseI32(cursor.next().getText());
        }
        int element = valueTypeCode(cursor.expectAtomValue());
        return new TableTypeText(element, first, second);
    }

    /**
     * Parses limits: minimum and optional maximum.
     * 한도를 해석한다: 최솟값과 선택적 최댓값.
     *
     * @param cursor token cursor / 토큰 커서
     * @return { minimum, maximum or -1 } / { 최솟값, 최댓값 또는 -1 }
     */
    private static int[] parseLimits(TokenCursor cursor) {
        int minimum = Numbers.parseI32(cursor.expectAtomValue());
        int maximum = -1;
        if (cursor.atOtherAtom() && isNumber(cursor.peek().getText())) {
            maximum = Numbers.parseI32(cursor.next().getText());
        }
        return new int[] { minimum, maximum };
    }

    /**
     * Parses a global type: a value type or {@code (mut valtype)}.
     * 전역 타입을 해석한다: 값 타입 또는 {@code (mut valtype)}.
     *
     * @param cursor token cursor / 토큰 커서
     * @return type code and mutability / 타입 코드와 가변성
     */
    private static GlobalTypeText parseGlobalType(TokenCursor cursor) {
        if (cursor.atLparenAtom("mut")) {
            cursor.expectLparen();
            cursor.expectAtom("mut");
            int type = valueTypeCode(cursor.expectAtomValue());
            cursor.expectRparen();
            return new GlobalTypeText(type, true);
        }
        return new GlobalTypeText(valueTypeCode(cursor.expectAtomValue()), false);
    }

    /**
     * Parses one folded instruction, including nested folded instructions.
     * 중첩 접힌 명령을 포함해 접힌 명령 하나를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @param out destination instruction list / 대상 명령 목록
     */
    private static void parseFolded(TokenCursor cursor, List<Instr> out) {
        cursor.expectLparen();
        String op = cursor.expectAtomValue();
        Instr instruction = new Instr(op);
        while (cursor.atOtherAtom()) {
            instruction.getImmediates().add(cursor.next().getText());
        }
        if ("if".equals(op)) {
            List<Instr> thenBody = new ArrayList<Instr>();
            List<Instr> elseBody = new ArrayList<Instr>();
            while (cursor.atLparen()) {
                if (cursor.atLparenAtom("then")) {
                    cursor.expectLparen();
                    cursor.expectAtom("then");
                    while (cursor.atLparen()) {
                        parseFolded(cursor, thenBody);
                    }
                    cursor.expectRparen();
                } else if (cursor.atLparenAtom("else")) {
                    cursor.expectLparen();
                    cursor.expectAtom("else");
                    while (cursor.atLparen()) {
                        parseFolded(cursor, elseBody);
                    }
                    cursor.expectRparen();
                } else {
                    parseFolded(cursor, thenBody);
                }
            }
            instruction.getBody().addAll(thenBody);
            instruction.setElseBody(elseBody);
        } else {
            while (cursor.atLparen()) {
                parseFolded(cursor, instruction.getBody());
            }
        }
        cursor.expectRparen();
        out.add(instruction);
    }

    /**
     * Checks whether an atom looks like a number.
     * 원자가 숫자처럼 보이는지 확인한다.
     *
     * @param text atom / 원자
     * @return true when it starts with a digit or sign
     */
    private static boolean isNumber(String text) {
        if (text.length() == 0) {
            return false;
        }
        char first = text.charAt(0);
        return (first >= '0' && first <= '9') || first == '+' || first == '-';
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
        NameSpace typeNames = new NameSpace();
        NameSpace functionNames = new NameSpace();
        NameSpace tableNames = new NameSpace();
        NameSpace memoryNames = new NameSpace();
        NameSpace globalNames = new NameSpace();
        List<FunctionSignature> types = new ArrayList<FunctionSignature>();
        for (int index = 0; index < fields.size(); index++) {
            if (fields.get(index) instanceof TypeField) {
                TypeField type = (TypeField) fields.get(index);
                typeNames.define(type.name);
                types.add(new FunctionSignature(type.params, type.results));
            }
        }
        // 각 인덱스 공간은 가져오기가 먼저, 정의가 뒤에 온다.
        List<FuncEntry> functions = new ArrayList<FuncEntry>();
        List<ItemEntry> tables = new ArrayList<ItemEntry>();
        List<ItemEntry> memories = new ArrayList<ItemEntry>();
        List<ItemEntry> globals = new ArrayList<ItemEntry>();
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field instanceof ImportField) {
                ImportField entry = (ImportField) field;
                if (entry.kind == 0) {
                    functions.add(new FuncEntry(functionNames.define(entry.targetName), entry, null));
                } else if (entry.kind == 1) {
                    entry.index = tableNames.define(entry.targetName);
                tables.add(new ItemEntry(entry.index, entry, null));
                } else if (entry.kind == 2) {
                    memories.add(new ItemEntry(memoryNames.define(entry.targetName), entry, null));
                } else {
                    globals.add(new ItemEntry(globalNames.define(entry.targetName), entry, null));
                }
            } else if (field instanceof FuncField && ((FuncField) field).importModule != null) {
                FuncField entry = (FuncField) field;
                functions.add(new FuncEntry(functionNames.define(entry.name), null, entry));
            } else if (field instanceof TableField && ((TableField) field).importModule != null) {
                TableField entry = (TableField) field;
                entry.index = tableNames.define(entry.name);
                tables.add(new ItemEntry(entry.index, null, entry));
            } else if (field instanceof MemoryField && ((MemoryField) field).importModule != null) {
                MemoryField entry = (MemoryField) field;
                memories.add(new ItemEntry(memoryNames.define(entry.name), null, entry));
            } else if (field instanceof GlobalField && ((GlobalField) field).importModule != null) {
                GlobalField entry = (GlobalField) field;
                globals.add(new ItemEntry(globalNames.define(entry.name), null, entry));
            }
        }
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field instanceof FuncField && ((FuncField) field).importModule == null) {
                FuncField entry = (FuncField) field;
                functions.add(new FuncEntry(functionNames.define(entry.name), null, entry));
            } else if (field instanceof TableField && ((TableField) field).importModule == null) {
                TableField entry = (TableField) field;
                entry.index = tableNames.define(entry.name);
                tables.add(new ItemEntry(entry.index, null, entry));
            } else if (field instanceof MemoryField && ((MemoryField) field).importModule == null) {
                MemoryField entry = (MemoryField) field;
                memories.add(new ItemEntry(memoryNames.define(entry.name), null, entry));
            } else if (field instanceof GlobalField && ((GlobalField) field).importModule == null) {
                GlobalField entry = (GlobalField) field;
                globals.add(new ItemEntry(globalNames.define(entry.name), null, entry));
            }
        }
        ModuleNames names = new ModuleNames(typeNames, functionNames, tableNames, memoryNames, globalNames);
        // 함수 타입을 확정하며 인라인 타입을 뒤에 삽입한다.
        List<Integer> definedTypeIndices = new ArrayList<Integer>();
        for (int index = 0; index < functions.size(); index++) {
            FuncEntry entry = functions.get(index);
            TypeUse use = entry.importEntry != null ? entry.importEntry.typeUse : entry.definition.typeUse;
            entry.typeIndex = resolveTypeUse(use, typeNames, types);
            if (entry.definition != null && entry.definition.importModule == null) {
                definedTypeIndices.add(Integer.valueOf(entry.typeIndex));
            }
        }
        // 내보내기를 함수·테이블·메모리·전역 인덱스와 함께 모은다.
        List<ExportEntry> exports = new ArrayList<ExportEntry>();
        StartField start = null;
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field instanceof ExportField) {
                ExportField entry = (ExportField) field;
                exports.add(new ExportEntry(entry.name, entry.kind, entry.target, null));
            } else if (field instanceof StartField) {
                start = (StartField) field;
            }
        }
        for (int index = 0; index < functions.size(); index++) {
            if (functions.get(index).definition != null) {
                List<String> inline = functions.get(index).definition.inlineExports;
                for (int item = 0; item < inline.size(); item++) {
                    exports.add(new ExportEntry(inline.get(item), 0, null, Integer.valueOf(functions.get(index).index)));
                }
            }
        }
        addInlineExports(tables, exports, 1);
        addInlineExports(memories, exports, 2);
        addInlineExports(globals, exports, 3);
        // 3. 섹션을 차례로 만든다.
        BinaryWriter module = new BinaryWriter();
        module.raw(new byte[] { 0, 'a', 's', 'm', 1, 0, 0, 0 });
        writeTypeSection(module, types);
        writeImportSection(module, functions, tables, memories, globals, names);
        if (!definedTypeIndices.isEmpty()) {
            BinaryWriter section = new BinaryWriter();
            section.u32(definedTypeIndices.size());
            for (int index = 0; index < definedTypeIndices.size(); index++) {
                section.u32(definedTypeIndices.get(index).intValue());
            }
            writeSection(module, 3, section);
        }
        writeTableSection(module, tables, names);
        writeMemorySection(module, memories, names);
        writeGlobalSection(module, globals, names);
        if (!exports.isEmpty()) {
            BinaryWriter section = new BinaryWriter();
            section.u32(exports.size());
            for (int index = 0; index < exports.size(); index++) {
                ExportEntry entry = exports.get(index);
                section.name(entry.name);
                section.u8(entry.kind);
                section.u32(entry.resolved != null ? entry.resolved.intValue() : names.space(entry.kind).resolve(entry.target));
            }
            writeSection(module, 7, section);
        }
        if (start != null) {
            BinaryWriter section = new BinaryWriter();
            section.u32(functionNames.resolve(start.function));
            writeSection(module, 8, section);
        }
        writeElementSection(module, fields, names);
        writeDataSection(module, fields, names);
        writeCodeSection(module, functions, names);
        return module.toByteArray();
    }

    /**
     * Adds inline exports of table, memory or global items.
     * 테이블·메모리·전역 항목의 인라인 내보내기를 추가한다.
     *
     * @param items item entries / 항목
     * @param exports export list / 내보내기 목록
     * @param kind external kind / 외부 종류
     */
    private static void addInlineExports(List<ItemEntry> items, List<ExportEntry> exports, int kind) {
        for (int index = 0; index < items.size(); index++) {
            List<String> inline = items.get(index).inlineExports();
            for (int item = 0; item < inline.size(); item++) {
                exports.add(new ExportEntry(inline.get(item), kind, null, Integer.valueOf(items.get(index).index)));
            }
        }
    }

    /**
     * Writes the type section.
     * 타입 섹션을 쓴다.
     *
     * @param module module writer / 모듈 기록기
     * @param types function types / 함수 타입
     */
    private static void writeTypeSection(BinaryWriter module, List<FunctionSignature> types) {
        if (types.isEmpty()) {
            return;
        }
        BinaryWriter section = new BinaryWriter();
        section.u32(types.size());
        for (int index = 0; index < types.size(); index++) {
            FunctionSignature signature = types.get(index);
            section.u8(FUNC_FORM);
            section.u32(signature.params.size());
            for (int item = 0; item < signature.params.size(); item++) {
                section.u8(signature.params.get(item).intValue());
            }
            section.u32(signature.results.size());
            for (int item = 0; item < signature.results.size(); item++) {
                section.u8(signature.results.get(item).intValue());
            }
        }
        writeSection(module, 1, section);
    }

    /**
     * Writes the import section for all four kinds in index order.
     * 네 종류의 가져오기를 인덱스 순서로 가져오기 섹션에 쓴다.
     *
     * @param module module writer / 모듈 기록기
     * @param functions function entries / 함수 항목
     * @param tables table entries / 테이블 항목
     * @param memories memory entries / 메모리 항목
     * @param globals global entries / 전역 항목
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void writeImportSection(BinaryWriter module, List<FuncEntry> functions,
            List<ItemEntry> tables, List<ItemEntry> memories, List<ItemEntry> globals, ModuleNames names) {
        List<ImportEntry> imports = new ArrayList<ImportEntry>();
        for (int index = 0; index < functions.size(); index++) {
            FuncEntry entry = functions.get(index);
            if (entry.importEntry != null) {
                imports.add(new ImportEntry(entry.importEntry.module, entry.importEntry.name, 0, entry.typeIndex));
            } else if (entry.definition != null && entry.definition.importModule != null) {
                imports.add(new ImportEntry(entry.definition.importModule, entry.definition.importName, 0, entry.typeIndex));
            }
        }
        collectImports(imports, tables, 1);
        collectImports(imports, memories, 2);
        collectImports(imports, globals, 3);
        if (imports.isEmpty()) {
            return;
        }
        BinaryWriter section = new BinaryWriter();
        section.u32(imports.size());
        for (int index = 0; index < imports.size(); index++) {
            ImportEntry entry = imports.get(index);
            section.name(entry.module);
            section.name(entry.name);
            section.u8(entry.kind);
            if (entry.kind == 0) {
                section.u32(entry.typeIndex);
            } else if (entry.kind == 1) {
                writeItemType(section, entry.item, 1);
            } else if (entry.kind == 2) {
                writeItemType(section, entry.item, 2);
            } else {
                writeItemType(section, entry.item, 3);
            }
        }
        writeSection(module, 2, section);
    }

    /**
     * Collects imports of one item kind.
     * 한 종류 항목의 가져오기를 모은다.
     *
     * @param imports destination / 대상
     * @param items item entries / 항목
     * @param kind external kind / 외부 종류
     */
    private static void collectImports(List<ImportEntry> imports, List<ItemEntry> items, int kind) {
        for (int index = 0; index < items.size(); index++) {
            ItemEntry entry = items.get(index);
            if (entry.importEntry != null) {
                imports.add(new ImportEntry(entry.importEntry.module, entry.importEntry.name, kind, 0, entry));
            } else if (entry.importedInline()) {
                imports.add(new ImportEntry(entry.importModule(), entry.importName(), kind, 0, entry));
            }
        }
    }

    /**
     * Writes one table, memory or global descriptor.
     * 테이블·메모리·전역 설명자 하나를 쓴다.
     *
     * @param section destination writer / 대상 기록기
     * @param entry item entry / 항목
     * @param kind external kind / 외부 종류
     */
    private static void writeItemType(BinaryWriter section, ItemEntry entry, int kind) {
        if (kind == 1) {
            section.u8(entry.tableElementType());
            writeLimits(section, entry.tableType());
        } else if (kind == 2) {
            writeLimits(section, entry.memoryLimits());
        } else {
            section.u8(entry.globalType().type);
            section.u8(entry.globalType().mutable ? 1 : 0);
        }
    }

    /**
     * Writes limits with the flags byte.
     * 플래그 바이트와 함께 한도를 쓴다.
     *
     * @param section destination writer / 대상 기록기
     * @param limits minimum and maximum or -1 / 최솟값과 최댓값 또는 -1
     */
    private static void writeLimits(BinaryWriter section, int[] limits) {
        if (limits[1] == -1) {
            section.u8(0);
            section.u32(limits[0]);
        } else {
            section.u8(1);
            section.u32(limits[0]);
            section.u32(limits[1]);
        }
    }

    /**
     * Writes the table section for defined tables.
     * 정의된 테이블의 테이블 섹션을 쓴다.
     *
     * @param module module writer / 모듈 기록기
     * @param tables table entries / 테이블 항목
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void writeTableSection(BinaryWriter module, List<ItemEntry> tables, ModuleNames names) {
        List<ItemEntry> defined = definedItems(tables);
        if (defined.isEmpty()) {
            return;
        }
        BinaryWriter section = new BinaryWriter();
        section.u32(defined.size());
        for (int index = 0; index < defined.size(); index++) {
            section.u8(defined.get(index).tableElementType());
            writeLimits(section, defined.get(index).tableType());
        }
        writeSection(module, 4, section);
    }

    /**
     * Writes the memory section for defined memories.
     * 정의된 메모리의 메모리 섹션을 쓴다.
     *
     * @param module module writer / 모듈 기록기
     * @param memories memory entries / 메모리 항목
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void writeMemorySection(BinaryWriter module, List<ItemEntry> memories, ModuleNames names) {
        List<ItemEntry> defined = definedItems(memories);
        if (defined.isEmpty()) {
            return;
        }
        BinaryWriter section = new BinaryWriter();
        section.u32(defined.size());
        for (int index = 0; index < defined.size(); index++) {
            writeLimits(section, defined.get(index).memoryLimits());
        }
        writeSection(module, 5, section);
    }

    /**
     * Writes the global section for defined globals.
     * 정의된 전역의 전역 섹션을 쓴다.
     *
     * @param module module writer / 모듈 기록기
     * @param globals global entries / 전역 항목
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void writeGlobalSection(BinaryWriter module, List<ItemEntry> globals, ModuleNames names) {
        List<ItemEntry> defined = definedItems(globals);
        if (defined.isEmpty()) {
            return;
        }
        BinaryWriter section = new BinaryWriter();
        section.u32(defined.size());
        for (int index = 0; index < defined.size(); index++) {
            GlobalField entry = (GlobalField) defined.get(index).definitionField;
            section.u8(entry.globalType.type);
            section.u8(entry.globalType.mutable ? 1 : 0);
            encodeExpression(section, entry.init, names);
        }
        writeSection(module, 6, section);
    }

    /**
     * Writes the element section for every element field plus inline table
     * elements.
     * 요소 필드와 인라인 테이블 요소의 요소 섹션을 쓴다.
     *
     * @param module module writer / 모듈 기록기
     * @param fields module fields / 모듈 필드
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void writeElementSection(BinaryWriter module, List<Field> fields, ModuleNames names) {
        List<byte[]> segments = new ArrayList<byte[]>();
        for (int index = 0; index < fields.size(); index++) {
            if (fields.get(index) instanceof ElemField) {
                segments.add(encodeElement((ElemField) fields.get(index), names));
            }
        }
        // 인라인 테이블 요소는 그 테이블을 대상으로 하는 active 세그먼트가 된다.
        for (int index = 0; index < fields.size(); index++) {
            if (fields.get(index) instanceof TableField) {
                TableField table = (TableField) fields.get(index);
                if (table.tableType == null) {
                    ElemField segment = new ElemField();
                    segment.mode = 0;
                    segment.tableRef = Integer.toString(table.index);
                    segment.offset.add(new Instr("i32.const"));
                    segment.offset.get(0).getImmediates().add("0");
                    segment.type = table.elementType;
                    segment.funcRefs.addAll(table.inlineElem);
                    segments.add(encodeElement(segment, names));
                }
            }
        }
        if (segments.isEmpty()) {
            return;
        }
        BinaryWriter section = new BinaryWriter();
        section.u32(segments.size());
        for (int index = 0; index < segments.size(); index++) {
            section.raw(segments.get(index));
        }
        writeSection(module, 9, section);
    }

    /**
     * Encodes one element segment with the narrowest flags.
     * 가장 좁은 flags 로 요소 세그먼트 하나를 인코딩한다.
     *
     * @param segment element field / 요소 필드
     * @param names resolved name spaces / 해석된 이름 공간
     * @return encoded segment body / 인코딩한 세그먼트 본문
     */
    private static byte[] encodeElement(ElemField segment, ModuleNames names) {
        BinaryWriter out = new BinaryWriter();
        boolean expressions = !segment.expressions.isEmpty();
        int table = segment.tableRef == null ? 0 : names.tables.resolve(segment.tableRef);
        if (segment.mode == 0) {
            if (expressions) {
                if (table == 0) {
                    out.u32(4);
                    encodeExpression(out, segment.offset, names);
                } else {
                    out.u32(6);
                    out.u32(table);
                    encodeExpression(out, segment.offset, names);
                }
                out.u8(segment.type);
                writeExpressionVector(out, segment.expressions, names);
            } else {
                if (table == 0) {
                    out.u32(0);
                    encodeExpression(out, segment.offset, names);
                } else {
                    out.u32(2);
                    out.u32(table);
                    encodeExpression(out, segment.offset, names);
                    out.u8(0);
                }
                writeFunctionVector(out, segment.funcRefs, names);
            }
        } else if (segment.mode == 1) {
            if (expressions) {
                out.u32(5);
                out.u8(segment.type);
                writeExpressionVector(out, segment.expressions, names);
            } else {
                out.u32(1);
                out.u8(0);
                writeFunctionVector(out, segment.funcRefs, names);
            }
        } else {
            if (expressions) {
                out.u32(7);
                out.u8(segment.type);
                writeExpressionVector(out, segment.expressions, names);
            } else {
                out.u32(3);
                out.u8(0);
                writeFunctionVector(out, segment.funcRefs, names);
            }
        }
        return out.toByteArray();
    }

    /**
     * Writes a vector of function indices.
     * 함수 인덱스 벡터를 쓴다.
     *
     * @param out destination / 대상
     * @param refs function identifiers / 함수 이름
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void writeFunctionVector(BinaryWriter out, List<String> refs, ModuleNames names) {
        out.u32(refs.size());
        for (int index = 0; index < refs.size(); index++) {
            out.u32(names.functions.resolve(refs.get(index)));
        }
    }

    /**
     * Writes a vector of element expressions.
     * 요소 식 벡터를 쓴다.
     *
     * @param out destination / 대상
     * @param expressions expressions / 식
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void writeExpressionVector(BinaryWriter out, List<List<Instr>> expressions, ModuleNames names) {
        out.u32(expressions.size());
        for (int index = 0; index < expressions.size(); index++) {
            encodeExpression(out, expressions.get(index), names);
        }
    }

    /**
     * Writes the data section for data fields plus inline memory data.
     * 데이터 필드와 인라인 메모리 데이터의 데이터 섹션을 쓴다.
     *
     * @param module module writer / 모듈 기록기
     * @param fields module fields / 모듈 필드
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void writeDataSection(BinaryWriter module, List<Field> fields, ModuleNames names) {
        List<byte[]> segments = new ArrayList<byte[]>();
        for (int index = 0; index < fields.size(); index++) {
            if (fields.get(index) instanceof DataField) {
                DataField data = (DataField) fields.get(index);
                BinaryWriter out = new BinaryWriter();
                if (data.mode == 0) {
                    int memory = data.memoryRef == null ? 0 : names.memories.resolve(data.memoryRef);
                    if (memory == 0) {
                        out.u32(0);
                    } else {
                        out.u32(2);
                        out.u32(memory);
                    }
                    encodeExpression(out, data.offset, names);
                } else {
                    out.u32(1);
                }
                out.vector(data.bytes);
                segments.add(out.toByteArray());
            }
        }
        for (int index = 0; index < fields.size(); index++) {
            if (fields.get(index) instanceof MemoryField) {
                MemoryField memory = (MemoryField) fields.get(index);
                if (memory.inlineData != null) {
                    BinaryWriter out = new BinaryWriter();
                    out.u32(0);
                    out.u8(0x41).u32(0).u8(0x0b);
                    out.vector(memory.inlineData);
                    segments.add(out.toByteArray());
                }
            }
        }
        if (segments.isEmpty()) {
            return;
        }
        // memory.init/data.drop 이 없어도 DataCount 는 데이터 섹션과 함께 유효하다.
        BinaryWriter countSection = new BinaryWriter();
        countSection.u32(segments.size());
        writeSection(module, 12, countSection);
        BinaryWriter section = new BinaryWriter();
        section.u32(segments.size());
        for (int index = 0; index < segments.size(); index++) {
            section.raw(segments.get(index));
        }
        writeSection(module, 11, section);
    }

    /**
     * Writes the code section for defined functions.
     * 정의된 함수의 코드 섹션을 쓴다.
     *
     * @param module module writer / 모듈 기록기
     * @param functions function entries / 함수 항목
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void writeCodeSection(BinaryWriter module, List<FuncEntry> functions, ModuleNames names) {
        int defined = 0;
        for (int index = 0; index < functions.size(); index++) {
            FuncEntry entry = functions.get(index);
            if (entry.definition != null && entry.definition.importModule == null) {
                defined++;
            }
        }
        if (defined == 0) {
            return;
        }
        BinaryWriter section = new BinaryWriter();
        section.u32(defined);
        for (int index = 0; index < functions.size(); index++) {
            FuncEntry entry = functions.get(index);
            if (entry.definition == null || entry.definition.importModule != null) {
                continue;
            }
            BinaryWriter body = new BinaryWriter();
            writeLocals(body, entry.definition.locals);
            encodeExpression(body, entry.definition.body, names);
            section.vector(body.toByteArray());
        }
        writeSection(module, 10, section);
    }

    /**
     * Encodes an instruction list followed by end.
     * 명령 목록을 end 와 함께 인코딩한다.
     *
     * @param out destination / 대상
     * @param instructions instructions / 명령
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void encodeExpression(BinaryWriter out, List<Instr> instructions, ModuleNames names) {
        for (int index = 0; index < instructions.size(); index++) {
            encodeInstruction(out, instructions.get(index), names);
        }
        out.u8(0x0b);
    }

    /**
     * Encodes one instruction. This step covers constants and reference
     * instructions used by initializer expressions; the full instruction set
     * is the next step.
     * 명령 하나를 인코딩한다. 이 단계는 초기화 식이 쓰는 상수·참조 명령을 다루며,
     * 전체 명령 집합은 다음 단계다.
     *
     * @param out destination / 대상
     * @param instruction instruction / 명령
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void encodeInstruction(BinaryWriter out, Instr instruction, ModuleNames names) {
        String op = instruction.getOp();
        List<String> immediates = instruction.getImmediates();
        if ("offset".equals(op) || "item".equals(op)) {
            for (int index = 0; index < instruction.getBody().size(); index++) {
                encodeInstruction(out, instruction.getBody().get(index), names);
            }
        } else if ("i32.const".equals(op)) {
            out.u8(0x41).s32(Numbers.parseI32(immediates.get(0)));
        } else if ("i64.const".equals(op)) {
            out.u8(0x42).s64(Numbers.parseI64(immediates.get(0)));
        } else if ("f32.const".equals(op)) {
            out.u8(0x43).u32(Numbers.parseF32Bits(immediates.get(0)));
        } else if ("f64.const".equals(op)) {
            out.u8(0x44).u64(Numbers.parseF64Bits(immediates.get(0)));
        } else if ("global.get".equals(op)) {
            out.u8(0x23).u32(names.globals.resolve(immediates.get(0)));
        } else if ("ref.null".equals(op)) {
            out.u8(0xd0).u8(valueTypeCode(immediates.get(0)));
        } else if ("ref.func".equals(op)) {
            out.u8(0xd2).u32(names.functions.resolve(immediates.get(0)));
        } else {
            throw new WastParseException("Instruction not supported yet: " + op);
        }
    }

    /**
     * Returns the defined entries of a kind.
     * 한 종류의 정의된 항목을 반환한다.
     *
     * @param items item entries / 항목
     * @return entries without imports / 가져오기가 아닌 항목
     */
    private static List<ItemEntry> definedItems(List<ItemEntry> items) {
        List<ItemEntry> defined = new ArrayList<ItemEntry>();
        for (int index = 0; index < items.size(); index++) {
            if (!items.get(index).imported()) {
                defined.add(items.get(index));
            }
        }
        return defined;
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
                throw new WastParseException("Unknown type index: " + use.typeRef);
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

    /** Common interface of fields with an inline import. / 인라인 가져오기가 있는 필드의 공통 인터페이스. */
    private interface Importable {
        /**
         * Sets the inline import module.
         * 인라인 가져오기 모듈을 지정한다.
         *
         * @param module module name / 모듈 이름
         */
        void setImportModule(String module);

        /**
         * Sets the inline import field name.
         * 인라인 가져오기 필드 이름을 지정한다.
         *
         * @param name field name / 필드 이름
         */
        void setImportName(String name);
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

        /** Imported item identifier. / 가져온 항목 이름. */
        private String targetName;

        /** Imported function type. / 가져온 함수 타입. */
        private TypeUse typeUse;

        /** Imported table type. / 가져온 테이블 타입. */
        private TableTypeText tableType;

        /** Imported memory limits. / 가져온 메모리 한도. */
        private int[] memoryLimits;

        /** Imported global type. / 가져온 전역 타입. */
        private GlobalTypeText globalType;

        /** Index of the imported item in its kind's space. / 해당 종류 공간에서 가져온 항목의 인덱스. */
        private int index;
    }

    /** Function field. / 함수 필드. */
    private static final class FuncField implements Field, Importable {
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

        /** Body instructions. / 본문 명령. */
        private final List<Instr> body = new ArrayList<Instr>();

        /**
         * Sets the inline import module.
         * 인라인 가져오기 모듈을 지정한다.
         *
         * @param module module name / 모듈 이름
         */
        public void setImportModule(String module) {
            this.importModule = module;
        }

        /**
         * Sets the inline import field name.
         * 인라인 가져오기 필드 이름을 지정한다.
         *
         * @param name field name / 필드 이름
         */
        public void setImportName(String name) {
            this.importName = name;
        }
    }

    /** Table field. / 테이블 필드. */
    private static final class TableField implements Field, Importable {
        /** Optional identifier. / 선택적 이름. */
        private String name;

        /** Inline export names. / 인라인 내보내기 이름. */
        private final List<String> inlineExports = new ArrayList<String>();

        /** Inline import module name or null. / 인라인 가져오기 모듈 이름 또는 null. */
        private String importModule;

        /** Inline import field name. / 인라인 가져오기 필드 이름. */
        private String importName;

        /** Parsed table type or null for the inline element form. / 해석한 테이블 타입, 인라인 요소 형식이면 null. */
        private TableTypeText tableType;

        /** Element type for the inline element form. / 인라인 요소 형식의 원소 타입. */
        private int elementType;

        /** Inline element function identifiers. / 인라인 요소 함수 이름. */
        private final List<String> inlineElem = new ArrayList<String>();

        /** Assigned index used by the inline element segment. / 인라인 요소 세그먼트가 쓰는 확정 인덱스. */
        private int index;

        /**
         * Sets the inline import module.
         * 인라인 가져오기 모듈을 지정한다.
         *
         * @param module module name / 모듈 이름
         */
        public void setImportModule(String module) {
            this.importModule = module;
        }

        /**
         * Sets the inline import field name.
         * 인라인 가져오기 필드 이름을 지정한다.
         *
         * @param name field name / 필드 이름
         */
        public void setImportName(String name) {
            this.importName = name;
        }
    }

    /** Memory field. / 메모리 필드. */
    private static final class MemoryField implements Field, Importable {
        /** Optional identifier. / 선택적 이름. */
        private String name;

        /** Inline export names. / 인라인 내보내기 이름. */
        private final List<String> inlineExports = new ArrayList<String>();

        /** Inline import module name or null. / 인라인 가져오기 모듈 이름 또는 null. */
        private String importModule;

        /** Inline import field name. / 인라인 가져오기 필드 이름. */
        private String importName;

        /** Minimum and maximum pages. / 최소·최대 페이지. */
        private int[] limits;

        /** Inline data bytes or null. / 인라인 데이터 바이트 또는 null. */
        private byte[] inlineData;

        /**
         * Sets the inline import module.
         * 인라인 가져오기 모듈을 지정한다.
         *
         * @param module module name / 모듈 이름
         */
        public void setImportModule(String module) {
            this.importModule = module;
        }

        /**
         * Sets the inline import field name.
         * 인라인 가져오기 필드 이름을 지정한다.
         *
         * @param name field name / 필드 이름
         */
        public void setImportName(String name) {
            this.importName = name;
        }
    }

    /** Global field. / 전역 필드. */
    private static final class GlobalField implements Field, Importable {
        /** Optional identifier. / 선택적 이름. */
        private String name;

        /** Inline export names. / 인라인 내보내기 이름. */
        private final List<String> inlineExports = new ArrayList<String>();

        /** Inline import module name or null. / 인라인 가져오기 모듈 이름 또는 null. */
        private String importModule;

        /** Inline import field name. / 인라인 가져오기 필드 이름. */
        private String importName;

        /** Declared type. / 선언 타입. */
        private GlobalTypeText globalType;

        /** Initialization expression. / 초기화 식. */
        private final List<Instr> init = new ArrayList<Instr>();

        /**
         * Sets the inline import module.
         * 인라인 가져오기 모듈을 지정한다.
         *
         * @param module module name / 모듈 이름
         */
        public void setImportModule(String module) {
            this.importModule = module;
        }

        /**
         * Sets the inline import field name.
         * 인라인 가져오기 필드 이름을 지정한다.
         *
         * @param name field name / 필드 이름
         */
        public void setImportName(String name) {
            this.importName = name;
        }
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

    /** Element segment field. / 요소 세그먼트 필드. */
    private static final class ElemField implements Field {
        /** Optional identifier. / 선택적 이름. */
        private String name;

        /** 0 active, 1 passive, 2 declarative. / 0 active, 1 passive, 2 declarative. */
        private int mode = 1;

        /** Table identifier for active segments. / active 세그먼트의 테이블 이름. */
        private String tableRef;

        /** Offset expression for active segments. / active 세그먼트의 오프셋 식. */
        private final List<Instr> offset = new ArrayList<Instr>();

        /** Element type code. / 원소 타입 코드. */
        private int type = 0x70;

        /** Function identifiers in index form. / 인덱스 형식의 함수 이름. */
        private final List<String> funcRefs = new ArrayList<String>();

        /** Expressions in expression form. / 식 형식의 식 목록. */
        private final List<List<Instr>> expressions = new ArrayList<List<Instr>>();
    }

    /** Data segment field. / 데이터 세그먼트 필드. */
    private static final class DataField implements Field {
        /** Optional identifier. / 선택적 이름. */
        private String name;

        /** 0 active, 1 passive. / 0 active, 1 passive. */
        private int mode;

        /** Memory identifier for active segments. / active 세그먼트의 메모리 이름. */
        private String memoryRef;

        /** Offset expression for active segments. / active 세그먼트의 오프셋 식. */
        private final List<Instr> offset = new ArrayList<Instr>();

        /** Segment bytes. / 세그먼트 바이트. */
        private byte[] bytes;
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

    /** Table type atoms before index resolution. / 인덱스 확정 전의 테이블 타입 원자. */
    private static final class TableTypeText {
        /** Element type code. / 원소 타입 코드. */
        private final int elementType;

        /** Minimum size. / 최솟값. */
        private final int minimum;

        /** Maximum size or -1. / 최댓값 또는 -1. */
        private final int maximum;

        /**
         * Creates a table type.
         * 테이블 타입을 만든다.
         *
         * @param elementType element type code / 원소 타입 코드
         * @param minimum minimum / 최솟값
         * @param maximum maximum or -1 / 최댓값 또는 -1
         */
        TableTypeText(int elementType, int minimum, int maximum) {
            this.elementType = elementType;
            this.minimum = minimum;
            this.maximum = maximum;
        }
    }

    /** Global type atoms before index resolution. / 인덱스 확정 전의 전역 타입 원자. */
    private static final class GlobalTypeText {
        /** Value type code. / 값 타입 코드. */
        private final int type;

        /** Mutability. / 가변성. */
        private final boolean mutable;

        /**
         * Creates a global type.
         * 전역 타입을 만든다.
         *
         * @param type value type code / 값 타입 코드
         * @param mutable mutability / 가변성
         */
        GlobalTypeText(int type, boolean mutable) {
            this.type = type;
            this.mutable = mutable;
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

    /** One table, memory or global in its index space. / 인덱스 공간의 테이블·메모리·전역 하나. */
    private static final class ItemEntry {
        /** Index in the kind's space. / 해당 종류 공간의 인덱스. */
        private final int index;

        /** Import field when imported by an import field. / import 필드로 가져온 경우 그 필드. */
        private final ImportField importEntry;

        /** Definition field for tables, memories and globals. / 테이블·메모리·전역의 정의 필드. */
        private final Field definitionField;

        /**
         * Creates an item entry.
         * 항목을 만든다.
         *
         * @param index index / 인덱스
         * @param importEntry import field or null / 가져오기 필드 또는 null
         * @param definitionField definition field or null / 정의 필드 또는 null
         */
        ItemEntry(int index, ImportField importEntry, Field definitionField) {
            this.index = index;
            this.importEntry = importEntry;
            this.definitionField = definitionField;
        }

        /**
         * Tells whether this item is an import.
         * 가져오기 항목인지 알려 준다.
         *
         * @return true for imports / 가져오기이면 true
         */
        boolean imported() {
            return importEntry != null || importedInline();
        }

        /**
         * Tells whether a definition carries an inline import.
         * 정의 필드가 인라인 가져오기를 갖는지 알려 준다.
         *
         * @return true for inline imports / 인라인 가져오기이면 true
         */
        boolean importedInline() {
            return importModule() != null;
        }

        /**
         * Returns the inline import module name.
         * 인라인 가져오기 모듈 이름을 반환한다.
         *
         * @return module name or null / 모듈 이름 또는 null
         */
        String importModule() {
            if (definitionField instanceof TableField) {
                return ((TableField) definitionField).importModule;
            }
            if (definitionField instanceof MemoryField) {
                return ((MemoryField) definitionField).importModule;
            }
            if (definitionField instanceof GlobalField) {
                return ((GlobalField) definitionField).importModule;
            }
            return null;
        }

        /**
         * Returns the inline import field name.
         * 인라인 가져오기 필드 이름을 반환한다.
         *
         * @return field name or null / 필드 이름 또는 null
         */
        String importName() {
            if (definitionField instanceof TableField) {
                return ((TableField) definitionField).importName;
            }
            if (definitionField instanceof MemoryField) {
                return ((MemoryField) definitionField).importName;
            }
            if (definitionField instanceof GlobalField) {
                return ((GlobalField) definitionField).importName;
            }
            return null;
        }

        /**
         * Returns inline export names of this item.
         * 이 항목의 인라인 내보내기 이름을 반환한다.
         *
         * @return export names / 내보내기 이름
         */
        List<String> inlineExports() {
            if (definitionField instanceof TableField) {
                return ((TableField) definitionField).inlineExports;
            }
            if (definitionField instanceof MemoryField) {
                return ((MemoryField) definitionField).inlineExports;
            }
            if (definitionField instanceof GlobalField) {
                return ((GlobalField) definitionField).inlineExports;
            }
            return new ArrayList<String>();
        }

        /**
         * Returns the table type as minimum/maximum.
         * 테이블 타입을 최소·최대로 반환한다.
         *
         * @return { minimum, maximum or -1 } / { 최솟값, 최댓값 또는 -1 }
         */
        int[] tableType() {
            if (importEntry != null) {
                return new int[] { importEntry.tableType.minimum, importEntry.tableType.maximum };
            }
            TableField table = (TableField) definitionField;
            if (table.tableType != null) {
                return new int[] { table.tableType.minimum, table.tableType.maximum };
            }
            return new int[] { table.inlineElem.size(), table.inlineElem.size() };
        }

        /**
         * Returns the table element type.
         * 테이블 원소 타입을 반환한다.
         *
         * @return element type code / 원소 타입 코드
         */
        int tableElementType() {
            if (importEntry != null) {
                return importEntry.tableType.elementType;
            }
            TableField table = (TableField) definitionField;
            return table.tableType != null ? table.tableType.elementType : table.elementType;
        }

        /**
         * Returns the memory limits.
         * 메모리 한도를 반환한다.
         *
         * @return { minimum, maximum or -1 } / { 최솟값, 최댓값 또는 -1 }
         */
        int[] memoryLimits() {
            return importEntry != null ? importEntry.memoryLimits : ((MemoryField) definitionField).limits;
        }

        /**
         * Returns the global type.
         * 전역 타입을 반환한다.
         *
         * @return global type / 전역 타입
         */
        GlobalTypeText globalType() {
            return importEntry != null ? importEntry.globalType : ((GlobalField) definitionField).globalType;
        }
    }

  /** One import to encode. / 인코딩할 가져오기 하나. */
    private static final class ImportEntry {
        /** Module name. / 모듈 이름. */
        private final String module;

        /** Field name. / 필드 이름. */
        private final String name;

        /** External kind. / 외부 종류. */
        private final int kind;

        /** Function type index. / 함수 타입 인덱스. */
        private final int typeIndex;

        /** Item entry for non-function imports. / 함수가 아닌 가져오기의 항목. */
        private final ItemEntry item;

        /**
         * Creates a function import.
         * 함수 가져오기를 만든다.
         *
         * @param module module name / 모듈 이름
         * @param name field name / 필드 이름
         * @param kind external kind / 외부 종류
         * @param typeIndex function type index / 함수 타입 인덱스
         */
        ImportEntry(String module, String name, int kind, int typeIndex) {
            this(module, name, kind, typeIndex, null);
        }

        /**
         * Creates an item import.
         * 항목 가져오기를 만든다.
         *
         * @param module module name / 모듈 이름
         * @param name field name / 필드 이름
         * @param kind external kind / 외부 종류
         * @param typeIndex unused
         * @param item item entry / 항목
         */
        ImportEntry(String module, String name, int kind, int typeIndex, ItemEntry item) {
            this.module = module;
            this.name = name;
            this.kind = kind;
            this.typeIndex = typeIndex;
            this.item = item;
        }
    }

    /** Resolved index spaces of a module. / 모듈의 해석된 인덱스 공간. */
    private static final class ModuleNames {
        /** Type names. / 타입 이름. */
        private final NameSpace types;

        /** Function names. / 함수 이름. */
        private final NameSpace functions;

        /** Table names. / 테이블 이름. */
        private final NameSpace tables;

        /** Memory names. / 메모리 이름. */
        private final NameSpace memories;

        /** Global names. / 전역 이름. */
        private final NameSpace globals;

        /**
         * Creates the holder.
         * 보관자를 만든다.
         *
         * @param types type names / 타입 이름
         * @param functions function names / 함수 이름
         * @param tables table names / 테이블 이름
         * @param memories memory names / 메모리 이름
         * @param globals global names / 전역 이름
         */
        ModuleNames(NameSpace types, NameSpace functions, NameSpace tables, NameSpace memories, NameSpace globals) {
            this.types = types;
            this.functions = functions;
            this.tables = tables;
            this.memories = memories;
            this.globals = globals;
        }

        /**
         * Returns the space of an external kind.
         * 외부 종류의 이름 공간을 반환한다.
         *
         * @param kind external kind / 외부 종류
         * @return name space / 이름 공간
         */
        NameSpace space(int kind) {
            if (kind == 0) {
                return functions;
            }
            if (kind == 1) {
                return tables;
            }
            if (kind == 2) {
                return memories;
            }
            return globals;
        }
    }

    /** One export to encode. / 인코딩할 내보내기 하나. */
    private static final class ExportEntry {
        /** Export name. / 내보내기 이름. */
        private final String name;

        /** External kind byte. / 외부 종류 바이트. */
        private final int kind;

        /** Target identifier or number text. / 대상 이름 또는 숫자 텍스트. */
        private final String target;

        /** Resolved index for inline exports. / 인라인 내보내기의 확정 인덱스. */
        private final Integer resolved;

        /**
         * Creates an export entry.
         * 내보내기 항목을 만든다.
         *
         * @param name export name / 내보내기 이름
         * @param kind external kind / 외부 종류
         * @param target target text or null / 대상 텍스트 또는 null
         * @param resolved resolved index or null / 확정 인덱스 또는 null
         */
        ExportEntry(String name, int kind, String target, Integer resolved) {
            this.name = name;
            this.kind = kind;
            this.target = target;
            this.resolved = resolved;
        }
    }
}
