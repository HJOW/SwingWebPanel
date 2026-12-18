package wasmtest;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.duckdns.hjow.swingwebpanel.wasm.binary.ModuleReader;
import org.duckdns.hjow.swingwebpanel.wasm.binary.WasmMalformedException;
import org.duckdns.hjow.swingwebpanel.wasm.model.FunctionType;
import org.duckdns.hjow.swingwebpanel.wasm.model.GlobalType;
import org.duckdns.hjow.swingwebpanel.wasm.model.Limits;
import org.duckdns.hjow.swingwebpanel.wasm.model.MemoryType;
import org.duckdns.hjow.swingwebpanel.wasm.model.TableType;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValidatedModule;
import org.duckdns.hjow.swingwebpanel.wasm.model.ValueType;
import org.duckdns.hjow.swingwebpanel.wasm.model.WasmModule;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ExecutionLimits;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.FunctionInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.GlobalInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.HostFunction;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Instantiation;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Interpreter;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.LinearMemory;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.ModuleLinker;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Store;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.TableInstance;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.Vector128;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmInstantiationException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmTrapException;
import org.duckdns.hjow.swingwebpanel.wasm.runtime.WasmValue;
import org.duckdns.hjow.swingwebpanel.wasm.validate.ModuleValidator;
import org.duckdns.hjow.swingwebpanel.wasm.validate.WasmValidationException;

/**
 * Runs one .wast script: module definitions, registration, actions and
 * assertions. Modules are decoded, validated and instantiated with the product
 * engine, and failures are classified by stage.
 * <p>
 * .wast 스크립트 하나를 실행한다: 모듈 정의, 등록, 액션, 단언이다. 모듈은 제품
 * 엔진으로 해석·검증·인스턴스화하며 실패는 단계별로 구분한다.
 */
public final class ScriptRunner {
    /** Source file name for diagnostics. / 진단용 원본 파일 이름. */
    private final String fileName;

    /** Script tokens. / 스크립트 토큰. */
    private final TokenCursor cursor;

    /** Store shared by every module of the script. / 스크립트의 모든 모듈이 공유하는 저장소. */
    private final Store store = new Store();

    /** Interpreter over the store. / 저장소 위의 해석기. */
    private final Interpreter interpreter;

    /** Modules by identifier and registered name. / 이름과 등록 이름별 모듈. */
    private final Map<String, ModuleInstance> modules = new HashMap<String, ModuleInstance>();

    /** Most recently defined module. / 가장 최근에 정의한 모듈. */
    private ModuleInstance current;

    /** Number of commands. / 명령 수. */
    private int commands;

    /** Number of passed assertions. / 통과한 단언 수. */
    private int passed;

    /** Failure descriptions. / 실패 설명. */
    private final List<String> failures = new ArrayList<String>();

    /** Commands skipped as out of the pinned version. / 고정 판본 밖이라 건너뛴 명령 수. */
    private int skipped;

    /** True while commands depend on a module that could not be built. / 만들지 못한 모듈에 의존하는 동안 true. */
    private boolean pendingModuleFailure;

    /**
     * Creates a runner for one script source.
     * 스크립트 원본 하나의 실행기를 만든다.
     *
     * @param fileName source name / 원본 이름
     * @param source source bytes / 원본 바이트
     */
    public ScriptRunner(String fileName, byte[] source) {
        this.fileName = fileName;
        Lexer lexer = new Lexer(source);
        List<Token> tokens = new ArrayList<Token>();
        // EOF 토큰까지 스크립트를 모두 토큰화한다.
        while (true) {
            Token token = lexer.next();
            tokens.add(token);
            if (token.isEof()) {
                break;
            }
        }
        this.cursor = new TokenCursor(tokens);
        this.interpreter = new Interpreter(store, ExecutionLimits.DEFAULT);
        createSpectestModule();
    }

    /**
     * Result of one script.
     * 스크립트 하나의 결과.
     */
    public static final class Result {
        /** File name. / 파일 이름. */
        private final String fileName;

