package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import org.duckdns.hjow.swingwebpanel.dom.html.FileEntry;
import org.duckdns.hjow.swingwebpanel.js.IteratorHelper;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.typed.TypedArrays;
import org.duckdns.hjow.swingwebpanel.js.host.structured.StructuredCloneException;
import org.duckdns.hjow.swingwebpanel.net.RequestBody;

/**
 * Installs <code>Blob</code> and <code>File</code> (File API): an immutable block of bytes with a MIME type. A blob is created from a list of
 * parts (strings, other blobs, <code>ArrayBuffer</code>s, typed arrays, <code>DataView</code>s), can be sliced, and is read as text, as an
 * <code>ArrayBuffer</code> or as a <code>Uint8Array</code> through promises. Files selected by the user reference a disk snapshot,
 * including through slices. A <code>File</code> adds a name and a
 * modification time; the Java side never lets a page create a <code>File</code> for a path of the local disk.
 * <p>
 * <code>Blob</code> 과 <code>File</code> 을 설치한다(File API). MIME 타입을 가진 바뀌지 않는 바이트 덩어리이다. 블롭은 부분 목록(문자열, 다른 블롭,
 * <code>ArrayBuffer</code>, 형식화 배열, <code>DataView</code>)으로 만들고 자를 수 있으며 프라미스로 텍스트, <code>ArrayBuffer</code>, <code>Uint8Array</code>
 * 로 읽는다. 사용자가 선택한 파일과 그 조각은 디스크 스냅샷을 참조한다.
 * <code>File</code> 은 이름과 수정 시간을 더하며 Java 쪽은 페이지가 로컬 디스크 경로의 <code>File</code> 을 만들게 하지 않는다.
 */
public final class BlobApi {
    /** Intrinsic Blob prototype used when a structured clone creates a new wrapper. / 구조화 복제가 새 래퍼를 만들 때 사용하는 Blob 프로토타입 내부 이름. */
    private static final String BLOB_PROTOTYPE = "%Blob.prototype%";
    /** Intrinsic File prototype used when a structured clone creates a new wrapper. / 구조화 복제가 새 래퍼를 만들 때 사용하는 File 프로토타입 내부 이름. */
    private static final String FILE_PROTOTYPE = "%File.prototype%";

    /** Returns the size charged for cloning a Blob or File, or -1 for another object. / Blob 또는 File 복제 사용량을 반환하며 다른 객체이면 -1이다. */
    public static long cloneSize(JsObject object) {
        if (!(object instanceof BlobObject)) {
            return -1;
        }
        BlobObject blob = (BlobObject) object;
        int nameLength = object instanceof FileObject ? ((FileObject) object).name.length() : 0;
        return 16L + blob.size() + 2L * (blob.type.length() + (long) nameLength);
    }

    /** Copies Blob bytes after the caller has charged the size budget. / 호출자가 크기 예산을 차감한 뒤 Blob 바이트를 복사한다. */
    public static byte[] cloneBytes(JsObject object) {
        try {
            BlobObject blob = (BlobObject) object;
            byte[] bytes = blob.readBytes();
            return blob.file == null ? bytes.clone() : bytes;
        } catch (IOException unavailable) {
            throw new StructuredCloneException("The Blob is no longer readable");
        }
    }

    /** Returns the Blob's MIME type for a structured clone. / 구조화 복제용 Blob MIME 타입을 반환한다. */
    public static String cloneType(JsObject object) {
        return ((BlobObject) object).type;
    }

    /** Returns the File name, or null for a plain Blob. / File 이름을 반환하고 일반 Blob이면 null을 반환한다. */
    public static String cloneName(JsObject object) {
        return object instanceof FileObject ? ((FileObject) object).name : null;
    }

    /** Returns the File timestamp, or zero for a plain Blob. / File 시각을 반환하고 일반 Blob이면 0을 반환한다. */
    public static double cloneModified(JsObject object) {
        return object instanceof FileObject ? ((FileObject) object).lastModified : 0;
    }

    /** Creates a realm-local wrapper around immutable cloned bytes and optional File metadata. / 불변 복제 바이트와 선택 File 메타데이터를 렐름의 래퍼로 감싼다. */
    public static JsObject restoreClone(JsRealm realm, byte[] bytes, String type, String name, double modified) {
        JsObject prototype = realm.getIntrinsic(name == null ? BLOB_PROTOTYPE : FILE_PROTOTYPE);
        if (prototype == null) {
            throw new StructuredCloneException("Blob or File is unavailable in the receiving context");
        }
        return name == null ? new BlobObject(prototype, bytes, type) : new FileObject(prototype, bytes, type, name, modified);
    }

