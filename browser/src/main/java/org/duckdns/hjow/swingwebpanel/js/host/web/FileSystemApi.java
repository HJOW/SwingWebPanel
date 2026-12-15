package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.js.builtins.datajson.DataAccess;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseCapability;
import org.duckdns.hjow.swingwebpanel.js.builtins.meta.PromiseInterop;
import org.duckdns.hjow.swingwebpanel.js.host.HostEnvironment;
import org.duckdns.hjow.swingwebpanel.net.MimeTypes;
import org.duckdns.hjow.swingwebpanel.net.Origin;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Access;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Entry;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Failure;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Snapshot;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Volume;

/** Legacy FileSystem requests and asynchronous entry operations in one realm. / 한 렐름에서 제공하는 레거시 FileSystem 요청과 비동기 항목 연산. */
final class FileSystemApi {
    /** URL prefix of entries in a virtual volume. / 가상 볼륨 항목의 URL 접두사. */
    private static final String SCHEME = "filesystem:";
    /** Maximum number of results per DirectoryReader callback. / DirectoryReader 콜백당 최대 결과 수. */
    private static final int READER_BATCH = 100;
    /** Error names in FileError's indexed constant order. / FileError 상수 번호 순서의 오류 이름. */
    private static final String[] ERRORS = {"", "NotFoundError", "SecurityError", "AbortError", "NotReadableError", "EncodingError",
        "NoModificationAllowedError", "InvalidStateError", "SyntaxError", "InvalidModificationError", "QuotaExceededError", "TypeMismatchError", "PathExistsError"};
    /** Script constants corresponding to the legacy error names. / 레거시 오류 이름에 해당하는 스크립트 상수. */
    private static final String[] ERROR_CONSTANTS = {"", "NOT_FOUND_ERR", "SECURITY_ERR", "ABORT_ERR", "NOT_READABLE_ERR", "ENCODING_ERR",
        "NO_MODIFICATION_ALLOWED_ERR", "INVALID_STATE_ERR", "SYNTAX_ERR", "INVALID_MODIFICATION_ERR", "QUOTA_EXCEEDED_ERR", "TYPE_MISMATCH_ERR", "PATH_EXISTS_ERR"};

    /** The existing task queue and Blob/File facilities of the realm. / 렐름의 기존 작업 큐와 Blob·File 기능. */
    private final WebApis api;
    /** The host granting this script access to virtual files. / 이 스크립트의 가상 파일 접근을 허용하는 호스트. */
    private final HostEnvironment environment;
    /** The origin bound to this instance. / 이 인스턴스에 연결한 오리진. */
    private final Origin origin;
    /** The origin-bound handle issued at realm creation. / 렐름 생성 때 발급한 오리진별 접근 핸들. */
    private final Access access;
    /** Identity of a FileSystem object within the realm. / 렐름 안에서 FileSystem 객체의 동일성을 보관하는 맵. */
    private final Map<Volume, VolumeObject> volumes = new IdentityHashMap<Volume, VolumeObject>();
    /** Prototype of FileSystem objects. / FileSystem 객체의 프로토타입. */
    private JsObject volumePrototype;
    /** Prototype of FileEntry objects. / FileEntry 객체의 프로토타입. */
    private JsObject filePrototype;
    /** Prototype of DirectoryEntry objects. / DirectoryEntry 객체의 프로토타입. */
    private JsObject directoryPrototype;
    /** Prototype of DirectoryReader objects. / DirectoryReader 객체의 프로토타입. */
    private JsObject readerPrototype;
    /** Prototype of FileError callback objects. / FileError 콜백 객체의 프로토타입. */
    private JsObject errorPrototype;
    /** Prototype of metadata objects. / 메타데이터 객체의 프로토타입. */
    private JsObject metadataPrototype;
    /** Writer operations for asynchronous file entries. / 비동기 파일 항목의 작성기 연산. */
    private final FileWriterApi writers;