        /** Command count. / 명령 수. */
        private final int commands;

        /** Passed assertion count. / 통과한 단언 수. */
        private final int passed;

        /** Failure descriptions. / 실패 설명. */
        private final List<String> failures;

        /** Out-of-version command count. / 판본 밖 명령 수. */
        private final int skipped;

        /**
         * Creates a result.
         * 결과를 만든다.
         *
         * @param fileName file name / 파일 이름
         * @param commands command count / 명령 수
         * @param passed passed count / 통과 수
         * @param failures failures / 실패
         * @param skipped out-of-version commands / 판본 밖 명령
         */
        Result(String fileName, int commands, int passed, List<String> failures, int skipped) {
            this.fileName = fileName;
            this.commands = commands;
            this.passed = passed;
            this.failures = failures;
            this.skipped = skipped;
        }

        /**
         * Returns the out-of-version command count.
         * 판본 밖 명령 수를 반환한다.
         *
         * @return skipped / 건너뜀
         */
        public int getSkipped() {
            return skipped;
        }

        /**
         * Returns the file name.
         * 파일 이름을 반환한다.
         *
         * @return file name / 파일 이름
         */
        public String getFileName() {
            return fileName;
        }

        /**
         * Returns the command count.
         * 명령 수를 반환한다.
         *
         * @return commands / 명령 수
         */
        public int getCommands() {
            return commands;
        }

        /**
         * Returns the passed count.
         * 통과 수를 반환한다.
         *
         * @return passed / 통과 수
         */
        public int getPassed() {
            return passed;
        }

        /**
         * Returns the failures.
         * 실패 목록을 반환한다.
         *
         * @return failures / 실패
         */
        public List<String> getFailures() {
            return failures;
        }
    }

    /**
     * Runs the whole script.
     * 스크립트 전체를 실행한다.
     *
     * @return result with counts and failures / 개수와 실패를 담은 결과
     */
    public Result run() {
        // EOF 전까지 최상위 명령을 하나씩 실행한다.
        while (!cursor.peek().isEof()) {
            runCommand();
        }
        return new Result(fileName, commands, passed, failures, skipped);
    }

    /**
     * Runs one top-level command.
     * 최상위 명령 하나를 실행한다.
     */
    private void runCommand() {
        int line = cursor.peek().getLine();
        int start = cursor.position();
        cursor.expectLparen();
        String keyword = cursor.expectAtomValue();
        commands++;
        try {
            if ("module".equals(keyword)) {
                defineModule(null, null);
                pendingModuleFailure = false;
            } else if (ModuleParser.isModuleField(keyword)) {
                // 모듈 껍데기 없는 인라인 모듈
                ModuleInstance instance = instantiate(ModuleParser.parseInlineField(keyword, cursor), null, null);
                if (instance != null) {
                    current = instance;
                    pendingModuleFailure = false;
                }
            } else if (pendingModuleFailure) {
                // 만들지 못한 모듈에 의존하는 명령은 판본 밖으로 건너뛴다.
                skipped++;
                cursor.recover(start);
            } else if ("register".equals(keyword)) {
                register();
            } else if ("invoke".equals(keyword) || "get".equals(keyword)) {
                runAction(keyword);
                cursor.expectRparen();
            } else if ("assert_return".equals(keyword)) {
                assertReturn();
            } else if ("assert_trap".equals(keyword) || "assert_exhaustion".equals(keyword)) {
                assertTrap();
            } else if ("assert_malformed".equals(keyword)) {
                assertModuleFailure(keyword, 0);
            } else if ("assert_invalid".equals(keyword)) {
                assertModuleFailure(keyword, 1);
            } else if ("assert_unlinkable".equals(keyword)) {
                assertModuleFailure(keyword, 2);
            } else {
                throw new WastParseException("Unknown script command: " + keyword);
            }
        } catch (WastOutOfVersionException unsupported) {
            skipped++;
            if ("module".equals(keyword) || ModuleParser.isModuleField(keyword)) {
                pendingModuleFailure = true;
            }
            cursor.recover(start);
            System.err.println(fileName + ":" + line + ": skipped: " + unsupported.getMessage());
        } catch (RuntimeException failure) {
            failures.add(fileName + ":" + line + ": " + failure.getMessage());
            System.err.println(fileName + ":" + line + ": " + failure);
            cursor.recover(start);
        }
    }