    /**
     * The script object of a <code>Blob</code>.
     * <p>
     * <code>Blob</code> 의 스크립트 객체.
     */
    static class BlobObject extends JsObject {
        /** In-memory bytes, or null for a selected file range. / 메모리 바이트. 선택한 파일 범위라면 null. */
        private final byte[] data;
        /** The selected file snapshot, or null for in-memory bytes. / 선택한 파일 스냅샷. 메모리 바이트라면 null. */
        private final FileEntry file;
        /** Starting byte in the file snapshot. / 파일 스냅샷에서의 첫 바이트 위치. */
        private final long offset;
        /** Number of accessible bytes. / 읽을 수 있는 바이트 수. */
        private final long size;

        /** The MIME type in lower case, or "". / 소문자 MIME 타입 또는 "". */
        final String type;

        /**
         * Creates a blob object.
         * <p>
         * 블롭 객체를 만든다.
         *
         * @param proto the prototype / 프로토타입
         * @param data  the bytes / 바이트
         * @param type  the type / 타입
         */
        BlobObject(JsObject proto, byte[] data, String type) {
            this(proto, data, null, 0, data.length, type);
        }

        /** References a byte array or a file snapshot range. / 배열이나 파일 스냅샷의 범위를 참조한다.
         * @param proto blob prototype / 블롭 프로토타입
         * @param data array backing or null / 배열 또는 null
         * @param file file backing or null / 파일 또는 null
         * @param offset start in the file snapshot / 파일 스냅샷 내 시작 위치
         * @param size accessible byte count / 읽을 수 있는 바이트 수
         * @param type MIME type / MIME 타입 */
        BlobObject(JsObject proto, byte[] data, FileEntry file, long offset, long size, String type) {
            super(proto);
            this.data = data;
            this.file = file;
            this.offset = offset;
            this.size = size;
            this.type = type;
        }

        /** Returns the size without reading the backing data. / 저장한 데이터를 읽지 않고 크기를 반환한다.
         * @return the byte length / 바이트 크기 */
        long size() {
            return size;
        }

        /** Captures immutable backing data for a request thread. / 요청 스레드가 사용할 불변 데이터를 확보한다.
         * @return a repeatable body for this blob's range / 블롭 범위를 다시 전송할 수 있는 본문 */
        RequestBody requestBody() {
            final byte[] bytes = data;
            final FileEntry snapshot = file;
            final long start = offset;
            final long length = size;
            return new RequestBody() {
                /** Returns the length without opening the blob's backing. / 블롭의 저장소를 열지 않고 길이를 반환한다.
                 * @return byte length / 바이트 길이 */
                public long getLength() {
                    return length;
                }

                /** Copies part of the backing data on demand. / 필요할 때 저장 데이터의 일부를 복사한다.
                 * @param offset first source byte / 원본의 첫 바이트
                 * @param out destination array / 대상 배열
                 * @param index first destination position / 대상 시작 위치
                 * @param count exact byte count / 정확한 바이트 수
                 * @throws IOException when reading a snapshot fails / 스냅샷 읽기에 실패하면 발생 */
                public void read(long offset, byte[] out, int index, int count) throws IOException {
                    checkRange(offset, out, index, count);
                    if (snapshot == null) {
                        System.arraycopy(bytes, (int) offset, out, index, count);
                    } else {
                        byte[] chunk = snapshot.readBytes(start + offset, count);
                        System.arraycopy(chunk, 0, out, index, count);
                    }
                }

                /** Copies only this blob's bytes. / 이 블롭 범위의 바이트만 복사한다.
                 * @param output open output stream / 열린 출력 스트림
                 * @throws IOException if the stream fails / 스트림이 실패하면 발생 */
                public void writeTo(OutputStream output) throws IOException {
                    if (snapshot == null) {
                        output.write(bytes);
                    } else {
                        snapshot.writeTo(output, start, length);
                    }
                }
            };
        }