    /** Binds an installed realm to a virtual file system access handle. / 설치한 렐름을 가상 파일 시스템 접근 핸들에 연결한다. */
    FileSystemApi(WebApis api, HostEnvironment environment, Origin origin, Access access) {
        this.api = api;
        this.environment = environment;
        this.origin = origin;
        this.access = access;
        writers = new FileWriterApi(api, this);
    }

    /** Installs the origin-bound globals, navigator extension and entry interfaces. / 오리진에 연결한 전역·내비게이터 확장과 항목 인터페이스를 설치한다. */
    void install() {
        JsRealm realm = api.realm();
        JsObject global = realm.getGlobalObject();
        global.defineData("TEMPORARY", Js.num(FileSystemStore.TEMPORARY), false, true, false);
        global.defineData("PERSISTENT", Js.num(FileSystemStore.PERSISTENT), false, true, false);
        Natives.method(realm, global, "requestFileSystem", 3, this, "request");
        global.defineBuiltin("webkitRequestFileSystem", global.get("requestFileSystem"));
        Natives.method(realm, global, "resolveLocalFileSystemURL", 2, this, "resolveUrl");
        global.defineBuiltin("webkitResolveLocalFileSystemURL", global.get("resolveLocalFileSystemURL"));
        JsValue navigator = global.get("navigator");
        if (navigator instanceof JsObject) {
            Natives.method(realm, (JsObject) navigator, "getFileSystem", 0, this, "navigatorFileSystem");
        }
        volumePrototype = Natives.defineClass(realm, global, "FileSystem", 0, null, null).prototype;
        Natives.getter(realm, volumePrototype, "name", this, "volumeName");
        Natives.getter(realm, volumePrototype, "root", this, "volumeRoot");
        JsObject common = Natives.defineClass(realm, global, "Entry", 0, null, null).prototype;
        global.defineBuiltin("FileSystemEntry", global.get("Entry"));
        Natives.getter(realm, common, "name", this, "entryName");
        Natives.getter(realm, common, "fullPath", this, "entryPath");
        Natives.getter(realm, common, "isDirectory", this, "isDirectory");
        Natives.getter(realm, common, "isFile", this, "isFile");
        Natives.getter(realm, common, "filesystem", this, "entryVolume");
        Natives.method(realm, common, "toURL", 0, this, "entryUrl");
        Natives.method(realm, common, "getParent", 1, this, "parent");
        Natives.method(realm, common, "getMetadata", 1, this, "metadata");
        Natives.method(realm, common, "remove", 1, this, "remove");
        Natives.method(realm, common, "copyTo", 1, this, "copy");
        Natives.method(realm, common, "moveTo", 1, this, "move");
        filePrototype = Natives.defineClass(realm, global, "FileEntry", 0, common, null).prototype;
        directoryPrototype = Natives.defineClass(realm, global, "DirectoryEntry", 0, common, null).prototype;
        readerPrototype = Natives.defineClass(realm, global, "DirectoryReader", 0, null, null).prototype;
        global.defineBuiltin("FileSystemFileEntry", global.get("FileEntry"));
        global.defineBuiltin("FileSystemDirectoryEntry", global.get("DirectoryEntry"));
        global.defineBuiltin("FileSystemDirectoryReader", global.get("DirectoryReader"));
        Natives.method(realm, filePrototype, "file", 1, this, "file");
        Natives.method(realm, filePrototype, "createWriter", 1, this, "createWriter");
        Natives.method(realm, directoryPrototype, "getFile", 1, this, "getFile");
        Natives.method(realm, directoryPrototype, "getDirectory", 1, this, "getDirectory");
        Natives.method(realm, directoryPrototype, "createReader", 0, this, "createReader");
        Natives.method(realm, directoryPrototype, "removeRecursively", 1, this, "removeRecursively");
        Natives.method(realm, readerPrototype, "readEntries", 1, this, "readEntries");
        Natives.ClassDef error = Natives.defineClass(realm, global, "FileError", 0, null, null);
        errorPrototype = error.prototype;
        for (int index = 1; index < ERROR_CONSTANTS.length; index++) { // 오류 콜백의 숫자 코드와 같은 이름 상수를 노출한다.
            error.constructor.defineData(ERROR_CONSTANTS[index], Js.num(index), false, true, false);
            error.prototype.defineData(ERROR_CONSTANTS[index], Js.num(index), false, true, false);
        }
        metadataPrototype = Natives.defineClass(realm, global, "Metadata", 0, null, null).prototype;
        writers.install();
        if (!api.hasDocuments()) { // 동기 파일 작업은 Worker 렐름에만 노출한다.
            new FileSystemSyncApi(api, this, access).install();
            new FileReaderApi(api).installSync(global);
        }
    }