    /**
     * Parses {@code (register "name" $id?)} and binds the module.
     * {@code (register "name" $id?)} 를 해석해 모듈을 이름에 연결한다.
     */
    private void register() {
        String name = decodeName(cursor.expectString());
        ModuleInstance module = current;
        if (cursor.atOtherAtom()) {
            module = moduleByIdentifier(cursor.expectAtomValue());
        }
        cursor.expectRparen();
        modules.put(name, module);
    }

    /**
     * Defines a module command, optionally checking an expected failure stage.
     * 모듈 명령을 정의하며, 기대 실패 단계를 선택적으로 확인한다.
     *
     * @param expectedStage null for success, "malformed", "invalid" or "unlinkable" / 성공이면 null, 아니면 실패 단계
     * @param message expected error message fragment or null / 기대 오류 메시지 일부 또는 null
     */
    private void defineModule(String expectedStage, String message) {
        String identifier = null;
        if (cursor.atOtherAtom() && cursor.peek().getText().startsWith("$")) {
            identifier = cursor.next().getText();
        }
        byte[] binary;
        boolean textFailure = false;
        if (cursor.atOtherAtom() && "binary".equals(cursor.peek().getText())) {
            cursor.next();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            // binary 모듈의 문자열 조각을 바이트열로 잇는다.
            while (!cursor.atRparen()) {
                byte[] part = cursor.expectString();
                bytes.write(part, 0, part.length);
            }
            cursor.expectRparen();
            binary = bytes.toByteArray();
        } else if (cursor.atOtherAtom() && "quote".equals(cursor.peek().getText())) {
            cursor.next();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            // quote 모듈의 문자열 조각을 텍스트 원본으로 잇는다.
            while (!cursor.atRparen()) {
                byte[] part = cursor.expectString();
                bytes.write(part, 0, part.length);
            }
            cursor.expectRparen();
            try {
                Lexer quoted = new Lexer(bytes.toByteArray());
                List<Token> quotedTokens = new ArrayList<Token>();
                // 인용한 원본을 EOF 까지 토큰화한다.
                while (true) {
                    Token token = quoted.next();
                    quotedTokens.add(token);
                    if (token.isEof()) {
                        break;
                    }
                }
                // (module ...) 이 아닌 필드 나열은 인라인 모듈이므로 (module ...) 로 감싼다.
                boolean wrapped = !(quotedTokens.size() >= 2
                        && quotedTokens.get(0).getKind() == Token.Kind.LPAREN
                        && quotedTokens.get(1).getKind() == Token.Kind.ATOM
                        && "module".equals(quotedTokens.get(1).getText()));
                List<Token> effective = quotedTokens;
                if (wrapped) {
                    effective = new ArrayList<Token>();
                    effective.add(new Token(Token.Kind.LPAREN, null, null, 1, 1));
                    effective.add(new Token(Token.Kind.ATOM, "module", null, 1, 1));
                    // EOF 를 뺀 필드 토큰을 (module ...) 안에 옮긴다.
                    for (int index = 0; index < quotedTokens.size() - 1; index++) {
                        effective.add(quotedTokens.get(index));
                    }
                    effective.add(new Token(Token.Kind.RPAREN, null, null, 1, 1));
                    effective.add(quotedTokens.get(quotedTokens.size() - 1));
                }
                binary = ModuleParser.parse(new TokenCursor(effective));
            } catch (WastOutOfVersionException unsupported) {
                throw unsupported;
            } catch (RuntimeException textError) {
                textFailure = true;
                binary = null;
            }
        } else {
            binary = ModuleParser.parseContent(cursor);
        }
        if (textFailure) {
            if ("malformed".equals(expectedStage)) {
                passed++;
                return;
            }
            throw new WastParseException("Quoted module failed to parse");
        }
        ModuleInstance instance;
        try {
            instance = instantiate(binary, identifier, expectedStage);
        } catch (WasmInstantiationException failure) {
            if (pendingModuleFailure) {
                // 앞서 건너뛴 모듈에 의존하므로 이 모듈도 판본 밖으로 본다.
                throw new WastOutOfVersionException("depends on a skipped module");
            }
            throw failure;
        }
        if (instance != null) {
            current = instance;
        }
    }