        /** Reads bytes for an operation that needs an array. The returned bytes must not be modified. / 배열이 필요한 동작의 바이트를 읽는다. 반환한 배열은 바꾸면 안 된다.
         * @return readable bytes / 읽은 바이트
         * @throws IOException if an array cannot represent the blob or the snapshot cannot be read / 블롭을 배열에 담거나 스냅샷을 읽을 수 없으면 발생 */
        byte[] readBytes() throws IOException {
            if (size > Integer.MAX_VALUE) {
                throw new IOException("The Blob is too large for a byte array");
            }
            return file == null ? data : file.readBytes(offset, (int) size);
        }

        /** Reads from a synchronous script API and reports a script error if it fails. / 동기 스크립트 API에서 바이트를 읽으며 실패하면 스크립트 오류를 보고한다.
         * @return readable bytes / 읽은 바이트 */
        byte[] bytes() {
            try {
                return readBytes();
            } catch (IOException e) {
                throw JsException.typeError("Could not read the Blob");
            }
        }
    }

    /**
     * The script object of a <code>File</code>.
     * <p>
     * <code>File</code> 의 스크립트 객체.
     */
    static final class FileObject extends BlobObject {
        /** The file name. / 파일 이름. */
        final String name;

        /** The modification time in milliseconds since the epoch. / 수정 시간(에포크 이후 밀리초). */
        final double lastModified;

        /**
         * Creates a file object.
         * <p>
         * 파일 객체를 만든다.
         *
         * @param proto        the prototype / 프로토타입
         * @param data         the bytes / 바이트
         * @param type         the type / 타입
         * @param name         the name / 이름
         * @param lastModified the modification time / 수정 시간
         */
        FileObject(JsObject proto, byte[] data, String type, String name, double lastModified) {
            super(proto, data, type);
            this.name = name;
            this.lastModified = lastModified;
        }

        /** Shares the selected file snapshot or the bytes of an existing Blob. / 선택 파일 스냅샷 또는 기존 Blob 바이트를 공유한다.
         * @param proto file prototype / 파일 프로토타입
         * @param content blob holding the bytes / 바이트를 보유하는 블롭
         * @param name file name / 파일 이름
         * @param lastModified modification time / 수정 시각 */
        FileObject(JsObject proto, BlobObject content, String name, double lastModified) {
            super(proto, content.data, content.file, content.offset, content.size, content.type);
            this.name = name;
            this.lastModified = lastModified;
        }
    }

    /** The page APIs. / 페이지 API. */
    private final WebApis api;

    /** The prototype of blobs. / 블롭의 프로토타입. */
    private JsObject blobProto;

    /** The prototype of files. / 파일의 프로토타입. */
    private JsObject fileProto;

    /**
     * Creates the installer.
     * <p>
     * 설치기를 만든다.
     *
     * @param api the page APIs / 페이지 API
     */
    BlobApi(WebApis api) {
        this.api = api;
    }

