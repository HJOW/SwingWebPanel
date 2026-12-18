package wasmtest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    /** SIMD text names to 0xFD sub-opcodes. / 0xFD 하위 번호로 가는 SIMD 텍스트 이름. */
    private static final Map<String, Integer> SIMD_NAMES = createSimdNames();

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
        return parseContent(cursor);
    }

    /**
     * Parses the content of a module field after {@code (module} and consumes
     * its closing parenthesis.
     * {@code (module} 뒤의 모듈 내용을 해석하고 닫는 괄호를 소비한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return encoded binary module / 인코딩한 바이너리 모듈
     */
    public static byte[] parseContent(TokenCursor cursor) {
        if (cursor.atOtherAtom() && cursor.peek().getText().startsWith("$")) {
            cursor.next(); // 모듈 이름은 바이너리에 들어가지 않는다.
        }
        if (cursor.atOtherAtom() && ("definition".equals(cursor.peek().getText())
                || "instance".equals(cursor.peek().getText()))) {
            throw new WastOutOfVersionException("module " + cursor.peek().getText());
        }
        List<Field> fields = new ArrayList<Field>();
        // 모듈을 닫는 괄호가 나올 때까지 필드를 하나씩 해석한다.
        while (!cursor.atRparen()) {
            Field field = parseField(cursor);
            if (field instanceof StartField) {
                // 시작 섹션은 모듈에 하나만 올 수 있다.
                for (int index = 0; index < fields.size(); index++) {
                    if (fields.get(index) instanceof StartField) {
                        throw new WastParseException("multiple start sections");
                    }
                }
            }
            fields.add(field);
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
        Field field = parseFieldContent(keyword, cursor);
        cursor.expectRparen();
        return field;
    }

    /**
     * Parses an inline module: a field command without a module wrapper, as
     * allowed by the script grammar, and encodes it as a one-field module.
     * 모듈 껍데기 없이 나오는 필드 명령(스크립트 문법의 인라인 모듈)을 해석해
     * 필드 하나짜리 모듈로 인코딩한다.
     *
     * @param keyword field keyword already consumed / 이미 소비한 필드 키워드
     * @param cursor token cursor / 토큰 커서
     * @return encoded binary module / 인코딩한 바이너리 모듈
     */
    public static byte[] parseInlineField(String keyword, TokenCursor cursor) {
        List<Field> fields = new ArrayList<Field>();
        fields.add(parseFieldContent(keyword, cursor));
        cursor.expectRparen();
        return encode(fields);
    }

    /**
     * Tells whether a keyword starts a module field.
     * 키워드가 모듈 필드를 시작하는지 알려 준다.
     *
     * @param keyword token text / 토큰 텍스트
     * @return true for a module field
     */
    public static boolean isModuleField(String keyword) {
        return "type".equals(keyword) || "import".equals(keyword) || "func".equals(keyword)
                || "table".equals(keyword) || "memory".equals(keyword) || "global".equals(keyword)
                || "export".equals(keyword) || "start".equals(keyword) || "elem".equals(keyword)
                || "data".equals(keyword);
    }

    /**
     * Parses one field after its keyword.
     * 키워드 뒤의 필드 하나를 해석한다.
     *
     * @param keyword field keyword / 필드 키워드
     * @param cursor token cursor / 토큰 커서
     * @return parsed field / 해석한 필드
     */
    private static Field parseFieldContent(String keyword, TokenCursor cursor) {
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
        } else if ("tag".equals(keyword)) {
            throw new WastOutOfVersionException("tag field");
        } else {
            throw new WastParseException("Unsupported module field: " + keyword);
        }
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
        String form = cursor.expectAtomValue();
        if (!"func".equals(form)) {
            throw new WastOutOfVersionException("type form " + form);
        }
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
        if ("tag".equals(kind)) {
            throw new WastOutOfVersionException("tag import");
        }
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
        // 이어지는 local 선언을 모두 읽어 지역 변수에 더한다.
        while (cursor.atLparenAtom("local")) {
            cursor.expectLparen();
            cursor.expectAtom("local");
            parseParams(cursor, field.locals);
            cursor.expectRparen();
        }
        // 함수 본문의 명령을 접힌 형식과 평평한 형식에 맞춰 읽는다.
        while (!cursor.atRparen()) {
            if (cursor.atLparen()) {
                parseFolded(cursor, field.body);
            } else {
                parseFlat(cursor, field.body);
            }
        }
        return field;
    }

    /**
     * Parses one flat instruction, including structured blocks terminated by
     * {@code end} (and {@code else} for {@code if}).
     * {@code end}(와 {@code if}의 {@code else})로 끝나는 구조화 블록을 포함해
     * 평면 명령 하나를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @param out destination list / 대상 목록
     */
    private static void parseFlat(TokenCursor cursor, List<Instr> out) {
        String op = cursor.expectAtomValue();
        Instr instruction = new Instr(op);
        if ("block".equals(op) || "loop".equals(op) || "if".equals(op)) {
            String blockLabel = null;
            if (cursor.atOtherAtom() && cursor.peek().getText().startsWith("$")) {
                blockLabel = cursor.expectAtomOrQuotedId();
                instruction.getImmediates().add("label=" + blockLabel);
            }
            parseBlockType(cursor, instruction);
            if ("if".equals(op)) {
                parseUntil(cursor, instruction.getBody(), "else", "end");
                if (cursor.atOtherAtom() && "else".equals(cursor.peek().getText())) {
                    cursor.next();
                    checkBlockLabel(cursor, blockLabel);
                    List<Instr> elseBody = new ArrayList<Instr>();
                    parseUntil(cursor, elseBody, "end");
                    instruction.setElseBody(elseBody);
                }
                cursor.expectAtom("end");
                checkBlockLabel(cursor, blockLabel);
            } else {
                parseUntil(cursor, instruction.getBody(), "end");
                cursor.expectAtom("end");
                checkBlockLabel(cursor, blockLabel);
            }
        } else {
            readImmediates(cursor, instruction);
        }
        out.add(instruction);
    }

    /**
     * Consumes an optional label after {@code else} or {@code end} and checks
     * that it matches the block label.
     * {@code else}·{@code end} 뒤의 선택적 레이블을 소비하고 블록 레이블과 같은지
     * 확인한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @param blockLabel label of the block or null / 블록의 레이블 또는 null
     */
    private static void checkBlockLabel(TokenCursor cursor, String blockLabel) {
        if (!cursor.atOtherAtom() || !cursor.peek().getText().startsWith("$")) {
            return;
        }
        String endLabel = cursor.expectAtomOrQuotedId();
        // 양쪽에 레이블이 있을 때만 같아야 하는 것이 아니라, 끝 레이블이 있으면
        // 블록 레이블이 있어야 하고 같아야 한다.
        if (blockLabel == null || !blockLabel.equals(endLabel)) {
            throw new WastParseException("mismatching label " + endLabel);
        }
    }

    /**
     * Parses instructions until one of the stop keywords, without consuming it.
     * 정지 키워드 중 하나가 나올 때까지 소비하지 않고 명령을 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @param out destination list / 대상 목록
     * @param stops stop keywords / 정지 키워드
     */
    private static void parseUntil(TokenCursor cursor, List<Instr> out, String... stops) {
        // 닫는 괄호나 정지 키워드를 만날 때까지 평평한 명령을 읽는다.
        while (true) {
            if (cursor.atRparen()) {
                return;
            }
            if (cursor.peek().getKind() == Token.Kind.ATOM) {
                String text = cursor.peek().getText();
                // 현재 키워드가 정지 키워드 중 하나인지 확인한다.
                for (int index = 0; index < stops.length; index++) {
                    if (stops[index].equals(text)) {
                        return;
                    }
                }
            }
            if (cursor.atLparen()) {
                parseFolded(cursor, out);
            } else {
                parseFlat(cursor, out);
            }
        }
    }

    /**
     * Parses an optional block type into instruction immediates:
     * {@code type=}, {@code param=} and {@code result=}.
     * 선택적 블록 타입을 명령 즉시값({@code type=}, {@code param=}, {@code result=})으로
     * 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @param instruction destination instruction / 대상 명령
     */
    private static void parseBlockType(TokenCursor cursor, Instr instruction) {
        if (cursor.acceptLparenAtom("type")) {
            instruction.getImmediates().add("type=" + cursor.expectAtomValue());
            cursor.expectRparen();
        }
        // 블록 타입의 param 절을 차례로 읽는다.
        while (cursor.atLparenAtom("param")) {
            cursor.expectLparen();
            cursor.expectAtom("param");
            // param 절 안의 값 타입을 즉시값으로 모은다.
            while (!cursor.atRparen()) {
                instruction.getImmediates().add("param=" + valueTypeCode(cursor.expectAtomValue()));
            }
            cursor.expectRparen();
        }
        // 블록 타입의 result 절을 차례로 읽는다.
        while (cursor.atLparenAtom("result")) {
            cursor.expectLparen();
            cursor.expectAtom("result");
            // result 절 안의 값 타입을 즉시값으로 모은다.
            while (!cursor.atRparen()) {
                instruction.getImmediates().add("result=" + valueTypeCode(cursor.expectAtomValue()));
            }
            cursor.expectRparen();
        }
    }

    /**
     * Reads the immediates of a non-structured flat instruction.
     * 구조화되지 않은 평면 명령의 즉시값을 읽는다.
     *
     * @param cursor token cursor / 토큰 커서
     * @param instruction destination instruction / 대상 명령
     */
    private static void readImmediates(TokenCursor cursor, Instr instruction) {
        List<String> immediates = instruction.getImmediates();
        String op = instruction.getOp();
        if ("br_table".equals(op)) {
            // 레이블 벡터와 기본 레이블은 인덱스 토큰이 이어지는 동안 소비한다.
            while (cursor.atOtherAtom() && isIndexToken(cursor.peek().getText())) {
                immediates.add(cursor.expectAtomOrQuotedId());
            }
            return;
        }
        if (isBulkOp(op)) {
            // 벌크 명령의 인덱스는 이어지는 인덱스 토큰 전부다.
            while (cursor.atOtherAtom() && isIndexToken(cursor.peek().getText())) {
                immediates.add(cursor.expectAtomOrQuotedId());
            }
            return;
        }
        if (takesOneIndex(op)) {
            immediates.add(cursor.expectAtomOrQuotedId());
            return;
        }
        if ("call_indirect".equals(op)) {
            // 선택적 테이블 인덱스는 타입 사용 앞의 인덱스 원자 하나다.
            if (cursor.atOtherAtom() && isIndexToken(cursor.peek().getText())) {
                immediates.add("table=" + cursor.expectAtomOrQuotedId());
            }
            parseBlockType(cursor, instruction);
            return;
        }
        if ("select".equals(op)) {
            // select (result t)* 는 타입 지정 select 가 된다.
            while (cursor.atLparenAtom("result")) {
                cursor.expectLparen();
                cursor.expectAtom("result");
                // select 의 result 절에 적힌 값 타입을 모두 읽는다.
                while (!cursor.atRparen()) {
                    immediates.add("result=" + valueTypeCode(cursor.expectAtomValue()));
                }
                cursor.expectRparen();
            }
            return;
        }
        if ("v128.const".equals(op)) {
            // 형태 키워드가 lane 수를 정한다.
            String shape = cursor.expectAtomValue();
            immediates.add(shape);
            int lanes = lanesOfShape(shape);
            // v128.const 모양의 lane 수만큼 상수를 읽는다.
            for (int index = 0; index < lanes; index++) {
                immediates.add(cursor.expectAtomValue());
            }
            return;
        }
        if ("i8x16.shuffle".equals(op)) {
            // i8x16.shuffle 의 lane 번호 16개를 읽는다.
            for (int index = 0; index < 16; index++) {
                immediates.add(cursor.expectAtomValue());
            }
            return;
        }
        if (isSimdOp(op)) {
            // 메모리 속성과 lane 즉시값
            while (cursor.atOtherAtom() && (cursor.peek().getText().startsWith("offset=")
                    || cursor.peek().getText().startsWith("align="))) {
                immediates.add(cursor.expectAtomOrQuotedId());
            }
            if (hasLaneImmediate(op)) {
                immediates.add(cursor.expectAtomValue());
            }
            return;
        }
        if (isConstant(op)) {
            immediates.add(cursor.expectAtomValue());
            return;
        }
        if ("ref.null".equals(op)) {
            immediates.add(cursor.expectAtomValue());
            return;
        }
        if (op.startsWith("memory.") || isMemoryAccess(op)) {
            // offset= 과 align= 속성은 순서에 관계없이 이어진다.
            while (cursor.atOtherAtom() && (cursor.peek().getText().startsWith("offset=")
                    || cursor.peek().getText().startsWith("align="))) {
                immediates.add(cursor.expectAtomOrQuotedId());
            }
        }
    }

    /**
     * Tells whether an opcode belongs to the 0xFC bulk family with index immediates.
     * opcode 가 인덱스 즉시값을 갖는 0xFC 벌크 계열인지 알려 준다.
     *
     * @param op opcode name / opcode 이름
     * @return true for bulk operations / 벌크 연산이면 true
     */
    private static boolean isBulkOp(String op) {
        return "memory.init".equals(op) || "data.drop".equals(op) || "memory.copy".equals(op)
                || "memory.fill".equals(op) || "table.init".equals(op) || "elem.drop".equals(op)
                || "table.copy".equals(op) || "table.grow".equals(op) || "table.size".equals(op)
                || "table.fill".equals(op);
    }

    /**
     * Tells whether an opcode takes exactly one index immediate.
     * opcode 가 인덱스 즉시값 하나를 갖는지 알려 준다.
     *
     * @param op opcode name / opcode 이름
     * @return true when one index follows / 인덱스 하나가 뒤따르면 true
     */
    private static boolean takesOneIndex(String op) {
        return "br".equals(op) || "br_if".equals(op) || "call".equals(op)
                || "local.get".equals(op) || "local.set".equals(op) || "local.tee".equals(op)
                || "global.get".equals(op) || "global.set".equals(op)
                || "table.get".equals(op) || "table.set".equals(op)
                || "table.grow".equals(op) || "table.size".equals(op) || "table.fill".equals(op)
                || "ref.func".equals(op) || "data.drop".equals(op) || "elem.drop".equals(op);
    }

    /**
     * Tells whether an opcode is a numeric constant.
     * opcode 가 숫자 상수인지 알려 준다.
     *
     * @param op opcode name / opcode 이름
     * @return true for the four const opcodes / 네 const opcode 이면 true
     */
    private static boolean isConstant(String op) {
        return "i32.const".equals(op) || "i64.const".equals(op)
                || "f32.const".equals(op) || "f64.const".equals(op);
    }

    /**
     * Tells whether an opcode is a memory load or store.
     * opcode 가 메모리 load·store 인지 알려 준다.
     *
     * @param op opcode name / opcode 이름
     * @return true for memory accesses / 메모리 접근이면 true
     */
    private static boolean isMemoryAccess(String op) {
        return op.endsWith(".load") || op.endsWith(".store") || op.indexOf(".load") >= 0
                || op.indexOf(".store") >= 0;
    }

    /**
     * Tells whether an atom can be an index immediate.
     * 원자가 인덱스 즉시값이 될 수 있는지 알려 준다.
     *
     * @param text atom / 원자
     * @return true for {@code $name} or a number / {@code $name} 또는 숫자이면 true
     */
    private static boolean isIndexToken(String text) {
        if (text.startsWith("$")) {
            return true;
        }
        if (text.length() == 0) {
            return false;
        }
        char first = text.charAt(0);
        return (first >= '0' && first <= '9') || first == '+' || first == '-';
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
            // 인라인 elem 목록의 식이나 함수 참조를 끝까지 모은다.
            while (!cursor.atRparen()) {
                if (cursor.atLparen()) {
                    field.inlineElemExpressions.add(parseFoldedItem(cursor));
                } else {
                    field.inlineElem.add(cursor.expectAtomValue());
                }
            }
            cursor.expectRparen();
        } else {
            field.tableType = parseTableType(cursor);
            if (!cursor.atRparen()) {
                // 2.0 판본에는 테이블 초기화 식이 없다.
                throw new WastOutOfVersionException("table initializer");
            }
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
            // 인라인 data 의 문자열 조각을 하나의 바이트열로 잇는다.
            while (!cursor.atRparen()) {
                byte[] part = cursor.expectString();
                bytes.write(part, 0, part.length);
            }
            cursor.expectRparen();
            field.inlineData = bytes.toByteArray();
            int pages = (field.inlineData.length + 65535) / 65536;
            field.limits = new long[] { pages, pages };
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
            // 가져오기가 아닌 전역의 초기화 식 명령을 읽는다.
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
        if ("tag".equals(kind)) {
            throw new WastOutOfVersionException("tag import");
        }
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
        field.target = cursor.expectAtomOrQuotedId();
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
                // offset 절 안의 상수 식 명령을 모두 읽는다.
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
            // func 키워드 뒤의 함수 참조를 모두 모은다.
            while (!cursor.atRparen()) {
                field.funcRefs.add(cursor.expectAtomOrQuotedId());
            }
        } else if (cursor.atOtherAtom() && ("funcref".equals(cursor.peek().getText())
                || "externref".equals(cursor.peek().getText()))) {
            field.type = valueTypeCode(cursor.expectAtomValue());
            // 참조 타입 뒤의 요소 식을 모두 읽는다.
            while (!cursor.atRparen()) {
                field.expressions.add(parseFoldedItem(cursor));
            }
        } else if (cursor.atLparen()) {
            field.type = 0x70;
            // 타입 없이 나열한 요소 식을 모두 읽는다.
            while (!cursor.atRparen()) {
                field.expressions.add(parseFoldedItem(cursor));
            }
        } else {
            field.type = 0x70;
            if (cursor.atRparen() && field.mode != 0) {
                // passive·declarative 요소는 elemlist 가 필요하다. active 는 빈 목록을 허용한다.
                throw new WastParseException("unexpected token in element segment");
            }
            // 함수 인덱스 목록을 닫는 괄호까지 읽는다.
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
        if (cursor.atLparenAtom("ref")) {
            throw new WastOutOfVersionException("typed reference element");
        }
        if (cursor.atLparenAtom("item")) {
            // (item instr*) 안에는 평면·접힌 명령이 모두 올 수 있다.
            cursor.expectLparen();
            cursor.expectAtom("item");
            List<Instr> body = new ArrayList<Instr>();
            // item 절의 명령을 닫는 괄호까지 읽는다.
            while (!cursor.atRparen()) {
                if (cursor.atLparen()) {
                    parseFolded(cursor, body);
                } else {
                    parseFlat(cursor, body);
                }
            }
            cursor.expectRparen();
            return body;
        }
        List<Instr> parsed = new ArrayList<Instr>();
        parseFolded(cursor, parsed);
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
                // data 세그먼트의 offset 식 명령을 모두 읽는다.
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
        // data 문자열 조각을 이어 세그먼트 내용을 만든다.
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
        // 연달아 적은 인라인 export 이름을 모두 모은다.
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
        // 타입 사용부의 param 절을 차례로 읽는다.
        while (cursor.atLparenAtom("param")) {
            cursor.expectLparen();
            cursor.expectAtom("param");
            parseParams(cursor, use.params);
            cursor.expectRparen();
        }
        // 타입 사용부의 result 절을 차례로 읽는다.
        while (cursor.atLparenAtom("result")) {
            cursor.expectLparen();
            cursor.expectAtom("result");
            // result 절의 값 타입을 결과 목록에 더한다.
            while (!cursor.atRparen()) {
                rejectReferenceType(cursor);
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
        // param·local 절의 이름과 타입을 닫는 괄호까지 읽는다.
        while (!cursor.atRparen()) {
            rejectReferenceType(cursor);
            String atom = cursor.expectAtomOrQuotedId();
            if (atom.startsWith("$")) {
                if (pendingName != null) {
                    // 이름 하나에 타입 하나다.
                    throw new WastParseException("unexpected token: two names for one type");
                }
                pendingName = atom;
            } else {
                into.add(new Param(pendingName, valueTypeCode(atom)));
                pendingName = null;
            }
        }
        if (pendingName != null) {
            // 타입 없는 이름 선언은 잘못된 입력이다.
            throw new WastParseException("unexpected token: missing type for " + pendingName);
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
        rejectReferenceType(cursor);
        int first = Numbers.parseI32(cursor.expectAtomValue());
        int second = -1;
        if (cursor.atOtherAtom() && isNumber(cursor.peek().getText())) {
            second = Numbers.parseI32(cursor.next().getText());
        }
        rejectReferenceType(cursor);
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
    private static long[] parseLimits(TokenCursor cursor) {
        long minimum = parseLimit(cursor.expectAtomValue());
        long maximum = -1;
        if (cursor.atOtherAtom() && isNumber(cursor.peek().getText())) {
            maximum = parseLimit(cursor.next().getText());
        }
        return new long[] { minimum, maximum };
    }

    /**
     * Parses one limit atom. Values above u32 are classified as memory64 text
     * instead of a plain parse error.
     * 한도 원자 하나를 해석한다. u32를 넘는 값은 일반 오류 대신 memory64 텍스트로
     * 분류한다.
     *
     * @return u32 limit / u32 한도
     */
    private static long parseLimit(String text) {
        try {
            return Numbers.parseIndex(text) & 0xffffffffL;
        } catch (WastParseException tooLarge) {
            throw new WastOutOfVersionException("64-bit memory limit");
        }
    }

    /**
     * Parses a global type: a value type or {@code (mut valtype)}.
     * 전역 타입을 해석한다: 값 타입 또는 {@code (mut valtype)}.
     *
     * @param cursor token cursor / 토큰 커서
     * @return type code and mutability / 타입 코드와 가변성
     */
    private static GlobalTypeText parseGlobalType(TokenCursor cursor) {
        rejectReferenceType(cursor);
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
        if ("block".equals(op) || "loop".equals(op) || "if".equals(op)) {
            if (cursor.atOtherAtom() && cursor.peek().getText().startsWith("$")) {
                instruction.getImmediates().add("label=" + cursor.expectAtomOrQuotedId());
            }
            parseBlockType(cursor, instruction);
        } else if ("call_indirect".equals(op)) {
            if (cursor.atOtherAtom() && isIndexToken(cursor.peek().getText())) {
                instruction.getImmediates().add("table=" + cursor.next().getText());
            }
            parseBlockType(cursor, instruction);
        } else if ("select".equals(op)) {
            parseBlockType(cursor, instruction);
        } else {
            // 뒤따르는 원자를 명령의 즉시값으로 모은다.
            while (cursor.atOtherAtom()) {
                instruction.getImmediates().add(cursor.expectAtomOrQuotedId());
            }
        }
        if ("if".equals(op)) {
            List<Instr> thenBody = new ArrayList<Instr>();
            List<Instr> elseBody = new ArrayList<Instr>();
            boolean seenThen = false;
            boolean seenElse = false;
            // 접힌 if 의 조건 식과 then·else 절을 차례로 처리한다.
            while (cursor.atLparen()) {
                if (cursor.atLparenAtom("then")) {
                    if (seenThen || seenElse) {
                        throw new WastParseException("unexpected then");
                    }
                    seenThen = true;
                    cursor.expectLparen();
                    cursor.expectAtom("then");
                    // then 절의 명령을 닫는 괄호까지 읽는다.
                    while (!cursor.atRparen()) {
                        if (cursor.atLparen()) {
                            parseFolded(cursor, thenBody);
                        } else {
                            parseFlat(cursor, thenBody);
                        }
                    }
                    cursor.expectRparen();
                } else if (cursor.atLparenAtom("else")) {
                    if (!seenThen || seenElse) {
                        throw new WastParseException("unexpected else");
                    }
                    seenElse = true;
                    cursor.expectLparen();
                    cursor.expectAtom("else");
                    // else 절의 명령을 닫는 괄호까지 읽는다.
                    while (!cursor.atRparen()) {
                        if (cursor.atLparen()) {
                            parseFolded(cursor, elseBody);
                        } else {
                            parseFlat(cursor, elseBody);
                        }
                    }
                    cursor.expectRparen();
                } else {
                    parseFolded(cursor, instruction.getOperands());
                }
            }
            instruction.getBody().addAll(thenBody);
            instruction.setElseBody(elseBody);
        } else if ("block".equals(op) || "loop".equals(op)) {
            // 접힌 block·loop 의 본문 명령을 읽는다.
            while (!cursor.atRparen()) {
                if (cursor.atLparen()) {
                    parseFolded(cursor, instruction.getBody());
                } else {
                    parseFlat(cursor, instruction.getBody());
                }
            }
        } else {
            // 그 밖의 접힌 명령에서 피연산자 식을 읽는다.
            while (cursor.atLparen()) {
                parseFolded(cursor, instruction.getOperands());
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
            return cursor.expectAtomOrQuotedId();
        }
        return null;
    }

    /**
     * Rejects GC reference type syntax, which is outside the pinned version.
     * 고정 판본 밖인 GC 참조 타입 문법을 거부한다.
     *
     * @param cursor token cursor / 토큰 커서
     */
    private static void rejectReferenceType(TokenCursor cursor) {
        if (cursor.atLparenAtom("ref")) {
            throw new WastOutOfVersionException("reference type");
        }
    }


    /**
     * Parses a value type keyword or fails.
     * 값 타입 키워드를 해석하거나 실패한다.
     *
     * @param atom keyword / 키워드
     * @return binary code / 바이너리 코드
     */
    /**
     * Parses a reference type keyword: funcref or externref, or the heap type
     * shorthand func or extern used by ref.null.
     * 참조 타입 키워드를 해석한다: funcref·externref 또는 ref.null 이 쓰는 힙 타입
     * 축약 func·extern.
     *
     * @param atom keyword / 키워드
     * @return binary code / 바이너리 코드
     */
    private static int referenceTypeCode(String atom) {
        if (isFutureReferenceType(atom)) {
            throw new WastOutOfVersionException("reference type " + atom);
        }
        if ("func".equals(atom)) {
            return 0x70;
        }
        if ("extern".equals(atom)) {
            return 0x6f;
        }
        int code = valueTypeCode(atom);
        if (code != 0x70 && code != 0x6f) {
            throw new WastParseException("Not a reference type: " + atom);
        }
        return code;
    }


    /**
     * Parses a value type keyword or fails.
     * 값 타입 키워드를 해석하거나 실패한다.
     *
     * @param atom keyword / 키워드
     * @return binary code / 바이너리 코드
     */
    /**
     * Parses a memory offset, classifying 64-bit values as out of version.
     * 메모리 오프셋을 해석하며 64비트 값은 판본 밖으로 분류한다.
     *
     * @param text offset literal / 오프셋 리터럴
     * @return u32 offset / u32 오프셋
     */
    private static int parseOffset(String text) {
        try {
            return Numbers.parseIndex(text);
        } catch (WastParseException tooLarge) {
            throw new WastOutOfVersionException("64-bit memory offset");
        }
    }

    /**
     * Converts a value type keyword to its binary type code.
     * 값 타입 키워드를 바이너리 타입 코드로 바꾼다.
     *
     * @param atom type keyword / 타입 키워드
     * @return binary type code / 바이너리 타입 코드
     * @throws WastOutOfVersionException for a post-2.0 reference type / 2.0 이후의 참조 타입일 때
     * @throws WastParseException for an unknown keyword / 알 수 없는 키워드일 때
     */
    private static int valueTypeCode(String atom) {
        int code = Numbers.parseValueTypeCode(atom);
        if (code < 0) {
            if (isFutureReferenceType(atom)) {
                throw new WastOutOfVersionException("reference type " + atom);
            }
            throw new WastParseException("Unknown value type: " + atom);
        }
        return code;
    }

    /**
     * Tells whether a keyword names a post-2.0 reference or heap type.
     * 키워드가 2.0 이후의 참조·힙 타입 이름인지 알려 준다.
     *
     * @param atom keyword / 키워드
     * @return true for GC or exception types / GC·예외 타입이면 true
     */
    private static boolean isFutureReferenceType(String atom) {
        return "anyref".equals(atom) || "eqref".equals(atom) || "i31ref".equals(atom)
                || "structref".equals(atom) || "arrayref".equals(atom) || "exnref".equals(atom)
                || "nullref".equals(atom) || "nullfuncref".equals(atom) || "nullexternref".equals(atom)
                || "any".equals(atom) || "eq".equals(atom) || "i31".equals(atom) || "struct".equals(atom)
                || "array".equals(atom) || "exn".equals(atom) || "none".equals(atom)
                || "nofunc".equals(atom) || "noextern".equals(atom) || "noexn".equals(atom);
    }

    /**
     * Decodes a name string as UTF-8.
     * 이름 문자열을 UTF-8 로 해독한다.
     *
     * @param bytes raw name bytes / 원시 이름 바이트
     * @return text / 문자열
     */
    private static String decodeName(byte[] bytes) {
        // 이름은 유효한 UTF-8 스칼라 값이어야 한다.
        return Utf8.decode(bytes, 0, bytes.length);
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
        // 명시한 type 필드의 이름과 시그니처를 먼저 등록한다.
        for (int index = 0; index < fields.size(); index++) {
            if (fields.get(index) instanceof TypeField) {
                TypeField type = (TypeField) fields.get(index);
                typeNames.define(type.name);
                types.add(new FunctionSignature(type.params, type.results));
            }
        }
        // 각 인덱스 공간은 가져오기가 먼저, 정의가 뒤에 온다.
        List<FuncEntry> functions = new ArrayList<FuncEntry>();
        Map<Field, FuncEntry> entryByField = new HashMap<Field, FuncEntry>();
        List<ItemEntry> tables = new ArrayList<ItemEntry>();
        List<ItemEntry> memories = new ArrayList<ItemEntry>();
        List<ItemEntry> globals = new ArrayList<ItemEntry>();
        // 가져오기 필드를 종류별 색인 공간에 먼저 배정한다.
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field instanceof ImportField) {
                ImportField entry = (ImportField) field;
                if (entry.kind == 0) {
                    FuncEntry functionEntry = new FuncEntry(functionNames.define(entry.targetName), entry, null);
                    functions.add(functionEntry);
                    entryByField.put(field, functionEntry);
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
                FuncEntry functionEntry = new FuncEntry(functionNames.define(entry.name), null, entry);
                functions.add(functionEntry);
                entryByField.put(field, functionEntry);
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
        // 모듈 안에 정의한 항목을 가져오기 뒤의 색인에 배정한다.
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field instanceof FuncField && ((FuncField) field).importModule == null) {
                FuncField entry = (FuncField) field;
                FuncEntry functionEntry = new FuncEntry(functionNames.define(entry.name), null, entry);
                functions.add(functionEntry);
                entryByField.put(field, functionEntry);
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
        NameSpace elementNames = new NameSpace();
        NameSpace dataNames = new NameSpace();
        // 요소와 데이터 세그먼트의 이름을 선언 순서로 등록한다.
        for (int index = 0; index < fields.size(); index++) {
            if (fields.get(index) instanceof ElemField) {
                elementNames.define(((ElemField) fields.get(index)).name);
            } else if (fields.get(index) instanceof DataField) {
                dataNames.define(((DataField) fields.get(index)).name);
            }
        }
        ModuleNames names = new ModuleNames(typeNames, functionNames, tableNames, memoryNames, globalNames,
                elementNames, dataNames, types);
        // 함수 타입을 확정하며 인라인 타입을 뒤에 삽입한다. 필드 원본 순서로 처리해야
        // (type N) 참조가 앞선 함수의 인라인 타입을 볼 수 있다.
        List<Integer> definedTypeIndices = new ArrayList<Integer>();
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            FuncEntry entry = entryByField.get(field);
            if (entry == null) {
                continue;
            }
            TypeUse use = entry.importEntry != null ? entry.importEntry.typeUse : entry.definition.typeUse;
            entry.typeIndex = resolveTypeUse(use, typeNames, types);
            entry.paramCount = entry.typeIndex < types.size() ? types.get(entry.typeIndex).params.size() : 0;
            if (entry.definition != null && entry.definition.importModule == null) {
                definedTypeIndices.add(Integer.valueOf(entry.typeIndex));
            }
        }
        // 타입 섹션을 쓰기 전에 본문의 블록·간접 호출 타입도 확정해 두어야
        // 코드 인코딩 중에 새 타입이 뒤늦게 추가되지 않는다.
        EncodingContext prepareContext = new EncodingContext(names, new NameSpace());
        for (int index = 0; index < functions.size(); index++) {
            FuncEntry entry = functions.get(index);
            if (entry.definition != null && entry.definition.importModule == null) {
                prepareTypes(entry.definition.body, prepareContext);
            }
        }
        // 내보내기를 함수·테이블·메모리·전역 인덱스와 함께 모은다.
        List<ExportEntry> exports = new ArrayList<ExportEntry>();
        StartField start = null;
        // export 필드를 모으고 start 필드를 찾는다.
        for (int index = 0; index < fields.size(); index++) {
            Field field = fields.get(index);
            if (field instanceof ExportField) {
                ExportField entry = (ExportField) field;
                exports.add(new ExportEntry(entry.name, entry.kind, entry.target, null));
            } else if (field instanceof StartField) {
                start = (StartField) field;
            }
        }
        // 정의한 함수마다 인라인 export 를 확인한다.
        for (int index = 0; index < functions.size(); index++) {
            if (functions.get(index).definition != null) {
                List<String> inline = functions.get(index).definition.inlineExports;
                // 함수의 인라인 export 이름을 내보내기 목록에 더한다.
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
            // 정의한 함수의 타입 색인을 함수 섹션에 쓴다.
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
            // 내보내기마다 이름, 종류, 해석한 색인을 쓴다.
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
        writeDataCountSection(module, fields, names);
        writeCodeSection(module, functions, names);
        writeDataSection(module, fields, names);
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
        // 각 항목의 인라인 export 를 확인한다.
        for (int index = 0; index < items.size(); index++) {
            List<String> inline = items.get(index).inlineExports();
            // 항목의 export 이름을 해당 색인과 함께 더한다.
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
        // 함수 타입을 선언 순서대로 타입 섹션에 쓴다.
        for (int index = 0; index < types.size(); index++) {
            FunctionSignature signature = types.get(index);
            section.u8(FUNC_FORM);
            section.u32(signature.params.size());
            // 타입의 매개변수 값 타입을 쓴다.
            for (int item = 0; item < signature.params.size(); item++) {
                section.u8(signature.params.get(item).intValue());
            }
            section.u32(signature.results.size());
            // 타입의 결과 값 타입을 쓴다.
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
        // 가져온 함수를 가져오기 목록에 담는다.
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
        // 가져오기마다 모듈명, 이름, 종류별 설명을 쓴다.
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
        // 가져온 테이블·메모리·전역 항목을 목록에 담는다.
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
    private static void writeLimits(BinaryWriter section, long[] limits) {
        if (limits[1] == -1) {
            section.u8(0);
            section.u32((int) limits[0]);
        } else {
            section.u8(1);
            section.u32((int) limits[0]);
            section.u32((int) limits[1]);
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
        // 정의한 테이블의 요소 타입과 크기 범위를 쓴다.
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
        // 정의한 메모리의 크기 범위를 쓴다.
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
        // 정의한 전역의 타입, 가변성, 초기화 식을 쓴다.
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
        // elem 필드를 각각 세그먼트 바이트로 부호화한다.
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
                    segment.expressions.addAll(table.inlineElemExpressions);
                    segments.add(encodeElement(segment, names));
                }
            }
        }
        if (segments.isEmpty()) {
            return;
        }
        BinaryWriter section = new BinaryWriter();
        section.u32(segments.size());
        // 부호화한 요소 세그먼트를 섹션에 잇는다.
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
        // flags 4 는 funcref 의 표 0 전용이므로 다른 타입은 표 인덱스와 reftype 을 쓴다.
        boolean shortExpression = table == 0 && segment.type == 0x70;
        if (segment.mode == 0) {
            if (expressions) {
                if (shortExpression) {
                    out.u32(4);
                    encodeExpression(out, segment.offset, names);
                } else {
                    out.u32(6);
                    out.u32(table);
                    encodeExpression(out, segment.offset, names);
                    out.u8(segment.type);
                }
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
        // 함수 참조를 함수 색인으로 바꿔 쓴다.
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
        // 요소 식을 하나씩 부호화한다.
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
        // data 필드를 각각 데이터 세그먼트로 부호화한다.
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
        // 메모리의 인라인 데이터를 active 세그먼트로 추가한다.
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
        BinaryWriter section = new BinaryWriter();
        section.u32(segments.size());
        // 부호화한 데이터 세그먼트를 섹션에 잇는다.
        for (int index = 0; index < segments.size(); index++) {
            section.raw(segments.get(index));
        }
        writeSection(module, 11, section);
    }

    /**
     * Writes the data count section before the code section when data exists.
     * 데이터가 있으면 코드 섹션 앞에 데이터 개수 섹션을 쓴다.
     *
     * @param module module writer / 모듈 기록기
     * @param fields module fields / 모듈 필드
     * @param names resolved name spaces / 해석된 이름 공간
     */
    private static void writeDataCountSection(BinaryWriter module, List<Field> fields, ModuleNames names) {
        int count = 0;
        // 명시 및 인라인 데이터 세그먼트의 개수를 센다.
        for (int index = 0; index < fields.size(); index++) {
            if (fields.get(index) instanceof DataField) {
                count++;
            } else if (fields.get(index) instanceof MemoryField
                    && ((MemoryField) fields.get(index)).inlineData != null) {
                count++;
            }
        }
        if (count == 0 && !usesBulkDataOps(fields)) {
            return;
        }
        // memory.init/data.drop 이 없어도 DataCount 는 데이터 섹션과 함께 유효하다.
        BinaryWriter section = new BinaryWriter();
        section.u32(count);
        writeSection(module, 12, section);
    }

    /**
     * Tells whether any defined function uses memory.init or data.drop.
     * 정의 함수가 memory.init 또는 data.drop 을 쓰는지 알려 준다.
     *
     * @param fields module fields / 모듈 필드
     * @return true when a data index instruction exists / 데이터 인덱스 명령이 있으면 true
     */
    private static boolean usesBulkDataOps(List<Field> fields) {
        // 함수 본문에 데이터 색인을 쓰는 명령이 있는지 찾는다.
        for (int index = 0; index < fields.size(); index++) {
            if (fields.get(index) instanceof FuncField) {
                if (mentionsDataOp(((FuncField) fields.get(index)).body)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Recursively checks an instruction list for memory.init or data.drop.
     * 명령 목록에서 memory.init·data.drop 을 재귀적으로 찾는다.
     *
     * @param instructions instructions / 명령
     * @return true when found / 찾으면 true
     */
    private static boolean mentionsDataOp(List<Instr> instructions) {
        // 피연산자와 중첩 본문까지 memory.init·data.drop 을 찾는다.
        for (int index = 0; index < instructions.size(); index++) {
            Instr instruction = instructions.get(index);
            if ("memory.init".equals(instruction.getOp()) || "data.drop".equals(instruction.getOp())) {
                return true;
            }
            if (mentionsDataOp(instruction.getOperands()) || mentionsDataOp(instruction.getBody())) {
                return true;
            }
            if (instruction.getElseBody() != null && mentionsDataOp(instruction.getElseBody())) {
                return true;
            }
        }
        return false;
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
        // 코드 항목이 필요한 정의 함수의 수를 센다.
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
        // 정의 함수마다 지역 변수와 본문을 코드 항목으로 쓴다.
        for (int index = 0; index < functions.size(); index++) {
            FuncEntry entry = functions.get(index);
            if (entry.definition == null || entry.definition.importModule != null) {
                continue;
            }
            BinaryWriter body = new BinaryWriter();
            writeLocals(body, entry.definition.locals);
            NameSpace localNames = new NameSpace();
            // (type x) 로 매개변수를 참조한 경우에도 지역 변수 인덱스는 매개변수 뒤에서 시작한다.
            for (int item = 0; item < entry.paramCount; item++) {
                String paramName = item < entry.definition.typeUse.params.size()
                        ? entry.definition.typeUse.params.get(item).name : null;
                localNames.define(paramName);
            }
            // 선언한 지역 변수 이름을 매개변수 뒤에 등록한다.
            for (int item = 0; item < entry.definition.locals.size(); item++) {
                localNames.define(entry.definition.locals.get(item).name);
            }
            EncodingContext context = new EncodingContext(names, localNames);
            encodeExpression(body, entry.definition.body, context);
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
        encodeExpression(out, instructions, new EncodingContext(names, new NameSpace()));
    }

    /**
     * Resolves block and call_indirect type uses in a body tree so the type
     * section is final before it is written.
     * 타입 섹션을 쓰기 전에 본문 트리의 블록·간접 호출 타입 사용을 확정한다.
     *
     * @param instructions instructions to walk / 순회할 명령
     * @param context encoding context / 인코딩 문맥
     */
    private static void prepareTypes(List<Instr> instructions, EncodingContext context) {
        // 명령 트리를 돌며 블록 타입에 필요한 시그니처를 미리 모은다.
        for (int index = 0; index < instructions.size(); index++) {
            Instr instruction = instructions.get(index);
            String op = instruction.getOp();
            List<Integer> params = new ArrayList<Integer>();
            List<Integer> results = new ArrayList<Integer>();
            String typeRef = null;
            // 즉시값에서 type·param·result 표기를 분류한다.
            for (int item = 0; item < instruction.getImmediates().size(); item++) {
                String immediate = instruction.getImmediates().get(item);
                if (immediate.startsWith("type=")) {
                    typeRef = immediate.substring(5);
                } else if (immediate.startsWith("param=")) {
                    params.add(Integer.valueOf(Integer.parseInt(immediate.substring(6))));
                } else if (immediate.startsWith("result=")) {
                    results.add(Integer.valueOf(Integer.parseInt(immediate.substring(7))));
                }
            }
            if ("call_indirect".equals(op)
                    || (("block".equals(op) || "loop".equals(op) || "if".equals(op))
                        && (typeRef != null || !params.isEmpty() || !results.isEmpty()))) {
                resolveTypeIndex(typeRef, params, results, context);
            }
            prepareTypes(instruction.getOperands(), context);
            prepareTypes(instruction.getBody(), context);
            if (instruction.getElseBody() != null) {
                prepareTypes(instruction.getElseBody(), context);
            }
        }
    }

    /**
     * Encodes an instruction list followed by end with label and local context.
     * 레이블·지역 변수 문맥과 함께 명령 목록을 end 로 끝내 인코딩한다.
     *
     * @param out destination / 대상
     * @param instructions instructions / 명령
     * @param context encoding context / 인코딩 문맥
     */
    private static void encodeExpression(BinaryWriter out, List<Instr> instructions, EncodingContext context) {
        // 식의 명령을 순서대로 부호화한다.
        for (int index = 0; index < instructions.size(); index++) {
            encodeInstruction(out, instructions.get(index), context);
        }
        out.u8(0x0b);
    }

    /**
     * Encodes one instruction with its immediates.
     * 즉시값과 함께 명령 하나를 인코딩한다.
     *
     * @param out destination / 대상
     * @param instruction instruction / 명령
     * @param context encoding context / 인코딩 문맥
     */
    private static void encodeInstruction(BinaryWriter out, Instr instruction, EncodingContext context) {
        String op = instruction.getOp();
        List<String> immediates = instruction.getImmediates();
        if ("offset".equals(op) || "item".equals(op)) {
            // offset·item 래퍼 안의 명령만 부호화한다.
            for (int index = 0; index < instruction.getBody().size(); index++) {
                encodeInstruction(out, instruction.getBody().get(index), context);
            }
            return;
        }
        if ("block".equals(op) || "loop".equals(op) || "if".equals(op)) {
            String label = null;
            // 즉시값에서 블록 레이블을 찾는다.
            for (int index = 0; index < immediates.size(); index++) {
                if (immediates.get(index).startsWith("label=")) {
                    label = immediates.get(index).substring(6);
                }
            }
            // 접힌 if 는 조건 명령을 opcode 앞에 둔다.
            encodeBlockBody(out, instruction.getOperands(), context);
            out.u8("block".equals(op) ? 0x02 : ("loop".equals(op) ? 0x03 : 0x04));
            writeBlockType(out, immediates, context);
            context.labels.add(label);
            encodeBlockBody(out, instruction.getBody(), context);
            if (instruction.getElseBody() != null) {
                out.u8(0x05);
                encodeBlockBody(out, instruction.getElseBody(), context);
            }
            out.u8(0x0b);
            context.labels.remove(context.labels.size() - 1);
            return;
        }
        // 접힌 피연산자를 먼저 인코딩한다.
        encodeBlockBody(out, instruction.getOperands(), context);
        encodePlain(out, instruction, context);
    }

    /**
     * Encodes a block body without a trailing end.
     * 끝 end 없이 블록 본문을 인코딩한다.
     *
     * @param out destination / 대상
     * @param body body instructions / 본문 명령
     * @param context encoding context / 인코딩 문맥
     */
    private static void encodeBlockBody(BinaryWriter out, List<Instr> body, EncodingContext context) {
        // 블록 본문의 명령을 차례로 부호화한다.
        for (int index = 0; index < body.size(); index++) {
            encodeInstruction(out, body.get(index), context);
        }
    }

    /**
     * Writes a block type: empty, one result value type or a type index.
     * 블록 타입을 쓴다: 빈 타입, 결과 값 타입 하나, 타입 인덱스.
     *
     * @param out destination / 대상
     * @param immediates block immediates
     * @param context encoding context / 인코딩 문맥
     */
    private static void writeBlockType(BinaryWriter out, List<String> immediates, EncodingContext context) {
        List<Integer> params = new ArrayList<Integer>();
        List<Integer> results = new ArrayList<Integer>();
        String typeRef = null;
        // 블록 타입 즉시값을 타입 참조, 매개변수, 결과로 나눈다.
        for (int index = 0; index < immediates.size(); index++) {
            String immediate = immediates.get(index);
            if (immediate.startsWith("type=")) {
                typeRef = immediate.substring(5);
            } else if (immediate.startsWith("param=")) {
                params.add(Integer.valueOf(Integer.parseInt(immediate.substring(6))));
            } else if (immediate.startsWith("result=")) {
                results.add(Integer.valueOf(Integer.parseInt(immediate.substring(7))));
            }
        }
        if (typeRef == null && params.isEmpty() && results.isEmpty()) {
            out.u8(0x40);
            return;
        }
        if (typeRef == null && params.isEmpty() && results.size() == 1) {
            out.u8(results.get(0).intValue());
            return;
        }
        out.s64(resolveTypeIndex(typeRef, params, results, context));
    }

    /**
     * Encodes a 0xFC bulk memory or table instruction.
     * 0xFC 벌크 메모리·테이블 명령을 인코딩한다.
     *
     * @param out destination / 대상
     * @param op opcode name / opcode 이름
     * @param immediates index immediates / 인덱스 즉시값
     * @param context encoding context / 인코딩 문맥
     */
    private static void encodeBulk(BinaryWriter out, String op, List<String> immediates, EncodingContext context) {
        if ("memory.init".equals(op)) {
            out.u8(0xfc).u32(8).u32(context.names.datas.resolve(immediates.get(0))).u32(0);
            return;
        }
        if ("data.drop".equals(op)) {
            out.u8(0xfc).u32(9).u32(context.names.datas.resolve(immediates.get(0)));
            return;
        }
        if ("memory.copy".equals(op)) {
            out.u8(0xfc).u32(10).u32(0).u32(0);
            return;
        }
        if ("memory.fill".equals(op)) {
            out.u8(0xfc).u32(11).u32(0);
            return;
        }
        if ("table.init".equals(op)) {
            int table = immediates.size() == 2 ? context.names.tables.resolve(immediates.get(0)) : 0;
            int element = context.names.elements.resolve(immediates.get(immediates.size() - 1));
            out.u8(0xfc).u32(12).u32(element).u32(table);
            return;
        }
        if ("elem.drop".equals(op)) {
            out.u8(0xfc).u32(13).u32(context.names.elements.resolve(immediates.get(0)));
            return;
        }
        if ("table.copy".equals(op)) {
            int destination = immediates.size() == 2 ? context.names.tables.resolve(immediates.get(0)) : 0;
            int source = immediates.size() == 2 ? context.names.tables.resolve(immediates.get(1)) : 0;
            out.u8(0xfc).u32(14).u32(destination).u32(source);
            return;
        }
        int table = immediates.isEmpty() ? 0 : context.names.tables.resolve(immediates.get(0));
        int sub = "table.grow".equals(op) ? 15 : ("table.size".equals(op) ? 16 : 17);
        out.u8(0xfc).u32(sub).u32(table);
    }

    /**
     * Resolves a type use to a type index, appending an implicit type when needed.
     * 타입 사용을 타입 인덱스로 확정하고 필요하면 암시 타입을 뒤에 붙인다.
     *
     * @param typeRef referenced type or null / 참조 타입 또는 null
     * @param params parameter type codes / 매개변수 타입 코드
     * @param results result type codes / 결과 타입 코드
     * @param context encoding context / 인코딩 문맥
     * @return type index / 타입 인덱스
     */
    private static int resolveTypeIndex(String typeRef, List<Integer> params, List<Integer> results,
            EncodingContext context) {
        if (typeRef != null) {
            int index = context.names.typeNames.resolve(typeRef);
            if ((!params.isEmpty() || !results.isEmpty()) && index >= 0 && index < context.names.types.size()
                    && !context.names.types.get(index).equals(FunctionSignature.fromCodes(params, results))) {
                // 인라인 선언은 참조한 타입과 문법적으로 같아야 한다.
                throw new WastParseException("inline function type does not match " + typeRef);
            }
            return index;
        }
        List<Param> paramList = new ArrayList<Param>();
        // 매개변수 타입으로 이름 없는 매개변수 목록을 만든다.
        for (int index = 0; index < params.size(); index++) {
            paramList.add(new Param(null, params.get(index).intValue()));
        }
        FunctionSignature signature = new FunctionSignature(paramList, results);
        // 같은 시그니처의 타입이 이미 있는지 찾는다.
        for (int index = 0; index < context.names.types.size(); index++) {
            if (context.names.types.get(index).equals(signature)) {
                return index;
            }
        }
        context.names.types.add(signature);
        return context.names.types.size() - 1;
    }

    /**
     * Encodes a non-structured instruction.
     * 구조화되지 않은 명령을 인코딩한다.
     *
     * @param out destination / 대상
     * @param instruction instruction / 명령
     * @param context encoding context / 인코딩 문맥
     */
    private static void encodePlain(BinaryWriter out, Instr instruction, EncodingContext context) {
        String op = instruction.getOp();
        List<String> immediates = instruction.getImmediates();
        if ("select".equals(op)) {
            List<Integer> results = new ArrayList<Integer>();
            // select 의 result 즉시값에서 타입 코드를 모은다.
            for (int index = 0; index < immediates.size(); index++) {
                if (immediates.get(index).startsWith("result=")) {
                    results.add(Integer.valueOf(Integer.parseInt(immediates.get(index).substring(7))));
                }
            }
            if (results.isEmpty()) {
                out.u8(0x1b);
            } else {
                out.u8(0x1c);
                out.u32(results.size());
                // 타입 지정 select 의 결과 타입을 쓴다.
                for (int index = 0; index < results.size(); index++) {
                    out.u8(results.get(index).intValue());
                }
            }
            return;
        }
        // 즉시값이 없는 명령
        int plain = plainOpcode(op);
        if (plain >= 0) {
            out.u8(plain);
            return;
        }
        if ("local.get".equals(op) || "local.set".equals(op) || "local.tee".equals(op)) {
            out.u8("local.get".equals(op) ? 0x20 : ("local.set".equals(op) ? 0x21 : 0x22));
            out.u32(context.locals.resolve(immediates.get(0)));
            return;
        }
        if ("global.get".equals(op) || "global.set".equals(op)) {
            out.u8("global.get".equals(op) ? 0x23 : 0x24);
            out.u32(context.names.globals.resolve(immediates.get(0)));
            return;
        }
        if ("br".equals(op) || "br_if".equals(op)) {
            out.u8("br".equals(op) ? 0x0c : 0x0d);
            out.u32(resolveLabel(immediates.get(0), context));
            return;
        }
        if ("br_table".equals(op)) {
            out.u8(0x0e);
            // 마지막 인덱스가 기본 레이블이다.
            out.u32(immediates.size() - 1);
            for (int index = 0; index < immediates.size(); index++) {
                out.u32(resolveLabel(immediates.get(index), context));
            }
            return;
        }
        if ("call".equals(op)) {
            out.u8(0x10);
            out.u32(context.names.functions.resolve(immediates.get(0)));
            return;
        }
        if ("call_indirect".equals(op)) {
            out.u8(0x11);
            int table = 0;
            List<String> typeImmediates = new ArrayList<String>();
            // call_indirect 의 테이블 지정과 타입 즉시값을 분리한다.
            for (int index = 0; index < immediates.size(); index++) {
                if (immediates.get(index).startsWith("table=")) {
                    table = context.names.tables.resolve(immediates.get(index).substring(6));
                } else {
                    typeImmediates.add(immediates.get(index));
                }
            }
            BinaryWriter typeWriter = new BinaryWriter();
            List<Integer> params = new ArrayList<Integer>();
            List<Integer> results = new ArrayList<Integer>();
            String typeRef = null;
            // 타입 즉시값을 타입 참조, 매개변수, 결과로 나눈다.
            for (int index = 0; index < typeImmediates.size(); index++) {
                String immediate = typeImmediates.get(index);
                if (immediate.startsWith("type=")) {
                    typeRef = immediate.substring(5);
                } else if (immediate.startsWith("param=")) {
                    params.add(Integer.valueOf(Integer.parseInt(immediate.substring(6))));
                } else if (immediate.startsWith("result=")) {
                    results.add(Integer.valueOf(Integer.parseInt(immediate.substring(7))));
                }
            }
            typeWriter.u32(resolveTypeIndex(typeRef, params, results, context));
            out.raw(typeWriter.toByteArray());
            out.u32(table);
            return;
        }
        if ("table.get".equals(op) || "table.set".equals(op)) {
            out.u8("table.get".equals(op) ? 0x25 : 0x26);
            // 테이블 인덱스를 생략하면 0 이다.
            out.u32(immediates.isEmpty() ? 0 : context.names.tables.resolve(immediates.get(0)));
            return;
        }
        if ("ref.func".equals(op)) {
            out.u8(0xd2);
            out.u32(context.names.functions.resolve(immediates.get(0)));
            return;
        }
        if ("ref.null".equals(op)) {
            out.u8(0xd0);
            out.u8(referenceTypeCode(immediates.get(0)));
            return;
        }
        if (isConstant(op)) {
            encodeConstant(out, op, immediates.get(0));
            return;
        }
        if (op.startsWith("i32.trunc_sat_") || op.startsWith("i64.trunc_sat_")) {
            // 0xFC 0..7 포화 변환
            String[] names = { "i32.trunc_sat_f32_s", "i32.trunc_sat_f32_u", "i32.trunc_sat_f64_s",
                "i32.trunc_sat_f64_u", "i64.trunc_sat_f32_s", "i64.trunc_sat_f32_u",
                "i64.trunc_sat_f64_s", "i64.trunc_sat_f64_u" };
            // 포화 변환 이름을 찾아 0xFC 하위 번호를 쓴다.
            for (int index = 0; index < names.length; index++) {
                if (names[index].equals(op)) {
                    out.u8(0xfc).u32(index);
                    return;
                }
            }
        }
        if (isSimdOp(op)) {
            out.u8(0xfd);
            out.u32(simdSubopcode(op));
            encodeSimdImmediates(out, op, immediates);
            return;
        }
        if (isBulkOp(op)) {
            encodeBulk(out, op, immediates, context);
            return;
        }
        if (isMemoryAccess(op) || op.startsWith("memory.")) {
            int opcode = memoryOpcode(op);
            if (opcode < 0) {
                throw new WastParseException("Unknown memory instruction: " + op);
            }
            out.u8(opcode);
            if (op.startsWith("memory.")) {
                // memory.size/grow 는 예약된 메모리 인덱스 0 을 뒤에 쓴다.
                out.u32(0);
                return;
            }
            int offset = 0;
            int align = naturalAlignment(op);
            // 메모리 명령의 offset·align 즉시값을 읽는다.
            for (int index = 0; index < immediates.size(); index++) {
                String immediate = immediates.get(index);
                if (immediate.startsWith("offset=")) {
                    offset = parseOffset(immediate.substring(7));
                } else if (immediate.startsWith("align=")) {
                    int alignment = Numbers.parseI32(immediate.substring(6));
                    // 텍스트의 align 은 2의 거듭제곱 바이트 수이고 바이너리는 log2 이다.
                    if (alignment <= 0 || (alignment & (alignment - 1)) != 0) {
                        throw new WastParseException("Alignment must be a positive power of two");
                    }
                    align = Integer.numberOfTrailingZeros(alignment);
                }
            }
            out.u32(align);
            out.u32(offset);
            return;
        }
        if (isPostVersionInstruction(op)) {
            throw new WastOutOfVersionException("instruction " + op);
        }
        throw new WastParseException("Instruction not supported yet: " + op);
    }

    /**
     * Tells whether a name belongs to a post-2.0 instruction proposal
     * (function references, GC, exceptions or tail calls).
     * 이름이 2.0 이후 명령 제안(함수 참조, GC, 예외 처리, 꼬리 호출)에 속하는지
     * 알려 준다.
     *
     * @param op opcode name / opcode 이름
     * @return true for a later-proposal instruction / 뒤 제안의 명령이면 true
     */
    private static boolean isPostVersionInstruction(String op) {
        return "call_ref".equals(op) || "return_call".equals(op) || "return_call_indirect".equals(op)
                || "return_call_ref".equals(op) || "ref.as_non_null".equals(op)
                || op.startsWith("br_on_") || op.startsWith("struct.") || op.startsWith("array.")
                || op.startsWith("i31.") || "ref.eq".equals(op) || "ref.test".equals(op)
                || "ref.cast".equals(op) || "throw".equals(op) || "throw_ref".equals(op)
                || "try_table".equals(op) || "ref.i31".equals(op)
                || "any.convert_extern".equals(op) || "extern.convert_any".equals(op);
    }

    /**
     * Encodes a constant instruction.
     * 상수 명령을 인코딩한다.
     *
     * @param out destination / 대상
     * @param op opcode name / opcode 이름
     * @param literal literal text / 리터럴 텍스트
     */
    private static void encodeConstant(BinaryWriter out, String op, String literal) {
        if ("i32.const".equals(op)) {
            out.u8(0x41).s32(Numbers.parseI32(literal));
        } else if ("i64.const".equals(op)) {
            out.u8(0x42).s64(Numbers.parseI64(literal));
        } else if ("f32.const".equals(op)) {
            // 부동소수 즉시값은 LEB 이 아니라 4바이트 리틀 엔디언 원시 비트다.
            int bits = Numbers.parseF32Bits(literal);
            out.u8(0x43);
            // f32 비트를 낮은 바이트부터 4번 쓴다.
            for (int index = 0; index < 4; index++) {
                out.u8((bits >>> (index * 8)) & 0xff);
            }
        } else {
            long bits = Numbers.parseF64Bits(literal);
            out.u8(0x44);
            // f64 비트를 낮은 바이트부터 8번 쓴다.
            for (int index = 0; index < 8; index++) {
                out.u8((int) ((bits >>> (index * 8)) & 0xff));
            }
        }
    }

    /**
     * Resolves a label identifier against the active label stack.
     * 활성 레이블 스택에서 레이블 이름을 해석한다.
     *
     * @param token label identifier or number / 레이블 이름 또는 숫자
     * @param context encoding context / 인코딩 문맥
     * @return label depth / 레이블 깊이
     */
    private static int resolveLabel(String token, EncodingContext context) {
        if (!token.startsWith("$")) {
            return Numbers.parseIndex(token);
        }
        // 안쪽 레이블부터 거슬러 이름이 같은 블록의 깊이를 구한다.
        for (int index = context.labels.size() - 1; index >= 0; index--) {
            if (token.equals(context.labels.get(index))) {
                return context.labels.size() - 1 - index;
            }
        }
        throw new WastParseException("Unknown label: " + token);
    }

    /**
     * Builds the SIMD text name table from the fixed Core §A.8 opcode list.
     * 고정 Core §A.8 opcode 목록으로 SIMD 텍스트 이름 표를 만든다.
     *
     * @return name to sub-opcode map / 이름에서 하위 번호로 가는 표
     */
    private static Map<String, Integer> createSimdNames() {
        Map<String, Integer> names = new HashMap<String, Integer>();
        register(names, 0, "v128.load", "v128.load8x8_s", "v128.load8x8_u", "v128.load16x4_s",
                "v128.load16x4_u", "v128.load32x2_s", "v128.load32x2_u", "v128.load8_splat",
                "v128.load16_splat", "v128.load32_splat", "v128.load64_splat", "v128.store");
        register(names, 12, "v128.const", "i8x16.shuffle", "i8x16.swizzle");
        register(names, 15, "i8x16.splat", "i16x8.splat", "i32x4.splat", "i64x2.splat", "f32x4.splat", "f64x2.splat");
        register(names, 21, "i8x16.extract_lane_s", "i8x16.extract_lane_u", "i8x16.replace_lane",
                "i16x8.extract_lane_s", "i16x8.extract_lane_u", "i16x8.replace_lane",
                "i32x4.extract_lane", "i32x4.replace_lane", "i64x2.extract_lane", "i64x2.replace_lane",
                "f32x4.extract_lane", "f32x4.replace_lane", "f64x2.extract_lane", "f64x2.replace_lane");
        // i8x16·i16x8·i32x4 비교 명령을 10 간격 번호로 등록한다.
        for (int group = 0; group < 3; group++) {
            String prefix = group == 0 ? "i8x16." : (group == 1 ? "i16x8." : "i32x4.");
            register(names, 35 + group * 10, prefix + "eq", prefix + "ne", prefix + "lt_s", prefix + "lt_u",
                    prefix + "gt_s", prefix + "gt_u", prefix + "le_s", prefix + "le_u", prefix + "ge_s", prefix + "ge_u");
        }
        register(names, 65, "f32x4.eq", "f32x4.ne", "f32x4.lt", "f32x4.gt", "f32x4.le", "f32x4.ge");
        register(names, 71, "f64x2.eq", "f64x2.ne", "f64x2.lt", "f64x2.gt", "f64x2.le", "f64x2.ge");
        register(names, 77, "v128.not", "v128.and", "v128.andnot", "v128.or", "v128.xor",
                "v128.bitselect", "v128.any_true");
        register(names, 84, "v128.load8_lane", "v128.load16_lane", "v128.load32_lane", "v128.load64_lane",
                "v128.store8_lane", "v128.store16_lane", "v128.store32_lane", "v128.store64_lane");
        register(names, 92, "v128.load32_zero", "v128.load64_zero");
        register(names, 94, "f32x4.demote_f64x2_zero", "f64x2.promote_low_f32x4");
        register(names, 96, "i8x16.abs", "i8x16.neg", "i8x16.popcnt", "i8x16.all_true", "i8x16.bitmask",
                "i8x16.narrow_i16x8_s", "i8x16.narrow_i16x8_u");
        register(names, 103, "f32x4.ceil", "f32x4.floor", "f32x4.trunc", "f32x4.nearest");
        register(names, 107, "i8x16.shl", "i8x16.shr_s", "i8x16.shr_u", "i8x16.add", "i8x16.add_sat_s",
                "i8x16.add_sat_u", "i8x16.sub", "i8x16.sub_sat_s", "i8x16.sub_sat_u");
        register(names, 116, "f64x2.ceil", "f64x2.floor");
        register(names, 118, "i8x16.min_s", "i8x16.min_u", "i8x16.max_s", "i8x16.max_u");
        register(names, 122, "f64x2.trunc", "i8x16.avgr_u");
        register(names, 124, "i16x8.extadd_pairwise_i8x16_s", "i16x8.extadd_pairwise_i8x16_u",
                "i32x4.extadd_pairwise_i16x8_s", "i32x4.extadd_pairwise_i16x8_u");
        register(names, 128, "i16x8.abs", "i16x8.neg", "i16x8.q15mulr_sat_s", "i16x8.all_true", "i16x8.bitmask",
                "i16x8.narrow_i32x4_s", "i16x8.narrow_i32x4_u",
                "i16x8.extend_low_i8x16_s", "i16x8.extend_high_i8x16_s",
                "i16x8.extend_low_i8x16_u", "i16x8.extend_high_i8x16_u",
                "i16x8.shl", "i16x8.shr_s", "i16x8.shr_u",
                "i16x8.add", "i16x8.add_sat_s", "i16x8.add_sat_u", "i16x8.sub", "i16x8.sub_sat_s", "i16x8.sub_sat_u");
        register(names, 148, "f64x2.nearest", "i16x8.mul", "i16x8.min_s", "i16x8.min_u", "i16x8.max_s", "i16x8.max_u");
        register(names, 155, "i16x8.avgr_u");
        register(names, 156, "i16x8.extmul_low_i8x16_s", "i16x8.extmul_high_i8x16_s",
                "i16x8.extmul_low_i8x16_u", "i16x8.extmul_high_i8x16_u");
        register(names, 160, "i32x4.abs", "i32x4.neg");
        register(names, 163, "i32x4.all_true", "i32x4.bitmask");
        register(names, 167, "i32x4.extend_low_i16x8_s", "i32x4.extend_high_i16x8_s",
                "i32x4.extend_low_i16x8_u", "i32x4.extend_high_i16x8_u",
                "i32x4.shl", "i32x4.shr_s", "i32x4.shr_u", "i32x4.add");
        register(names, 177, "i32x4.sub");
        register(names, 181, "i32x4.mul", "i32x4.min_s", "i32x4.min_u", "i32x4.max_s", "i32x4.max_u",
                "i32x4.dot_i16x8_s");
        register(names, 188, "i32x4.extmul_low_i16x8_s", "i32x4.extmul_high_i16x8_s",
                "i32x4.extmul_low_i16x8_u", "i32x4.extmul_high_i16x8_u");
        register(names, 192, "i64x2.abs", "i64x2.neg");
        register(names, 195, "i64x2.all_true", "i64x2.bitmask");
        register(names, 199, "i64x2.extend_low_i32x4_s", "i64x2.extend_high_i32x4_s",
                "i64x2.extend_low_i32x4_u", "i64x2.extend_high_i32x4_u",
                "i64x2.shl", "i64x2.shr_s", "i64x2.shr_u", "i64x2.add");
        register(names, 209, "i64x2.sub");
        register(names, 212, "i64x2.mul", "i64x2.eq", "i64x2.ne", "i64x2.lt_s", "i64x2.gt_s", "i64x2.le_s", "i64x2.ge_s");
        register(names, 219, "i64x2.extmul_low_i32x4_s", "i64x2.extmul_high_i32x4_s",
                "i64x2.extmul_low_i32x4_u", "i64x2.extmul_high_i32x4_u");
        register(names, 223, "f32x4.abs", "f32x4.neg");
        register(names, 226, "f32x4.sqrt", "f32x4.add", "f32x4.sub", "f32x4.mul", "f32x4.div",
                "f32x4.min", "f32x4.max", "f32x4.pmin", "f32x4.pmax");
        register(names, 235, "f64x2.abs", "f64x2.neg");
        register(names, 238, "f64x2.sqrt", "f64x2.add", "f64x2.sub", "f64x2.mul", "f64x2.div",
                "f64x2.min", "f64x2.max", "f64x2.pmin", "f64x2.pmax");
        register(names, 247, "i32x4.trunc_sat_f32x4_s", "i32x4.trunc_sat_f32x4_u",
                "f32x4.convert_i32x4_s", "f32x4.convert_i32x4_u",
                "i32x4.trunc_sat_f64x2_s_zero", "i32x4.trunc_sat_f64x2_u_zero",
                "f64x2.convert_low_i32x4_s", "f64x2.convert_low_i32x4_u");
        return names;
    }

    /**
     * Registers a consecutive group of opcode names.
     * 연속한 opcode 이름 묶음을 등록한다.
     *
     * @param names destination map / 대상 표
     * @param first first sub-opcode / 첫 하위 번호
     * @param ops names in order / 순서대로의 이름
     */
    private static void register(Map<String, Integer> names, int first, String... ops) {
        // 이름을 첫 번호부터 연속한 하위 번호에 등록한다.
        for (int index = 0; index < ops.length; index++) {
            names.put(ops[index], Integer.valueOf(first + index));
        }
    }

    /**
     * Tells whether a name is a SIMD instruction.
     * 이름이 SIMD 명령인지 알려 준다.
     *
     * @param op opcode name / opcode 이름
     * @return true when registered / 등록되어 있으면 true
     */
    private static boolean isSimdOp(String op) {
        return SIMD_NAMES.containsKey(op);
    }

    /**
     * Returns the 0xFD sub-opcode of a SIMD name.
     * SIMD 이름의 0xFD 하위 번호를 반환한다.
     *
     * @param op opcode name / opcode 이름
     * @return sub-opcode / 하위 번호
     */
    private static int simdSubopcode(String op) {
        return SIMD_NAMES.get(op).intValue();
    }

    /**
     * Tells whether a SIMD instruction has a lane immediate.
     * SIMD 명령에 lane 즉시값이 있는지 알려 준다.
     *
     * @param op opcode name / opcode 이름
     * @return true for extract/replace and lane memory ops / extract/replace 와 lane 메모리 명령이면 true
     */
    private static boolean hasLaneImmediate(String op) {
        return op.indexOf("extract_lane") >= 0 || op.indexOf("replace_lane") >= 0
                || (op.endsWith("_lane") && (op.startsWith("v128.load") || op.startsWith("v128.store")));
    }

    /**
     * Returns the number of lanes of a v128.const shape.
     * v128.const 형태의 lane 수를 반환한다.
     *
     * @param shape shape keyword / 형태 키워드
     * @return lane count / lane 수
     */
    private static int lanesOfShape(String shape) {
        if ("i8x16".equals(shape)) {
            return 16;
        }
        if ("i16x8".equals(shape)) {
            return 8;
        }
        if ("i32x4".equals(shape) || "f32x4".equals(shape)) {
            return 4;
        }
        if ("i64x2".equals(shape) || "f64x2".equals(shape)) {
            return 2;
        }
        throw new WastParseException("Unknown v128.const shape: " + shape);
    }

    /**
     * Encodes SIMD immediates: memarg, lane, constant bytes or shuffle mask.
     * SIMD 즉시값을 인코딩한다: memarg, lane, 상수 바이트 또는 셔플 마스크.
     *
     * @param out destination / 대상
     * @param op opcode name / opcode 이름
     * @param immediates parsed immediates / 해석한 즉시값
     */
    private static void encodeSimdImmediates(BinaryWriter out, String op, List<String> immediates) {
        int sub = simdSubopcode(op);
        if (sub <= 11 || (sub >= 84 && sub <= 93)) {
            int offset = 0;
            int align = simdNaturalAlignment(sub);
            // SIMD 메모리 명령의 offset·align 즉시값을 읽는다.
            for (int index = 0; index < immediates.size(); index++) {
                String immediate = immediates.get(index);
                if (immediate.startsWith("offset=")) {
                    offset = parseOffset(immediate.substring(7));
                } else if (immediate.startsWith("align=")) {
                    int alignment = Numbers.parseI32(immediate.substring(6));
                    if (alignment <= 0 || (alignment & (alignment - 1)) != 0) {
                        throw new WastParseException("Alignment must be a positive power of two");
                    }
                    align = Integer.numberOfTrailingZeros(alignment);
                }
            }
            out.u32(align);
            out.u32(offset);
        }
        if (hasLaneImmediate(op)) {
            out.u8(parseLane(immediates.get(immediates.size() - 1)));
        }
        if (sub == 12) {
            out.raw(packVector(immediates));
        } else if (sub == 13) {
            if (immediates.size() != 16) {
                throw new WastParseException("wrong number of lane indices for i8x16.shuffle");
            }
            // shuffle 의 lane 번호 16개를 쓴다.
            for (int index = 0; index < 16; index++) {
                out.u8(parseLane(immediates.get(index)));
            }
        }
    }

    /**
     * Parses a lane index, which the text format restricts to a u8.
     * lane 인덱스를 해석한다. 텍스트 형식에서는 u8 범위다.
     *
     * @param text lane literal / lane 리터럴
     * @return lane 0..255 / lane 0..255
     */
    private static int parseLane(String text) {
        int lane = Numbers.parseIndex(text);
        if (lane < 0 || lane > 0xff) {
            throw new WastParseException("i8 constant out of range: " + text);
        }
        return lane;
    }

    /**
     * Packs v128.const shape and lanes into 16 little-endian bytes.
     * v128.const 형태와 lane 을 16바이트 리틀 엔디언으로 묶는다.
     *
     * @param immediates shape followed by lanes / 형태 뒤에 lane
     * @return 16 bytes / 16바이트
     */
    static byte[] packVector(List<String> immediates) {
        String shape = immediates.get(0);
        if (immediates.size() != lanesOfShape(shape) + 1) {
            throw new WastParseException("wrong number of lane literals for " + shape);
        }
        boolean floatLanes = shape.startsWith("f");
        int width;
        int lanes;
        if ("i8x16".equals(shape)) {
            width = 1;
            lanes = 16;
        } else if ("i16x8".equals(shape)) {
            width = 2;
            lanes = 8;
        } else if ("i32x4".equals(shape) || "f32x4".equals(shape)) {
            width = 4;
            lanes = 4;
        } else if ("i64x2".equals(shape) || "f64x2".equals(shape)) {
            width = 8;
            lanes = 2;
        } else {
            throw new WastParseException("Unknown v128.const shape: " + shape);
        }
        byte[] bytes = new byte[16];
        // lane 마다 상수를 해석해 16바이트에 배치한다.
        for (int lane = 0; lane < lanes; lane++) {
            long value;
            String text = immediates.get(lane + 1);
            if (floatLanes && width == 4) {
                value = Numbers.parseF32Bits(text) & 0xffffffffL;
            } else if (floatLanes) {
                value = Numbers.parseF64Bits(text);
            } else {
                value = width == 8 ? Numbers.parseI64(text) : Numbers.parseI32(text);
                // lane 폭의 부호 있는·없는 범위를 확인한다.
                long minimum = -(1L << (width * 8 - 1));
                long maximum = (1L << (width * 8)) - 1;
                if (width == 8) {
                    minimum = Long.MIN_VALUE;
                    maximum = -1L;
                }
                if (value < minimum || (width < 8 && value > maximum)) {
                    throw new WastParseException("constant out of range: " + text);
                }
            }
            // lane 값을 리틀 엔디언 바이트로 나눠 담는다.
            for (int byteIndex = 0; byteIndex < width; byteIndex++) {
                bytes[lane * width + byteIndex] = (byte) (value >>> (byteIndex * 8));
            }
        }
        return bytes;
    }

    /**
     * Returns the natural alignment exponent of a SIMD memory opcode.
     * SIMD 메모리 opcode 의 자연 정렬 지수를 반환한다.
     *
     * @param sub SIMD sub-opcode / SIMD 하위 번호
     * @return log2 of the access width / 접근 폭의 log2
     */
    private static int simdNaturalAlignment(int sub) {
        if (sub == 0 || sub == 11) {
            return 4;
        }
        if (sub >= 1 && sub <= 6) {
            return 3;
        }
        if (sub == 7 || sub == 84 || sub == 88) {
            return 0;
        }
        if (sub == 8 || sub == 85 || sub == 89) {
            return 1;
        }
        if (sub == 9 || sub == 86 || sub == 90 || sub == 92) {
            return 2;
        }
        return 3;
    }

    /**
     * Returns the opcode of an instruction without immediates.
     * 즉시값이 없는 명령의 opcode 를 반환한다.
     *
     * @param op opcode name / opcode 이름
     * @return opcode or -1 / opcode 또는 -1
     */
    private static int plainOpcode(String op) {
        if ("unreachable".equals(op)) {
            return 0x00;
        }
        if ("nop".equals(op)) {
            return 0x01;
        }
        if ("return".equals(op)) {
            return 0x0f;
        }
        if ("drop".equals(op)) {
            return 0x1a;
        }
        if ("select".equals(op)) {
            return 0x1b;
        }
        if ("ref.is_null".equals(op)) {
            return 0xd1;
        }
        return numericOpcode(op);
    }

    /**
     * Returns the opcode of a numeric instruction.
     * 숫자 명령의 opcode 를 반환한다.
     *
     * @param op opcode name / opcode 이름
     * @return opcode or -1 / opcode 또는 -1
     */
    private static int numericOpcode(String op) {
        String[] i32Compare = { "i32.eqz", "i32.eq", "i32.ne", "i32.lt_s", "i32.lt_u", "i32.gt_s",
            "i32.gt_u", "i32.le_s", "i32.le_u", "i32.ge_s", "i32.ge_u" };
        String[] i64Compare = { "i64.eqz", "i64.eq", "i64.ne", "i64.lt_s", "i64.lt_u", "i64.gt_s",
            "i64.gt_u", "i64.le_s", "i64.le_u", "i64.ge_s", "i64.ge_u" };
        String[] f32Compare = { "f32.eq", "f32.ne", "f32.lt", "f32.gt", "f32.le", "f32.ge" };
        String[] f64Compare = { "f64.eq", "f64.ne", "f64.lt", "f64.gt", "f64.le", "f64.ge" };
        String[] i32Unary = { "i32.clz", "i32.ctz", "i32.popcnt" };
        String[] i32Binary = { "i32.add", "i32.sub", "i32.mul", "i32.div_s", "i32.div_u", "i32.rem_s",
            "i32.rem_u", "i32.and", "i32.or", "i32.xor", "i32.shl", "i32.shr_s", "i32.shr_u",
            "i32.rotl", "i32.rotr" };
        String[] i64Unary = { "i64.clz", "i64.ctz", "i64.popcnt" };
        String[] i64Binary = { "i64.add", "i64.sub", "i64.mul", "i64.div_s", "i64.div_u", "i64.rem_s",
            "i64.rem_u", "i64.and", "i64.or", "i64.xor", "i64.shl", "i64.shr_s", "i64.shr_u",
            "i64.rotl", "i64.rotr" };
        String[] f32Unary = { "f32.abs", "f32.neg", "f32.ceil", "f32.floor", "f32.trunc", "f32.nearest", "f32.sqrt" };
        String[] f32Binary = { "f32.add", "f32.sub", "f32.mul", "f32.div", "f32.min", "f32.max", "f32.copysign" };
        String[] f64Unary = { "f64.abs", "f64.neg", "f64.ceil", "f64.floor", "f64.trunc", "f64.nearest", "f64.sqrt" };
        String[] f64Binary = { "f64.add", "f64.sub", "f64.mul", "f64.div", "f64.min", "f64.max", "f64.copysign" };
        int found = find(i32Compare, op, 0x45);
        if (found >= 0) {
            return found;
        }
        found = find(i64Compare, op, 0x50);
        if (found >= 0) {
            return found;
        }
        found = find(f32Compare, op, 0x5b);
        if (found >= 0) {
            return found;
        }
        found = find(f64Compare, op, 0x61);
        if (found >= 0) {
            return found;
        }
        found = find(i32Unary, op, 0x67);
        if (found >= 0) {
            return found;
        }
        found = find(i32Binary, op, 0x6a);
        if (found >= 0) {
            return found;
        }
        found = find(i64Unary, op, 0x79);
        if (found >= 0) {
            return found;
        }
        found = find(i64Binary, op, 0x7c);
        if (found >= 0) {
            return found;
        }
        found = find(f32Unary, op, 0x8b);
        if (found >= 0) {
            return found;
        }
        found = find(f32Binary, op, 0x92);
        if (found >= 0) {
            return found;
        }
        found = find(f64Unary, op, 0x99);
        if (found >= 0) {
            return found;
        }
        found = find(f64Binary, op, 0xa0);
        if (found >= 0) {
            return found;
        }
        return conversionOpcode(op);
    }

    /**
     * Finds an instruction in a group.
     * 그룹에서 명령을 찾는다.
     *
     * @param names group names / 그룹 이름
     * @param op searched name / 찾는 이름
     * @param first opcode of the first name / 첫 이름의 opcode
     * @return opcode or -1 / opcode 또는 -1
     */
    private static int find(String[] names, String op, int first) {
        // 목록에서 이름이 같은 명령을 찾아 opcode 를 계산한다.
        for (int index = 0; index < names.length; index++) {
            if (names[index].equals(op)) {
                return first + index;
            }
        }
        return -1;
    }

    /**
     * Returns the opcode of a conversion instruction.
     * 변환 명령의 opcode 를 반환한다.
     *
     * @param op opcode name / opcode 이름
     * @return opcode or -1 / opcode 또는 -1
     */
    private static int conversionOpcode(String op) {
        String[] names = { "i32.wrap_i64",
            "i32.trunc_f32_s", "i32.trunc_f32_u", "i32.trunc_f64_s", "i32.trunc_f64_u",
            "i64.extend_i32_s", "i64.extend_i32_u", "i64.trunc_f32_s", "i64.trunc_f32_u",
            "i64.trunc_f64_s", "i64.trunc_f64_u",
            "f32.convert_i32_s", "f32.convert_i32_u", "f32.convert_i64_s", "f32.convert_i64_u", "f32.demote_f64",
            "f64.convert_i32_s", "f64.convert_i32_u", "f64.convert_i64_s", "f64.convert_i64_u", "f64.promote_f32",
            "i32.reinterpret_f32", "i64.reinterpret_f64", "f32.reinterpret_i32", "f64.reinterpret_i64",
            "i32.extend8_s", "i32.extend16_s", "i64.extend8_s", "i64.extend16_s", "i64.extend32_s" };
        return find(names, op, 0xa7);
    }

    /**
     * Returns the opcode of a memory load or store.
     * 메모리 load·store 의 opcode 를 반환한다.
     *
     * @param op opcode name / opcode 이름
     * @return opcode or -1 / opcode 또는 -1
     */
    private static int memoryOpcode(String op) {
        if ("memory.size".equals(op)) {
            return 0x3f;
        }
        if ("memory.grow".equals(op)) {
            return 0x40;
        }
        String[] names = { "i32.load", "i64.load", "f32.load", "f64.load",
            "i32.load8_s", "i32.load8_u", "i32.load16_s", "i32.load16_u",
            "i64.load8_s", "i64.load8_u", "i64.load16_s", "i64.load16_u", "i64.load32_s", "i64.load32_u",
            "i32.store", "i64.store", "f32.store", "f64.store",
            "i32.store8", "i32.store16", "i64.store8", "i64.store16", "i64.store32" };
        return find(names, op, 0x28);
    }

    /**
     * Returns the natural alignment exponent of a memory opcode.
     * 메모리 opcode 의 자연 정렬 지수를 반환한다.
     *
     * @param op opcode name / opcode 이름
     * @return log2 of the access width / 접근 폭의 log2
     */
    private static int naturalAlignment(String op) {
        int opcode = memoryOpcode(op);
        if (opcode == 0x29 || opcode == 0x2b || opcode == 0x37 || opcode == 0x39) {
            return 3;
        }
        if (opcode == 0x28 || opcode == 0x2a || opcode == 0x36 || opcode == 0x38
                || opcode == 0x34 || opcode == 0x35 || opcode == 0x3e) {
            return 2;
        }
        if (opcode == 0x2e || opcode == 0x2f || opcode == 0x32 || opcode == 0x33
                || opcode == 0x3b || opcode == 0x3d) {
            return 1;
        }
        return 0;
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
        // 가져오기가 아닌 항목만 골라 담는다.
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
            // 숫자 인덱스는 범위를 검사하지 않고 내보내 검증 단계가 거부하게 한다.
            int index = typeNames.resolve(use.typeRef);
            if ((!use.params.isEmpty() || !use.results.isEmpty()) && index >= 0 && index < types.size()
                    && !types.get(index).equals(inline)) {
                throw new WastParseException("Inline function type does not match type " + use.typeRef);
            }
            return index;
        }
        // 인라인 시그니처와 같은 기존 타입을 찾는다.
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
        // 연속한 같은 타입의 지역 변수를 묶어 센다.
        for (int index = 0; index < locals.size(); index++) {
            int code = locals.get(index).type;
            if (!groups.isEmpty() && groups.get(groups.size() - 1)[1] == code) {
                groups.get(groups.size() - 1)[0]++;
            } else {
                groups.add(new int[] { 1, code });
            }
        }
        body.u32(groups.size());
        // 지역 변수 묶음의 개수와 타입을 쓴다.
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
        private long[] memoryLimits;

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

        /** Inline element expressions. / 인라인 요소 식. */
        private final List<List<Instr>> inlineElemExpressions = new ArrayList<List<Instr>>();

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
        private long[] limits;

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

        /** 0 active, 1 passive, 2 declarative. / 0 은 활성, 1 은 수동, 2 는 선언 방식. */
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

        /** 0 active, 1 passive. / 0 은 활성, 1 은 수동 방식. */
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
        private final long minimum;

        /** Maximum size or -1. / 최댓값 또는 -1. */
        private final long maximum;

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

        /** Whether the global is mutable. / 전역의 가변 여부. */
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
            // 매개변수에서 타입 코드만 뽑아 담는다.
            for (int index = 0; index < params.size(); index++) {
                this.params.add(Integer.valueOf(params.get(index).type));
            }
            this.results = new ArrayList<Integer>(results);
        }

        /**
         * Creates a signature from raw type codes.
         * 타입 코드로 시그니처를 만든다.
         *
         * @param params parameter codes / 매개변수 코드
         * @param results result codes / 결과 코드
         * @return signature / 시그니처
         */
        static FunctionSignature fromCodes(List<Integer> params, List<Integer> results) {
            FunctionSignature signature = new FunctionSignature(new ArrayList<Param>(), results);
            signature.params.addAll(params);
            return signature;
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

        /** Parameter count of the resolved type. / 확정한 타입의 매개변수 수. */
        private int paramCount;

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
        long[] tableType() {
            if (importEntry != null) {
                return new long[] { importEntry.tableType.minimum, importEntry.tableType.maximum };
            }
            TableField table = (TableField) definitionField;
            if (table.tableType != null) {
                return new long[] { table.tableType.minimum, table.tableType.maximum };
            }
            int inlineCount = table.inlineElem.size() + table.inlineElemExpressions.size();
            return new long[] { inlineCount, inlineCount };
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
        long[] memoryLimits() {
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

    /** Encoding state of one function: module names, type list, locals and labels. / 함수 하나의 인코딩 상태: 모듈 이름, 타입 목록, 지역 변수, 레이블. */
    private static final class EncodingContext {
        /** Module index spaces. / 모듈 인덱스 공간. */
        private final ModuleNames names;

        /** Function-local name space. / 함수 지역 이름 공간. */
        private final NameSpace locals;

        /** Active labels from outermost to innermost; null for unnamed. / 바깥부터의 활성 레이블, 이름 없으면 null. */
        private final List<String> labels = new ArrayList<String>();

        /**
         * Creates a context.
         * 문맥을 만든다.
         *
         * @param names module names / 모듈 이름
         * @param locals local names / 지역 변수 이름
         */
        EncodingContext(ModuleNames names, NameSpace locals) {
            this.names = names;
            this.locals = locals;
        }
    }

    /** Resolved index spaces of a module. / 모듈의 해석된 인덱스 공간. */
    private static final class ModuleNames {
        /** Type names. / 타입 이름. */
        private final NameSpace typeNames;

        /** Function names. / 함수 이름. */
        private final NameSpace functions;

        /** Table names. / 테이블 이름. */
        private final NameSpace tables;

        /** Memory names. / 메모리 이름. */
        private final NameSpace memories;

        /** Global names. / 전역 이름. */
        private final NameSpace globals;

        /** Element segment names. / 요소 세그먼트 이름. */
        private final NameSpace elements;

        /** Data segment names. / 데이터 세그먼트 이름. */
        private final NameSpace datas;

        /** Mutable function type list shared with the encoder. / 인코더와 공유하는 가변 함수 타입 목록. */
        private final List<FunctionSignature> types;

        /**
         * Creates the holder.
         * 보관자를 만든다.
         *
         * @param typeNames type names / 타입 이름
         * @param functions function names / 함수 이름
         * @param tables table names / 테이블 이름
         * @param memories memory names / 메모리 이름
         * @param globals global names / 전역 이름
         * @param elementNames element segment names / 요소 세그먼트 이름
         * @param dataNames data segment names / 데이터 세그먼트 이름
         * @param typeList mutable function type list / 가변 함수 타입 목록
         */
        ModuleNames(NameSpace typeNames, NameSpace functions, NameSpace tables, NameSpace memories,
                NameSpace globals, NameSpace elementNames, NameSpace dataNames, List<FunctionSignature> typeList) {
            this.typeNames = typeNames;
            this.functions = functions;
            this.tables = tables;
            this.memories = memories;
            this.globals = globals;
            this.elements = elementNames;
            this.datas = dataNames;
            this.types = typeList;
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