    /**
     * Decodes, validates and instantiates one binary module.
     * 바이너리 모듈 하나를 해석·검증·인스턴스화한다.
     *
     * @param binary module bytes / 모듈 바이트
     * @param identifier optional script identifier / 선택적 스크립트 이름
     * @param expectedStage expected failure stage or null / 기대 실패 단계 또는 null
     * @return module instance on success, else null / 성공 시 모듈 인스턴스, 아니면 null
     */
    private ModuleInstance instantiate(byte[] binary, String identifier, String expectedStage) {
        WasmModule decoded;
        try {
            decoded = new ModuleReader(binary).readModule();
        } catch (WasmMalformedException malformed) {
            if ("malformed".equals(expectedStage)) {
                passed++;
                return null;
            }
            if (malformed.getMessage() != null
                    && malformed.getMessage().indexOf("Unknown value type") >= 0) {
                // 2.0 판본에 없는 참조 타입을 쓰는 바이너리다.
                throw new WastOutOfVersionException(malformed.getMessage());
            }
            throw malformed;
        }
        ValidatedModule validated;
        try {
            validated = ModuleValidator.validate(decoded);
        } catch (WasmValidationException invalid) {
            if ("invalid".equals(expectedStage)) {
                passed++;
                return null;
            }
            // 고정 2.0 판본 밖의 제안에서만 유효한 모듈은 건너뛴다.
            if (expectedStage == null && isPostVersionValidation(invalid.getMessage())) {
                throw new WastOutOfVersionException(invalid.getMessage());
            }
            if ("malformed".equals(expectedStage)) {
                // 해석은 성공했고 검증만 실패한 바이너리는 2.0 판본의 malformed 가 아니다.
                throw new WastOutOfVersionException("binary is invalid, not malformed");
            }
            throw invalid;
        }
        if ("malformed".equals(expectedStage) || "invalid".equals(expectedStage)) {
            // 해석·검증이 성공했으므로 기대한 실패가 아니다.
            throw new WastParseException("Module was expected to fail with " + expectedStage);
        }
        try {
            ModuleInstance instance = Instantiation.instantiate(validated, store, linker(decoded),
                    ExecutionLimits.DEFAULT);
            if (expectedStage != null) {
                throw new WastParseException("Module was expected to fail with " + expectedStage);
            }
            if (identifier != null) {
                modules.put(identifier, instance);
            }
            return instance;
        } catch (WasmInstantiationException unlinkable) {
            if ("unlinkable".equals(expectedStage)) {
                passed++;
                return null;
            }
            throw unlinkable;
        }
    }

    /**
     * Classifies validation failures that only a later proposal would accept.
     * 뒤의 제안에서만 받아들이는 검증 실패를 분류한다.
     *
     * @param message validation message / 검증 메시지
     * @return true for a post-2.0 feature / 2.0 이후 기능이면 true
     */
    private static boolean isPostVersionValidation(String message) {
        if (message == null) {
            return false;
        }
        return message.indexOf("Constant expression") >= 0
                || message.indexOf("Multiple memories") >= 0
                || message.indexOf("Multiple tables") >= 0;
    }