    /** Opens a requested volume via an asynchronous callback. / 비동기 콜백으로 요청한 볼륨을 연다. */
    JsValue request(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 3, "requestFileSystem", "LocalFileSystem");
        final int type = (int) (Ops.toUint32(args[0]) & 0xffff);
        final long bytes = requestedSize(args[1]);
        return asynchronously(args[2], Js.arg(args, 3), true, new Work() {
            /** Returns the realm's object for this volume. / 이 볼륨에 대응하는 렐름의 객체를 반환한다. */
            public JsValue run() {
                return volume(access.open(type, bytes));
            }
        });
    }

    /** Opens the temporary root through the Promise-based navigator compatibility entry point. / Promise 기반 내비게이터 호환 진입점으로 임시 루트를 연다. */
    JsValue navigatorFileSystem(JsValue self, JsValue[] args) {
        if (self != api.realm().getGlobalObject().get("navigator")) {
            throw JsException.typeError("Illegal invocation");
        }
        final PromiseCapability pending = PromiseInterop.newCapability(api.realm());
        api.post(new Runnable() {
            /** Resolves the promise with an origin-private root directory. / 오리진 전용 루트 디렉터리로 Promise를 해결한다. */
            public void run() {
                JsValue root;
                try {
                    requireAccess();
                    root = volume(access.open(FileSystemStore.TEMPORARY, 0)).root;
                } catch (Failure failure) {
                    pending.reject(api.domError(failure.getName(), failure.getMessage()).getValue(api.realm()));
                    return;
                } catch (JsException denied) {
                    pending.reject(denied.getValue(api.realm()));
                    return;
                }
                pending.resolve(root);
            }
        });
        return pending.getPromise();
    }

    /** Resolves a virtual file system URL in this realm's origin. / 이 렐름 오리진의 가상 파일 시스템 URL을 해석한다. */
    JsValue resolveUrl(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 2, "resolveLocalFileSystemURL", "LocalFileSystem");
        final String url = Ops.toString(args[0]);
        return asynchronously(args[1], Js.arg(args, 2), true, new Work() {
            /** Finds the referenced entry without creating a file. / 파일을 만들지 않고 참조된 항목을 찾는다. */
            public JsValue run() {
                return entry(resolve(url));
            }
        });
    }

    /** Gets the file system name from its branded object. / 브랜드를 확인한 파일 시스템 객체에서 이름을 구한다. */
    JsValue volumeName(JsValue self, JsValue[] args) {
        Volume volume = volumeTarget(self).volume;
        return Js.str(volume.getOrigin().serialize() + ":" + typeName(volume));
    }

    /** Gets the volume's cached root wrapper after checking access. / 접근 권한을 확인한 뒤 볼륨의 캐시된 루트 래퍼를 구한다. */
    JsValue volumeRoot(JsValue self, JsValue[] args) {
        VolumeObject target = volumeTarget(self);
        requireAccess();
        try {
            target.volume.getRoot();
            return target.root;
        } catch (Failure failure) {
            throw api.domError(failure.getName(), failure.getMessage());
        }
    }

    /** Gets the entry's name. / 항목의 이름을 구한다. */
    JsValue entryName(JsValue self, JsValue[] args) {
        return Js.str(entryTarget(self).getName());
    }

    /** Gets the absolute path of a live entry. / 실시간 항목의 절대 경로를 구한다. */
    JsValue entryPath(JsValue self, JsValue[] args) {
        Entry target = entryTarget(self);
        requireAccess();
        try {
            return Js.str(target.getFullPath());
        } catch (Failure failure) {
            throw api.domError(failure.getName(), failure.getMessage());
        }
    }

    /** Tells whether the entry is a directory. / 항목이 디렉터리인지 반환한다. */
    JsValue isDirectory(JsValue self, JsValue[] args) {
        return Js.bool(entryTarget(self).isDirectory());
    }

    /** Tells whether the entry is a file. / 항목이 파일인지 반환한다. */
    JsValue isFile(JsValue self, JsValue[] args) {
        return Js.bool(!entryTarget(self).isDirectory());
    }

    /** Gets the entry's owning volume wrapper. / 항목의 소유 볼륨 래퍼를 구한다. */
    JsValue entryVolume(JsValue self, JsValue[] args) {
        return Natives.self(self, EntryObject.class).volume;
    }

    /** Serializes the entry as an origin-bound virtual URL. / 항목을 오리진에 연결한 가상 URL로 직렬화한다. */
    JsValue entryUrl(JsValue self, JsValue[] args) {
        Entry target = entryTarget(self);
        requireAccess();
        try {
            return Js.str(urlOf(target));
        } catch (Failure failure) {
            throw api.domError(failure.getName(), failure.getMessage());
        }
    }

    /** Obtains the entry's parent directory. / 항목의 상위 디렉터리를 구한다. */
    JsValue parent(JsValue self, JsValue[] args) {
        final Entry target = entryTarget(self);
        return asynchronously(Js.arg(args, 0), Js.arg(args, 1), true, new Work() {
            /** Gets the parent of the live entry. / 실시간 항목의 상위 디렉터리를 구한다. */
            public JsValue run() {
                return entry(target.getParent());
            }
        });
    }

    /** Reads the metadata of a file or directory. / 파일이나 디렉터리의 메타데이터를 읽는다. */
    JsValue metadata(JsValue self, JsValue[] args) {
        final Entry target = entryTarget(self);
        return asynchronously(Js.arg(args, 0), Js.arg(args, 1), true, new Work() {
            /** Makes a detached metadata snapshot. / 분리된 메타데이터 스냅샷을 만든다. */
            public JsValue run() {
                return metadataObject(target);
            }
        });
    }

    /** Removes the entry without traversing a directory's children. / 디렉터리의 자식을 순회하지 않고 항목을 삭제한다. */
    JsValue remove(JsValue self, JsValue[] args) {
        return removeEntry(entryTarget(self), false, args);
    }

    /** Removes the directory and all of its children. / 디렉터리와 모든 자식을 삭제한다. */
    JsValue removeRecursively(JsValue self, JsValue[] args) {
        return removeEntry(directoryTarget(self), true, args);
    }

    /** Queues a file or directory removal. / 파일 또는 디렉터리 삭제를 작업 큐에 올린다. */
    private JsValue removeEntry(final Entry target, final boolean recursive, JsValue[] args) {
        return asynchronously(Js.arg(args, 0), Js.arg(args, 1), true, new Work() {
            /** Removes the target with the selected policy. / 선택한 정책에 따라 대상 항목을 지운다. */
            public JsValue run() {
                target.remove(recursive);
                return Js.UNDEFINED;
            }
        });
    }

    /** Copies an entry. / 항목을 복사한다. */
    JsValue copy(JsValue self, JsValue[] args) {
        return transfer(entryTarget(self), true, args);
    }

    /** Moves an entry. / 항목을 이동한다. */
    JsValue move(JsValue self, JsValue[] args) {
        return transfer(entryTarget(self), false, args);
    }

    /** Queues a copy or move into a directory in this realm. / 이 렐름의 디렉터리로 복사 또는 이동을 예약한다. */
    private JsValue transfer(final Entry source, final boolean copy, JsValue[] args) {
        final Entry destination = directoryTarget(Js.arg(args, 0));
        JsValue option = Js.arg(args, 1);
        int callback = option.isCallable() ? 1 : 2;
        final String name = callback == 1 || option.isNullOrUndefined() ? null : Ops.toString(option);
        return asynchronously(Js.arg(args, callback), Js.arg(args, callback + 1), true, new Work() {
            /** Performs the checked tree transfer. / 검증한 트리 이동·복사를 수행한다. */
            public JsValue run() {
                return entry(source.transfer(destination, name, copy));
            }
        });
    }

    /** Reads one file as a detachable File object. / 파일 하나를 분리 가능한 File 객체로 읽는다. */
    JsValue file(JsValue self, JsValue[] args) {
        final Entry target = fileTarget(self);
        return asynchronously(Js.arg(args, 0), Js.arg(args, 1), true, new Work() {
            /** Wraps the current file snapshot as a standard File. / 현재 파일 스냅샷을 표준 File로 감싼다. */
            public JsValue run() {
                return fileObject(target);
            }
        });
    }

    /** Creates a FileWriter for an active file through the completion callback. / 완료 콜백으로 활성 파일의 FileWriter를 만든다. */
    JsValue createWriter(JsValue self, JsValue[] args) {
        final Entry target = fileTarget(self);
        return asynchronously(Js.arg(args, 0), Js.arg(args, 1), true, new Work() {
            /** Wraps a writer positioned at the beginning of the file. / 파일 맨 앞을 가리키는 작성기를 감싼다. */
            public JsValue run() {
                return writers.create(target);
            }
        });
    }

    /** Obtains or creates a file below the receiver directory. / 수신 디렉터리 아래의 파일을 구하거나 만든다. */
    JsValue getFile(JsValue self, JsValue[] args) {
        return lookup(directoryTarget(self), false, args);
    }

    /** Obtains or creates a directory below the receiver directory. / 수신 디렉터리 아래의 디렉터리를 구하거나 만든다. */
    JsValue getDirectory(JsValue self, JsValue[] args) {
        return lookup(directoryTarget(self), true, args);
    }

    /** Converts lookup flags and schedules the virtual lookup. / 조회 플래그를 변환하고 가상 파일 조회를 예약한다. */
    private JsValue lookup(final Entry target, final boolean directory, JsValue[] args) {
        Natives.requireArgs(args, 1, directory ? "getDirectory" : "getFile", "DirectoryEntry");
        final String path = Ops.toString(args[0]);
        JsValue option = Js.arg(args, 1);
        int callbacks = option.isCallable() ? 1 : 2;
        final Flags flags = new Flags(callbacks == 1 ? Js.UNDEFINED : option);
        return asynchronously(Js.arg(args, callbacks), Js.arg(args, callbacks + 1), false, new Work() {
            /** Opens the requested file system entry. / 요청한 파일 시스템 항목을 연다. */
            public JsValue run() {
                return entry(target.lookup(path, directory, flags.create, flags.exclusive));
            }
        });
    }

    /** Creates a new reader for the receiver's immediate children. / 수신자의 직계 항목을 읽는 새 리더를 만든다. */
    JsValue createReader(JsValue self, JsValue[] args) {
        Entry target = directoryTarget(self);
        requireAccess();
        return new ReaderObject(readerPrototype, Natives.self(self, EntryObject.class));
    }

    /** Queues the next directory reader batch. / 다음 디렉터리 읽기 묶음을 작업 큐에 올린다. */
    JsValue readEntries(JsValue self, JsValue[] args) {
        final ReaderObject reader = Natives.self(self, ReaderObject.class);
        final Entry directory = directoryTarget(reader.directory);
        return asynchronously(Js.arg(args, 0), Js.arg(args, 1), true, new Work() {
            /** Delivers the next batch from this reader's snapshot. / 이 리더의 스냅샷에서 다음 묶음을 돌려준다. */
            public JsValue run() {
                if (reader.snapshot == null) {
                    reader.snapshot = directory.list();
                } else {
                    directory.getModified(); // 읽기 도중 디렉터리를 제거하거나 저장소를 비운 경우를 검증한다.
                }
                int end = Math.min(reader.snapshot.size(), reader.position + READER_BATCH);
                List<JsValue> entries = new ArrayList<JsValue>(end - reader.position);
                while (reader.position < end) { // 스냅샷 인덱스를 진행하며 현재 묶음만 반환한다.
                    entries.add(entry(reader.snapshot.get(reader.position++)));
                }
                return api.realm().newArray(entries);
            }
        });
    }

    /** Converts a request size into the nonnegative host quota domain. / 요청 용량을 음수 없는 호스트 한도로 변환한다. */
    static long requestedSize(JsValue value) {
        double number = Ops.toNumber(value);
        return Double.isNaN(number) || Double.isInfinite(number) ? 0 : (long) number;
    }

    /** Resolves a canonical URL and checks the requested origin before opening the volume. / 볼륨을 열기 전에 URL과 요청 오리진을 검증한다. */
    Entry resolve(String url) {
        if (!url.regionMatches(true, 0, SCHEME, 0, SCHEME.length())) {
            throw api.domError("EncodingError", "A file system URL is required");
        }
        URI address;
        try {
            address = new URI(url.substring(SCHEME.length()));
        } catch (URISyntaxException malformed) {
            throw api.domError("EncodingError", "Invalid file system URL");
        }
        if (!origin.isSameOrigin(Origin.of(address.toASCIIString())) || address.getRawUserInfo() != null) { // 다른 오리진의 가상 URL은 열지 않는다.
            throw api.domError("SecurityError", "The file system URL belongs to another origin");
        }
        String path = address.getPath();
        if (path == null || address.getRawQuery() != null || address.getRawFragment() != null || !path.startsWith("/")) {
            throw api.domError("EncodingError", "The file system URL has an invalid path");
        }
        int separator = path.indexOf('/', 1);
        String type = separator < 0 ? path.substring(1) : path.substring(1, separator);
        int kind;
        if ("temporary".equals(type)) {
            kind = FileSystemStore.TEMPORARY;
        } else if ("persistent".equals(type)) {
            kind = FileSystemStore.PERSISTENT;
        } else {
            throw api.domError("EncodingError", "The file system URL does not specify a storage type");
        }
        Entry root = access.open(kind, 0).getRoot();
        String entryPath = separator < 0 ? "/" : path.substring(separator);
        try {
            return root.lookup(entryPath, false, false, false);
        } catch (Failure problem) {
            if (!"TypeMismatchError".equals(problem.getName())) {
                throw problem;
            }
            return root.lookup(entryPath, true, false, false);
        }
    }

    /** Constructs the shared origin-bound URL of an entry. / 항목의 공용 오리진 제한 URL을 생성한다. */
    String urlOf(Entry target) {
        try {
            String path = new URI(null, null, target.getFullPath(), null).toASCIIString();
            return SCHEME + origin.serialize() + "/" + typeName(target.getVolume()) + path;
        } catch (URISyntaxException invalid) {
            throw api.domError("EncodingError", "The virtual path cannot be represented as a URL");
        }
    }

    /** Checks that this script can still ask the component to operate on files. / 이 스크립트가 아직 컴포넌트에 파일 동작을 요청할 수 있는지 확인한다. */
    void requireAccess() {
        if (!environment.isFileSystemApiEnabled() || origin.isOpaque()) {
            throw api.domError("SecurityError", "The FileSystem API is unavailable to this origin");
        }
    }

    /** Queues storage work and reports its result or legacy FileError to a callback. / 저장 작업을 예약하고 결과나 레거시 FileError를 콜백으로 알린다. */
    private JsValue asynchronously(JsValue success, JsValue error, boolean required, final Work work) {
        final JsValue done = callback(success, required);
        final JsValue failed = callback(error, false);
        api.post(new Runnable() {
            /** Runs one storage request and invokes the appropriate application callback. / 저장 요청 하나를 실행하고 해당하는 애플리케이션 콜백을 호출한다. */
            public void run() {
                JsValue result;
                try {
                    requireAccess();
                    result = work.run();
                } catch (Failure problem) {
                    deliverError(failed, problem.getName(), problem.getMessage());
                    return;
                } catch (JsException problem) {
                    JsObject object = (JsObject) problem.getValue(api.realm());
                    deliverError(failed, Ops.toString(object.get("name")), Ops.toString(object.get("message")));
                    return;
                }
                if (!done.isUndefined()) {
                    Ops.call(done, Js.UNDEFINED, result.isUndefined() ? new JsValue[0] : new JsValue[] {result});
                }
            }
        });
        return Js.UNDEFINED;
    }

    /** Gets the callback, validating its callability before any task is queued. / 작업을 예약하기 전에 콜백이 호출 가능한지 확인한다. */
    private static JsValue callback(JsValue value, boolean required) {
        if (value.isCallable()) {
            return value;
        }
        if (!required && value.isNullOrUndefined()) {
            return Js.UNDEFINED;
        }
        throw JsException.typeError("A file system callback must be a function");
    }

    /** Reports a FileError with the 2012 draft's numeric code and the error name. / 2012년 초안 숫자 코드와 오류 이름을 갖는 FileError를 알린다. */
    private void deliverError(JsValue callback, String name, String message) {
        if (callback.isUndefined()) {
            return;
        }
        int code = 0;
        for (int index = 1; index < ERRORS.length; index++) { // 레거시 오류 번호를 찾는다.
            if (name.equals(ERRORS[index])) {
                code = index;
                break;
            }
        }
        JsObject result = new JsObject(errorPrototype);
        result.defineData("name", Js.str(name), false, true, false);
        result.defineData("message", Js.str(message), false, true, false);
        result.defineData("code", Js.num(code), false, true, false);
        Ops.call(callback, Js.UNDEFINED, new JsValue[] {result});
    }

    /** Returns the realm's wrapper for a file system volume. / 파일 시스템 볼륨의 렐름 래퍼를 반환한다. */
    private VolumeObject volume(Volume target) {
        VolumeObject result = volumes.get(target);
        if (result == null) {
            result = new VolumeObject(volumePrototype, target);
            result.root = new EntryObject(directoryPrototype, target.getRoot(), result);
            volumes.put(target, result);
        }
        return result;
    }

    /** Validates a volume wrapper as belonging to this realm. / 볼륨 래퍼가 이 렐름에 속하는지 검증한다. */
    private VolumeObject volumeTarget(JsValue self) {
        VolumeObject target = Natives.self(self, VolumeObject.class);
        if (volumes.get(target.volume) != target) {
            throw api.domError("SecurityError", "The file system belongs to a different realm");
        }
        return target;
    }

    /** Wraps an entry using its type and owning volume. / 종류와 소유 볼륨에 따라 항목을 감싼다. */
    private EntryObject entry(Entry target) {
        VolumeObject owner = volume(target.getVolume());
        if (owner.root.entry == target) {
            return owner.root;
        }
        return new EntryObject(target.isDirectory() ? directoryPrototype : filePrototype, target, owner);
    }

    /** Gets a checked entry from a script receiver. / 스크립트 수신자에서 검증된 항목을 구한다. */
    private Entry entryTarget(JsValue self) {
        EntryObject holder = Natives.self(self, EntryObject.class);
        if (volumes.get(holder.entry.getVolume()) != holder.volume) { // 다른 렐름이 넘긴 저장 핸들을 이 렐름의 메서드로 다루지 않는다.
            throw api.domError("SecurityError", "The file system entry belongs to a different realm");
        }
        return holder.entry;
    }

    /** Gets an entry that must represent a directory. / 디렉터리여야 하는 항목을 구한다. */
    private Entry directoryTarget(JsValue self) {
        Entry target = entryTarget(self);
        if (!target.isDirectory()) {
            throw JsException.typeError("A DirectoryEntry is required");
        }
        return target;
    }

    /** Gets an entry that must represent a file. / 파일이어야 하는 항목을 구한다. */
    private Entry fileTarget(JsValue self) {
        Entry target = entryTarget(self);
        if (target.isDirectory()) {
            throw JsException.typeError("A FileEntry is required");
        }
        return target;
    }

    /** Creates a script File snapshot from an active virtual file. / 활성 가상 파일에서 스크립트 File 스냅샷을 만든다. */
    JsObject fileObject(Entry target) {
        Snapshot snapshot = target.snapshot(true);
        String mime = MimeTypes.fromFileName(snapshot.name);
        return api.blobs.newFile(snapshot.data, MimeTypes.OCTET_STREAM.equals(mime) ? "" : mime, snapshot.name, snapshot.modified);
    }

    /** Creates a detached metadata object shared by sync and async entries. / 동기와 비동기 항목이 공통으로 사용하는 분리 메타데이터 객체를 만든다. */
    JsObject metadataObject(Entry target) {
        Snapshot details = target.snapshot(false);
        JsObject result = new JsObject(metadataPrototype);
        result.defineData("modificationTime", DataAccess.newDate(api.realm(), details.modified), false, true, false);
        result.defineData("size", Js.num(details.size), false, true, false);
        return result;
    }

    /** Formats a volume's storage type for its virtual URL. / 가상 URL에 들어갈 볼륨의 저장 유형을 구한다. */
    static String typeName(Volume volume) {
        return volume.getType() == FileSystemStore.TEMPORARY ? "temporary" : "persistent";
    }

    /** A storage request executed in the calling realm's task queue. / 호출 렐름의 작업 큐에서 실행하는 저장 요청. */
    private interface Work {
        /** Performs the storage operation. / 저장소 동작을 실행한다. */
        JsValue run();
    }

    /** Boolean options for looking up or creating an entry. / 항목 조회·생성 여부를 정하는 옵션. */
    static final class Flags {
        /** Whether to create a missing final entry. / 빠진 마지막 항목을 만들지 여부. */
        final boolean create;
        /** Whether an existing final entry prevents creation. / 기존 마지막 항목이 생성을 막는지 여부. */
        final boolean exclusive;

        /** Reads the WebIDL dictionary, using false for absent values. / WebIDL 사전을 읽고 빠진 값은 false로 지정한다. */
        Flags(JsValue option) {
            if (!(option instanceof JsObject) && !option.isNullOrUndefined()) {
                throw JsException.typeError("File system flags must be a dictionary");
            }
            JsObject values = option instanceof JsObject ? (JsObject) option : null;
            create = values != null && Ops.toBoolean(values.get("create"));
            exclusive = values != null && Ops.toBoolean(values.get("exclusive"));
        }
    }

    /** The branded FileSystem wrapper. / 브랜드가 부여된 FileSystem 래퍼. */
    private static final class VolumeObject extends JsObject {
        /** Origin and storage type partition. / 오리진과 저장 유형 파티션. */
        final Volume volume;
        /** Cached wrapper of the root directory. / 루트 디렉터리의 캐시된 래퍼. */
        EntryObject root;

        /** Creates the realm's FileSystem wrapper. / 렐름의 FileSystem 래퍼를 만든다. */
        VolumeObject(JsObject prototype, Volume volume) {
            super(prototype);
            this.volume = volume;
        }
    }

    /** The branded FileEntry or DirectoryEntry wrapper. / 브랜드가 부여된 FileEntry 또는 DirectoryEntry 래퍼. */
    private static final class EntryObject extends JsObject {
        /** The live backend entry. / 실시간 저장소 항목. */
        final Entry entry;
        /** Owning FileSystem object in the realm. / 렐름 안에서 소유하는 FileSystem 객체. */
        final VolumeObject volume;

        /** Wraps a single file or directory. / 파일이나 디렉터리 하나를 감싼다. */
        EntryObject(JsObject prototype, Entry entry, VolumeObject volume) {
            super(prototype);
            this.entry = entry;
            this.volume = volume;
        }
    }

    /** An asynchronous reader over a stable directory entry list. / 안정된 디렉터리 항목 목록을 순회하는 비동기 리더. */
    private static final class ReaderObject extends JsObject {
        /** Directory from which to read. / 읽을 디렉터리. */
        final EntryObject directory;
        /** Directory entries captured on the first read. / 처음 읽을 때 기록한 디렉터리 항목 목록. */
        List<Entry> snapshot;
        /** First entry not yet delivered. / 아직 전달하지 않은 첫 항목의 위치. */
        int position;

        /** Creates a fresh directory reader. / 새 디렉터리 리더를 만든다. */
        ReaderObject(JsObject prototype, EntryObject directory) {
            super(prototype);
            this.directory = directory;
        }
    }
}