    /**
     * Installs <code>Blob</code> and <code>File</code>.
     * <p>
     * <code>Blob</code> 과 <code>File</code> 을 설치한다.
     *
     * @param g the global object / 전역 객체
     */
    void install(JsObject g) {
        final JsRealm realm = api.realm();
        Natives.ClassDef b = Natives.defineClass(realm, g, "Blob", 0, null, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                return constructBlob(r, args, newTarget);
            }
        });
        blobProto = b.prototype;
        realm.setIntrinsic(BLOB_PROTOTYPE, blobProto);
        Natives.getter(realm, b.prototype, "size", this, "blobSize");
        Natives.getter(realm, b.prototype, "type", this, "blobType");
        Natives.method(realm, b.prototype, "slice", 0, this, "blobSlice");
        Natives.method(realm, b.prototype, "text", 0, this, "blobText");
        Natives.method(realm, b.prototype, "arrayBuffer", 0, this, "blobArrayBuffer");
        Natives.method(realm, b.prototype, "bytes", 0, this, "blobBytes");
        Natives.ClassDef f = Natives.defineClass(realm, g, "File", 2, b.prototype, new NativeFunction.Construct() {
            public JsObject construct(JsRealm r, JsValue[] args, JsObject newTarget) {
                return constructFile(r, args, newTarget);
            }
        });
        f.constructor.setPrototypeOf(b.constructor);
        fileProto = f.prototype;
        realm.setIntrinsic(FILE_PROTOTYPE, fileProto);
        Natives.getter(realm, f.prototype, "name", this, "fileName");
        Natives.getter(realm, f.prototype, "lastModified", this, "fileLastModified");
    }

    /**
     * Normalizes a Blob type: a type with a character outside U+0020..U+007E becomes "", the rest is lower-cased.
     * <p>
     * 블롭 타입을 정규화한다. U+0020..U+007E 밖의 문자가 있으면 ""이 되고 나머지는 소문자로 바꾼다.
     *
     * @param t the type text / 타입 문자열
     * @return the normalized type / 정규화한 타입
     */
    static String normalizeType(String t) {
        // 모든 문자가 출력 가능한 ASCII 이어야 하며 하나라도 벗어나면 빈 타입이다.
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c < 0x20 || c > 0x7E) {
                return "";
            }
        }
        return t.toLowerCase();
    }

    /**
     * Creates a blob object.
     * <p>
     * 블롭 객체를 만든다.
     *
     * @param data the bytes (kept, not copied) / 바이트(복사하지 않고 보관)
     * @param type the type (normalized here) / 타입(여기서 정규화)
     * @return the blob / 블롭
     */
    BlobObject newBlob(byte[] data, String type) {
        return new BlobObject(blobProto, data, normalizeType(type == null ? "" : type));
    }

    /**
     * Creates a file object.
     * <p>
     * 파일 객체를 만든다.
     *
     * @param data         the bytes / 바이트
     * @param type         the type / 타입
     * @param name         the name / 이름
     * @param lastModified the modification time / 수정 시간
     * @return the file / 파일
     */
    FileObject newFile(byte[] data, String type, String name, double lastModified) {
        return new FileObject(fileProto, data, normalizeType(type == null ? "" : type), name, lastModified);
    }

    /** Creates the script file for a selection without reading the bytes. / 내용을 읽지 않고 선택한 파일의 스크립트 객체를 만든다.
     * @param file trusted selection / 신뢰하는 파일 선택
     * @param type exposed MIME type / 노출할 MIME 타입
     * @return the script file / 스크립트 파일 */
    FileObject newFile(FileEntry file, String type) {
        BlobObject content = new BlobObject(blobProto, null, file, 0, file.getSize(), normalizeType(type));
        return new FileObject(fileProto, content, file.getName(), file.getLastModified());
    }

    /** Names an existing Blob without materializing its data. / 기존 Blob의 내용을 모두 읽지 않고 파일의 이름을 정한다.
     * @param blob the blob / 블롭
     * @param name chosen file name / 정한 파일 이름
     * @param lastModified chosen modification time / 정한 수정 시각
     * @return the script file / 스크립트 파일 */
    FileObject newFile(BlobObject blob, String name, double lastModified) {
        return new FileObject(fileProto, blob, name, lastModified);
    }

    /**
     * Converts the <code>blobParts</code> argument to bytes.
     * <p>
     * <code>blobParts</code> 인수를 바이트로 바꾼다.
     *
     * @param parts   the sequence value, or undefined / 시퀀스 값 또는 undefined
     * @param endings true if line endings are converted to the platform's ("native") / 줄 끝을 플랫폼 것으로 바꾸면("native") true
     * @param realm   the realm / realm
     * @return the bytes / 바이트
     */
    static byte[] partsToBytes(JsRealm realm, JsValue parts, boolean endings) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (parts.isUndefined()) {
            return out.toByteArray();
        }
        if (!parts.isObject()) {
            throw JsException.typeError("The provided value cannot be converted to a sequence.");
        }
        List<JsValue> items = IteratorHelper.toList(realm, parts);
        // 각 부분을 바이트로 바꿔 순서대로 이어 붙인다.
        for (int i = 0; i < items.size(); i++) {
            JsValue p = items.get(i);
            if (p instanceof BlobObject) {
                byte[] d = ((BlobObject) p).bytes();
                out.write(d, 0, d.length);
                continue;
            }
            if (Natives.bufferSource(p, false)) {
                TypedArrays.ByteView view = TypedArrays.bytesOf(p);
                if (view != null) {
                    out.write(view.array, view.offset, view.length);
                }
                continue;
            }
            String s = Natives.usv(Ops.toString(p));
            if (endings) {
                s = nativeEndings(s);
            }
            byte[] d = Encodings.utf8(s);
            out.write(d, 0, d.length);
        }
        return out.toByteArray();
    }

    /**
     * Converts every line ending of a string to the platform's line separator ("native" endings).
     * <p>
     * 문자열의 모든 줄 끝을 플랫폼의 줄 구분자로 바꾼다("native" 줄 끝).
     *
     * @param s the text / 텍스트
     * @return the converted text / 변환한 텍스트
     */
    private static String nativeEndings(String s) {
        String sep = System.getProperty("line.separator", "\n");
        StringBuilder out = new StringBuilder(s.length() + 8);
        // CR LF, 단독 CR, 단독 LF 를 모두 같은 구분자로 바꾼다.
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\r') {
                if (i + 1 < s.length() && s.charAt(i + 1) == '\n') {
                    i++;
                }
                out.append(sep);
            } else if (c == '\n') {
                out.append(sep);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Implements <code>new Blob(parts, options)</code>.
     * <p>
     * <code>new Blob(parts, options)</code> 를 구현한다.
     *
     * @param r         the realm / realm
     * @param args      the arguments / 인수
     * @param newTarget the new target / new 대상
     * @return the blob / 블롭
     */
    private JsObject constructBlob(JsRealm r, JsValue[] args, JsObject newTarget) {
        JsValue opts = Js.arg(args, 1);
        boolean nativeEndings = false;
        String type = "";
        if (!opts.isNullOrUndefined()) {
            if (!opts.isObject()) {
                throw JsException.typeError("Failed to construct 'Blob': The provided value is not of type 'BlobPropertyBag'.");
            }
            JsValue e = ((JsObject) opts).get("endings");
            if (!e.isUndefined()) {
                String es = Ops.toString(e);
                if ("native".equals(es)) {
                    nativeEndings = true;
                } else if (!"transparent".equals(es)) {
                    throw JsException.typeError("Failed to construct 'Blob': The provided value '" + es
                            + "' is not a valid enum value of type EndingType.");
                }
            }
            JsValue t = ((JsObject) opts).get("type");
            if (!t.isUndefined()) {
                type = normalizeType(Natives.usv(t));
            }
        }
        byte[] data = partsToBytes(r, Js.arg(args, 0), nativeEndings);
        return new BlobObject(Ops.getPrototypeFromConstructor(r, newTarget, blobProto), data, type);
    }

    /**
     * Implements <code>new File(bits, name, options)</code>.
     * <p>
     * <code>new File(bits, name, options)</code> 를 구현한다.
     *
     * @param r         the realm / realm
     * @param args      the arguments / 인수
     * @param newTarget the new target / new 대상
     * @return the file / 파일
     */
    private JsObject constructFile(JsRealm r, JsValue[] args, JsObject newTarget) {
        Natives.requireArgs(args, 2, "constructor", "File");
        JsValue opts = Js.arg(args, 2);
        String type = "";
        double modified = System.currentTimeMillis();
        boolean nativeEndings = false;
        if (!opts.isNullOrUndefined()) {
            if (!opts.isObject()) {
                throw JsException.typeError("Failed to construct 'File': The provided value is not of type 'FilePropertyBag'.");
            }
            JsValue t = ((JsObject) opts).get("type");
            if (!t.isUndefined()) {
                type = normalizeType(Natives.usv(t));
            }
            JsValue m = ((JsObject) opts).get("lastModified");
            if (!m.isUndefined()) {
                modified = Ops.toInteger(m);
            }
            JsValue e = ((JsObject) opts).get("endings");
            nativeEndings = !e.isUndefined() && "native".equals(Ops.toString(e));
        }
        byte[] data = partsToBytes(r, args[0], nativeEndings);
        // File 이름의 '/' 는 ':' 로 바꾸는 것이 표준이다.
        String name = Natives.usv(args[1]).replace('/', ':');
        return new FileObject(Ops.getPrototypeFromConstructor(r, newTarget, fileProto), data, type, name, modified);
    }

    /**
     * Returns <code>blob.size</code>.
     * <p>
     * <code>blob.size</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the size / 크기
     */
    JsValue blobSize(JsValue self, JsValue[] args) {
        return Js.num(Natives.self(self, BlobObject.class).size());
    }

    /**
     * Returns <code>blob.type</code>.
     * <p>
     * <code>blob.type</code> 을 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the type / 타입
     */
    JsValue blobType(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, BlobObject.class).type);
    }

    /**
     * Implements <code>blob.slice(start, end, contentType)</code>.
     * <p>
     * <code>blob.slice(start, end, contentType)</code> 를 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the new blob / 새 블롭
     */
    JsValue blobSlice(JsValue self, JsValue[] args) {
        BlobObject b = Natives.self(self, BlobObject.class);
        long size = b.size();
        long start = relative(Js.arg(args, 0), 0, size);
        long end = relative(Js.arg(args, 1), size, size);
        long len = Math.max(end - start, 0);
        JsValue t = Js.arg(args, 2);
        String type = t.isUndefined() ? "" : normalizeType(Natives.usv(t));
        if (b.file != null) {
            return new BlobObject(blobProto, null, b.file, b.offset + start, len, type);
        }
        byte[] part = new byte[(int) len];
        System.arraycopy(b.data, (int) start, part, 0, part.length);
        return new BlobObject(blobProto, part, type);
    }

    /**
     * Converts a relative slice position to an absolute one.
     * <p>
     * 상대 자르기 위치를 절대 위치로 바꾼다.
     *
     * @param v    the argument / 인수
     * @param dflt the value for undefined / undefined 일 때 값
     * @param size the blob size / 블롭 크기
     * @return a position in 0..size / 0..size 의 위치
     */
    private static long relative(JsValue v, long dflt, long size) {
        if (v.isUndefined()) {
            return dflt;
        }
        double d = Ops.toInteger(v);
        if (d < 0) {
            return (long) Math.max(size + d, 0);
        }
        return (long) Math.min(d, size);
    }

    /**
     * Implements <code>blob.text()</code>.
     * <p>
     * <code>blob.text()</code> 를 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return a promise of the text / 텍스트의 프라미스
     */
    JsValue blobText(JsValue self, JsValue[] args) {
        if (!(self instanceof BlobObject)) {
            return Promises.rejectedTypeError(api.realm(), "Illegal invocation");
        }
        try {
            return Promises.resolved(api.realm(), Js.str(Encodings.utf8Decode(((BlobObject) self).readBytes())));
        } catch (IOException e) {
            return failedRead();
        }
    }

    /**
     * Implements <code>blob.arrayBuffer()</code>.
     * <p>
     * <code>blob.arrayBuffer()</code> 를 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return a promise of an ArrayBuffer / ArrayBuffer 의 프라미스
     */
    JsValue blobArrayBuffer(JsValue self, JsValue[] args) {
        if (!(self instanceof BlobObject)) {
            return Promises.rejectedTypeError(api.realm(), "Illegal invocation");
        }
        try {
            byte[] d = ((BlobObject) self).readBytes();
            return Promises.resolved(api.realm(), TypedArrays.newArrayBufferCopy(api.realm(), d, 0, d.length));
        } catch (IOException e) {
            return failedRead();
        }
    }

    /**
     * Implements <code>blob.bytes()</code>.
     * <p>
     * <code>blob.bytes()</code> 를 구현한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return a promise of a Uint8Array / Uint8Array 의 프라미스
     */
    JsValue blobBytes(JsValue self, JsValue[] args) {
        if (!(self instanceof BlobObject)) {
            return Promises.rejectedTypeError(api.realm(), "Illegal invocation");
        }
        try {
            byte[] d = ((BlobObject) self).readBytes().clone();
            return Promises.resolved(api.realm(), TypedArrays.newUint8Array(api.realm(), d));
        } catch (IOException e) {
            return failedRead();
        }
    }

    /** Rejects a Blob read without disclosing a local filename or path. / 로컬 이름이나 경로를 노출하지 않고 Blob 읽기를 거절한다.
     * @return the rejected promise / 거절된 프라미스 */
    private JsValue failedRead() {
        return Promises.rejected(api.realm(), api.domError("NotReadableError", "Could not read the Blob").getValue(api.realm()));
    }

    /**
     * Returns <code>file.name</code>.
     * <p>
     * <code>file.name</code> 을 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the name / 이름
     */
    JsValue fileName(JsValue self, JsValue[] args) {
        return Js.str(Natives.self(self, FileObject.class).name);
    }

    /**
     * Returns <code>file.lastModified</code>.
     * <p>
     * <code>file.lastModified</code> 를 반환한다.
     *
     * @param self this value / this 값
     * @param args arguments / 인수
     * @return the time / 시간
     */
    JsValue fileLastModified(JsValue self, JsValue[] args) {
        return Js.num(Natives.self(self, FileObject.class).lastModified);
    }

}