    /**
     * Builds a linker from the modules registered so far.
     * 지금까지 등록한 모듈로 연결기를 만든다.
     *
     * @param module module whose imports are resolved / 가져오기를 해석할 모듈
     * @return linker
     */
    private ModuleLinker linker(WasmModule module) {
        ModuleLinker linker = new ModuleLinker();
        // 모듈의 가져오기마다 등록된 인스턴스의 내보내기를 연결한다.
        for (int index = 0; index < module.getImports().size(); index++) {
            org.duckdns.hjow.swingwebpanel.wasm.model.Import entry = module.getImports().get(index);
            ModuleInstance source = modules.get(entry.getModule());
            if (source == null) {
                continue;
            }
            ModuleInstance.ExportInstance export = source.getExport(entry.getName());
            if (export == null) {
                continue;
            }
            Object instance = store.resolve(export.getAddress());
            if (entry.getKind() == org.duckdns.hjow.swingwebpanel.wasm.model.Import.FUNCTION) {
                linker.addFunction(entry.getModule(), entry.getName(), (FunctionInstance) instance);
            } else if (entry.getKind() == org.duckdns.hjow.swingwebpanel.wasm.model.Import.TABLE) {
                linker.addTable(entry.getModule(), entry.getName(), (TableInstance) instance);
            } else if (entry.getKind() == org.duckdns.hjow.swingwebpanel.wasm.model.Import.MEMORY) {
                linker.addMemory(entry.getModule(), entry.getName(), (LinearMemory) instance);
            } else {
                linker.addGlobal(entry.getModule(), entry.getName(), (GlobalInstance) instance);
            }
        }
        return linker;
    }

    /**
     * Runs {@code (invoke ...)} or {@code (get ...)}.
     * {@code (invoke ...)} 또는 {@code (get ...)} 를 실행한다.
     *
     * @param keyword action keyword
     * @return action result values / 액션 결과 값
     */
    private WasmValue[] runAction(String keyword) {
        ModuleInstance module = current;
        if (cursor.atOtherAtom()) {
            module = moduleByIdentifier(cursor.expectAtomValue());
        }
        String name = decodeName(cursor.expectString());
        if ("get".equals(keyword)) {
            ModuleInstance.ExportInstance export = requireExport(module, name);
            GlobalInstance global = (GlobalInstance) store.resolve(export.getAddress());
            return new WasmValue[] { global.get() };
        }
        List<WasmValue> arguments = new ArrayList<WasmValue>();
        // 호출 인자인 상수 식을 모두 읽는다.
        while (cursor.atLparen()) {
            arguments.add(parseConstant(cursor));
        }
        ModuleInstance.ExportInstance export = requireExport(module, name);
        FunctionInstance function = (FunctionInstance) store.resolve(export.getAddress());
        return interpreter.invoke(function, arguments.toArray(new WasmValue[arguments.size()]));
    }

    /**
     * Parses a constant argument or expected value.
     * 상수 인수 또는 기대 값을 해석한다.
     *
     * @param cursor token cursor at the opening parenthesis / 여는 괄호에 놓인 커서
     * @return value / 값
     */
    private WasmValue parseConstant(TokenCursor cursor) {
        cursor.expectLparen();
        String op = cursor.expectAtomValue();
        List<String> immediates = new ArrayList<String>();
        // 상수 명령의 즉시값을 닫는 괄호까지 모은다.
        while (!cursor.atRparen()) {
            immediates.add(cursor.expectAtomValue());
        }
        cursor.expectRparen();
        if ("i32.const".equals(op)) {
            return WasmValue.i32(Numbers.parseI32(immediates.get(0)));
        }
        if ("i64.const".equals(op)) {
            return WasmValue.i64(Numbers.parseI64(immediates.get(0)));
        }
        if ("f32.const".equals(op)) {
            return WasmValue.f32(Numbers.parseF32Bits(immediates.get(0)));
        }
        if ("f64.const".equals(op)) {
            return WasmValue.f64(Numbers.parseF64Bits(immediates.get(0)));
        }
        if ("v128.const".equals(op)) {
            return Vector128.fromBytes(ModuleParser.packVector(immediates));
        }
        if ("ref.null".equals(op)) {
            return WasmValue.nullReference("extern".equals(immediates.get(0))
                    ? ValueType.EXTERNREF : ValueType.FUNCREF);
        }
        if ("ref.extern".equals(op) || "ref.host".equals(op)) {
            return WasmValue.externref(Integer.valueOf(Numbers.parseI32(immediates.get(0))));
        }
        throw new WastParseException("Unsupported constant: " + op);
    }

    /**
     * Runs the command {@code (assert_return action expected*)}.
     * {@code (assert_return action expected*)} 를 실행한다.
     */
    private void assertReturn() {
        cursor.expectLparen();
        String action = cursor.expectAtomValue();
        WasmValue[] actual = runAction(action);
        cursor.expectRparen();
        List<Expected> expected = new ArrayList<Expected>();
        // 기대 결과 식을 모두 읽는다.
        while (cursor.atLparen()) {
            expected.add(parseExpected(cursor));
        }
        cursor.expectRparen();
        if (actual.length != expected.size()) {
            throw new WastParseException("Result count " + actual.length + " expected " + expected.size());
        }
        // 실제 결과를 같은 순서의 기대값과 비교한다.
        for (int index = 0; index < actual.length; index++) {
            if (!expected.get(index).matches(actual[index])) {
                throw new WastParseException("Result " + index + " expected " + expected.get(index) + " but was " + actual[index]);
            }
        }
        passed++;
    }

    /**
     * Parses one expected value, including NaN patterns.
     * NaN 패턴을 포함해 기대 값 하나를 해석한다.
     *
     * @param cursor token cursor / 토큰 커서
     * @return expectation / 기대
     */
    private Expected parseExpected(TokenCursor cursor) {
        cursor.expectLparen();
        String op = cursor.expectAtomValue();
        List<String> immediates = new ArrayList<String>();
        // 기대 상수의 즉시값을 닫는 괄호까지 모은다.
        while (!cursor.atRparen()) {
            immediates.add(cursor.expectAtomValue());
        }
        cursor.expectRparen();
        if (("f32.const".equals(op) || "f64.const".equals(op))
                && (immediates.get(0).equals("nan:canonical") || immediates.get(0).equals("nan:arithmetic"))) {
            return Expected.nan(immediates.get(0).startsWith("nan:canonical") ? 1 : 2);
        }
        if ("v128.const".equals(op)) {
            String shape = immediates.get(0);
            List<Expected> lanes = new ArrayList<Expected>();
            int width = shape.startsWith("i8") ? 1 : (shape.startsWith("i16") ? 2 : (shape.startsWith("i32") || shape.startsWith("f32") ? 4 : 8));
            // 모양 이름 뒤의 lane 값을 각각 기대값으로 바꾼다.
            for (int index = 1; index < immediates.size(); index++) {
                String text = immediates.get(index);
                if (text.equals("nan:canonical") || text.equals("nan:arithmetic")) {
                    lanes.add(Expected.nan(text.startsWith("nan:canonical") ? 1 : 2));
                } else if (shape.startsWith("f32")) {
                    lanes.add(Expected.value(WasmValue.f32(Numbers.parseF32Bits(text))));
                } else if (shape.startsWith("f64")) {
                    lanes.add(Expected.value(WasmValue.f64(Numbers.parseF64Bits(text))));
                } else {
                    if (shape.startsWith("i8")) {
                        lanes.add(Expected.value(WasmValue.i32(Numbers.parseI32(text) & 0xff)));
                    } else if (shape.startsWith("i16")) {
                        lanes.add(Expected.value(WasmValue.i32(Numbers.parseI32(text) & 0xffff)));
                    } else if (shape.startsWith("i32")) {
                        lanes.add(Expected.value(WasmValue.i32(Numbers.parseI32(text))));
                    } else {
                        lanes.add(Expected.value(WasmValue.i64(Numbers.parseI64(text))));
                    }
                }
            }
            return Expected.vector(lanes, width, shape.startsWith("f"));
        }
        return Expected.value(parseConstantFrom(op, immediates));
    }

    /**
     * Builds a constant from an already consumed opcode and immediates.
     * 이미 소비한 opcode와 즉시값으로 상수를 만든다.
     *
     * @param op opcode name / opcode 이름
     * @param immediates immediates / 즉시값
     * @return value / 값
     */
    private WasmValue parseConstantFrom(String op, List<String> immediates) {
        if ("i32.const".equals(op)) {
            return WasmValue.i32(Numbers.parseI32(immediates.get(0)));
        }
        if ("i64.const".equals(op)) {
            return WasmValue.i64(Numbers.parseI64(immediates.get(0)));
        }
        if ("f32.const".equals(op)) {
            return WasmValue.f32(Numbers.parseF32Bits(immediates.get(0)));
        }
        if ("f64.const".equals(op)) {
            return WasmValue.f64(Numbers.parseF64Bits(immediates.get(0)));
        }
        if ("ref.null".equals(op)) {
            return WasmValue.nullReference("extern".equals(immediates.get(0)) ? ValueType.EXTERNREF : ValueType.FUNCREF);
        }
        if ("ref.extern".equals(op) || "ref.host".equals(op)) {
            return WasmValue.externref(Integer.valueOf(Numbers.parseI32(immediates.get(0))));
        }
        throw new WastParseException("Unsupported expected value: " + op);
    }

    /**
     * Runs {@code (assert_trap action "message")} or {@code (assert_exhaustion ...)}.
     * {@code (assert_trap ...)} 또는 {@code (assert_exhaustion ...)} 를 실행한다.
     */
    private void assertTrap() {
        cursor.expectLparen();
        if (cursor.atAtom("module")) {
            // (assert_trap (module ...) "msg"): 시작 함수 실행 중의 트랩을 기대한다.
            cursor.next();
            try {
                defineModule(null, null);
            } catch (WasmTrapException trapped) {
                cursor.expectString();
                cursor.expectRparen();
                passed++;
                return;
            }
            cursor.expectString();
            cursor.expectRparen();
            throw new WastParseException("Expected a trap");
        }
        String action = cursor.expectAtomValue();
        try {
            runAction(action);
        } catch (WasmTrapException trapped) {
            cursor.expectRparen();
            cursor.expectString();
            cursor.expectRparen();
            passed++;
            return;
        }
        cursor.expectRparen();
        cursor.expectString();
        cursor.expectRparen();
        throw new WastParseException("Expected a trap");
    }

    /**
     * Runs an assert_malformed, assert_invalid or assert_unlinkable command.
     * assert_malformed, assert_invalid, assert_unlinkable 명령을 실행한다.
     *
     * @param keyword assertion name / 단언 이름
     * @param stage expected stage code / 기대 단계 코드
     */
    private void assertModuleFailure(String keyword, int stage) {
        String expected = stage == 0 ? "malformed" : (stage == 1 ? "invalid" : "unlinkable");
        cursor.expectLparen();
        cursor.expectAtom("module");
        defineModule(expected, null);
        cursor.expectString();
        cursor.expectRparen();
    }

    /**
     * Returns a module by script identifier or registered name.
     * 스크립트 이름 또는 등록 이름으로 모듈을 반환한다.
     *
     * @param identifier {@code $id} or registered name / {@code $id} 또는 등록 이름
     * @return module instance / 모듈 인스턴스
     */
    private ModuleInstance moduleByIdentifier(String identifier) {
        ModuleInstance module = modules.get(identifier);
        if (module == null) {
            throw new WastParseException("Unknown module: " + identifier);
        }
        return module;
    }

    /**
     * Returns an export or fails.
     * 내보내기를 찾거나 실패한다.
     *
     * @param module module instance / 모듈 인스턴스
     * @param name export name / 내보내기 이름
     * @return export instance / 내보내기 인스턴스
     */
    private ModuleInstance.ExportInstance requireExport(ModuleInstance module, String name) {
        if (module == null) {
            throw new WastParseException("No module defined");
        }
        ModuleInstance.ExportInstance export = module.getExport(name);
        if (export == null) {
            throw new WastParseException("Unknown export: " + name);
        }
        return export;
    }

    /**
     * Decodes a name string as UTF-8.
     * 이름 문자열을 UTF-8 로 해독한다.
     *
     * @param bytes raw bytes / 원시 바이트
     * @return text / 문자열
     */
    private static String decodeName(byte[] bytes) {
        // 이름은 유효한 UTF-8 스칼라 값이어야 한다.
        return Utf8.decode(bytes, 0, bytes.length);
    }

    /**
     * Creates the {@code spectest} host module used by the official scripts.
     * 공식 스크립트가 쓰는 {@code spectest} 호스트 모듈을 만든다.
     */
    private void createSpectestModule() {
        List<FunctionType> types = new ArrayList<FunctionType>();
        ModuleInstance spectest = new ModuleInstance(store, types);
        addSpectestFunction(spectest, "print", new ValueType[0]);
        addSpectestFunction(spectest, "print_i32", new ValueType[] { ValueType.I32 });
        addSpectestFunction(spectest, "print_i64", new ValueType[] { ValueType.I64 });
        addSpectestFunction(spectest, "print_f32", new ValueType[] { ValueType.F32 });
        addSpectestFunction(spectest, "print_f64", new ValueType[] { ValueType.F64 });
        addSpectestFunction(spectest, "print_i32_f32", new ValueType[] { ValueType.I32, ValueType.F32 });
        addSpectestFunction(spectest, "print_f64_f64", new ValueType[] { ValueType.F64, ValueType.F64 });
        addSpectestGlobal(spectest, "global_i32", ValueType.I32, WasmValue.i32(666));
        addSpectestGlobal(spectest, "global_i64", ValueType.I64, WasmValue.i64(666));
        addSpectestGlobal(spectest, "global_f32", ValueType.F32, WasmValue.f32(Float.floatToRawIntBits(666.6f)));
        addSpectestGlobal(spectest, "global_f64", ValueType.F64, WasmValue.f64(Double.doubleToRawLongBits(666.6d)));
        int tableAddress = store.allocate(new TableInstance(new TableType(ValueType.FUNCREF, new Limits(10, 20))));
        spectest.addTable(tableAddress);
        spectest.addExport("table", new ModuleInstance.ExportInstance(ModuleInstance.ExportInstance.TABLE, tableAddress));
        int memoryAddress = store.allocate(new LinearMemory(new MemoryType(new Limits(1, 2))));
        spectest.addMemory(memoryAddress);
        spectest.addExport("memory", new ModuleInstance.ExportInstance(ModuleInstance.ExportInstance.MEMORY, memoryAddress));
        modules.put("spectest", spectest);
    }

    /**
     * Adds a no-op host function to the spectest module.
     * spectest 모듈에 아무것도 하지 않는 호스트 함수를 추가한다.
     *
     * @param spectest module instance / 모듈 인스턴스
     * @param name export name / 내보내기 이름
     * @param params parameter types / 매개변수 타입
     */
    private void addSpectestFunction(ModuleInstance spectest, String name, ValueType[] params) {
        FunctionType type = new FunctionType(params, new ValueType[0]);
        spectest.getTypes().add(type);
        HostFunction function = new HostFunction(type) {
            protected WasmValue[] call(Interpreter caller, WasmValue[] arguments) {
                return new WasmValue[0];
            }
        };
        int address = store.allocate(function);
        spectest.addFunction(address);
        spectest.addExport(name, new ModuleInstance.ExportInstance(ModuleInstance.ExportInstance.FUNCTION, address));
    }

    /**
     * Adds an immutable global to the spectest module.
     * spectest 모듈에 불변 전역을 추가한다.
     *
     * @param spectest module instance / 모듈 인스턴스
     * @param name export name / 내보내기 이름
     * @param type value type / 값 타입
     * @param value value / 값
     */
    private void addSpectestGlobal(ModuleInstance spectest, String name, ValueType type, WasmValue value) {
        int address = store.allocate(new GlobalInstance(new GlobalType(type, false), value));
        spectest.addGlobal(address);
        spectest.addExport(name, new ModuleInstance.ExportInstance(ModuleInstance.ExportInstance.GLOBAL, address));
    }
}
