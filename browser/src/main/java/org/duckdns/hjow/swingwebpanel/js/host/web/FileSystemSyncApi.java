package org.duckdns.hjow.swingwebpanel.js.host.web;

import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.js.Js;
import org.duckdns.hjow.swingwebpanel.js.JsException;
import org.duckdns.hjow.swingwebpanel.js.JsObject;
import org.duckdns.hjow.swingwebpanel.js.JsRealm;
import org.duckdns.hjow.swingwebpanel.js.JsValue;
import org.duckdns.hjow.swingwebpanel.js.NativeFunction;
import org.duckdns.hjow.swingwebpanel.js.Ops;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Access;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Entry;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Failure;
import org.duckdns.hjow.swingwebpanel.storage.FileSystemStore.Volume;

/** Worker-only synchronous operations on the same origin-bound virtual volumes. / 같은 오리진의 가상 볼륨을 사용하는 Worker 전용 동기 연산. */
final class FileSystemSyncApi {
    /** Maximum number of entries returned by one read. / 한 번의 읽기에서 반환하는 최대 항목 수. */
    private static final int BATCH = 100;
    /** Realm services. / 렐름 서비스. */
    private final WebApis api;
    /** Shared file and directory helpers. / 공유 파일 및 디렉터리 도우미. */
    private final FileSystemApi files;
    /** Origin-specific access to volumes. / 오리진별 볼륨 접근. */
    private final Access access;
    /** Stable FileSystemSync objects for opened volumes. / 열어 둔 볼륨의 동일한 FileSystemSync 객체. */
    private final Map<Volume, SyncVolume> volumes = new IdentityHashMap<Volume, SyncVolume>();
    /** FileSystemSync prototype. / FileSystemSync 프로토타입. */
    private JsObject volumePrototype;
    /** DirectoryEntrySync prototype. / DirectoryEntrySync 프로토타입. */
    private JsObject directoryPrototype;
    /** FileEntrySync prototype. / FileEntrySync 프로토타입. */
    private JsObject filePrototype;
    /** DirectoryReaderSync prototype. / DirectoryReaderSync 프로토타입. */
    private JsObject readerPrototype;
    /** FileWriterSync prototype. / FileWriterSync 프로토타입. */
    private JsObject writerPrototype;

    /** Associates synchronous bindings with the Worker realm's granted access. / 동기 바인딩을 Worker 렐름의 허용된 접근에 연결한다. */
    FileSystemSyncApi(WebApis api, FileSystemApi files, Access access) {
        this.api = api;
        this.files = files;
        this.access = access;
    }

    /** Installs the Worker global entry points and prototypes. / Worker 전역 진입점과 프로토타입을 설치한다. */
    void install() {
        JsRealm realm = api.realm();
        JsObject global = realm.getGlobalObject();
        method(global, "requestFileSystemSync", 2, "request");
        method(global, "resolveLocalFileSystemSyncURL", 1, "resolveUrl");
        global.defineBuiltin("webkitRequestFileSystemSync", global.get("requestFileSystemSync"));
        global.defineBuiltin("webkitResolveLocalFileSystemSyncURL", global.get("resolveLocalFileSystemSyncURL"));
        volumePrototype = Natives.defineClass(realm, global, "FileSystemSync", 0, null, null).prototype;
        Natives.getter(realm, volumePrototype, "name", this, "volumeName");
        getter(volumePrototype, "root", "volumeRoot");
        JsObject entry = Natives.defineClass(realm, global, "EntrySync", 0, null, null).prototype;
        Natives.getter(realm, entry, "name", this, "entryName");
        getter(entry, "fullPath", "fullPath");
        Natives.getter(realm, entry, "filesystem", this, "entryVolume");
        Natives.getter(realm, entry, "isFile", this, "isFile");
        Natives.getter(realm, entry, "isDirectory", this, "isDirectory");
        method(entry, "toURL", 0, "entryUrl");
        method(entry, "getMetadata", 0, "metadata");
        method(entry, "getParent", 0, "parent");
        method(entry, "remove", 0, "remove");
        method(entry, "copyTo", 1, "copy");
        method(entry, "moveTo", 1, "move");
        directoryPrototype = Natives.defineClass(realm, global, "DirectoryEntrySync", 0, entry, null).prototype;
        method(directoryPrototype, "getFile", 1, "getFile");
        method(directoryPrototype, "getDirectory", 1, "getDirectory");
        method(directoryPrototype, "createReader", 0, "createReader");
        method(directoryPrototype, "removeRecursively", 0, "removeRecursively");
        filePrototype = Natives.defineClass(realm, global, "FileEntrySync", 0, entry, null).prototype;
        method(filePrototype, "file", 0, "file");
        method(filePrototype, "createWriter", 0, "createWriter");
        readerPrototype = Natives.defineClass(realm, global, "DirectoryReaderSync", 0, null, null).prototype;
        method(readerPrototype, "readEntries", 0, "readEntries");
        writerPrototype = Natives.defineClass(realm, global, "FileWriterSync", 0, null, null).prototype;
        Natives.getter(realm, writerPrototype, "position", this, "writerPosition");
        Natives.getter(realm, writerPrototype, "length", this, "writerLength");
        method(writerPrototype, "seek", 1, "seek");
        method(writerPrototype, "write", 1, "write");
        method(writerPrototype, "truncate", 1, "truncate");
    }

    /** Defines a permission-checked synchronous operation. / 권한을 확인하는 동기 메서드를 정의한다. */
    private void method(JsObject prototype, String name, int length, String implementation) {
        prototype.defineData(name, checked(name, length, implementation), true, true, true);
    }

    /** Defines a permission-checked property that reads from the file system. / 파일 시스템을 읽으며 권한을 검사하는 속성을 정의한다. */
    private void getter(JsObject prototype, String name, String implementation) {
        prototype.defineAccessor(name, checked("get " + name, 0, implementation), null, true, true);
    }

    /** Adapts backend failures to script DOM exceptions after checking the live permission. / 실시간 권한을 검사한 뒤 저장소 오류를 스크립트 DOM 예외로 바꾼다. */
    private NativeFunction checked(String name, int length, String implementation) {
        JsRealm realm = api.realm();
        final NativeFunction operation = Natives.function(realm, name, length, this, implementation);
        return realm.newFunction(name, length, new NativeFunction.Call() {
            /** Executes the requested synchronous method without scheduling callbacks. / 콜백 예약 없이 요청한 동기 메서드를 실행한다. */
            public JsValue call(JsRealm realm, JsValue self, JsValue[] args) {
                files.requireAccess();
                try {
                    return Ops.call(operation, self, args);
                } catch (Failure problem) {
                    throw api.domError(problem.getName(), problem.getMessage());
                }
            }
        });
    }

    /** Returns the requested, origin-private volume. / 요청한 오리진 전용 볼륨을 반환한다. */
    JsValue request(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 2, "requestFileSystemSync", "LocalFileSystemSync");
        int type = (int) (Ops.toUint32(args[0]) & 0xffff);
        return volume(access.open(type, FileSystemApi.requestedSize(args[1])));
    }

    /** Resolves a virtual file system URL in the same origin. / 같은 오리진의 가상 파일 시스템 URL을 해석한다. */
    JsValue resolveUrl(JsValue self, JsValue[] args) {
        Natives.requireArgs(args, 1, "resolveLocalFileSystemSyncURL", "LocalFileSystemSync");
        return entry(files.resolve(Ops.toString(args[0])));
    }

    /** Returns the name of a synchronous volume. / 동기 볼륨의 이름을 반환한다. */
    JsValue volumeName(JsValue self, JsValue[] args) {
        Volume target = volumeTarget(self).volume;
        return Js.str(target.getOrigin().serialize() + ":" + FileSystemApi.typeName(target));
    }

    /** Returns a checked root directory of the synchronous volume. / 동기 볼륨의 검증한 루트 디렉터리를 반환한다. */
    JsValue volumeRoot(JsValue self, JsValue[] args) {
        SyncVolume target = volumeTarget(self);
        target.volume.getRoot();
        return target.root;
    }

    /** Returns the name of an entry. / 항목 이름을 반환한다. */
    JsValue entryName(JsValue self, JsValue[] args) {
        return Js.str(entryTarget(self).entry.getName());
    }

    /** Returns the virtual absolute path of an entry. / 항목의 가상 절대 경로를 반환한다. */
    JsValue fullPath(JsValue self, JsValue[] args) {
        return Js.str(entryTarget(self).entry.getFullPath());
    }

    /** Returns the virtual volume containing an entry. / 항목을 포함한 가상 볼륨을 반환한다. */
    JsValue entryVolume(JsValue self, JsValue[] args) {
        return entryTarget(self).volume;
    }

    /** Tests whether an entry is a file. / 항목이 파일인지 확인한다. */
    JsValue isFile(JsValue self, JsValue[] args) {
        return Js.bool(!entryTarget(self).entry.isDirectory());
    }

    /** Tests whether an entry is a directory. / 항목이 디렉터리인지 확인한다. */
    JsValue isDirectory(JsValue self, JsValue[] args) {
        return Js.bool(entryTarget(self).entry.isDirectory());
    }

    /** Returns an origin-bound virtual URL. / 오리진에 연결한 가상 URL을 반환한다. */
    JsValue entryUrl(JsValue self, JsValue[] args) {
        return Js.str(files.urlOf(entryTarget(self).entry));
    }

    /** Returns a detached metadata snapshot. / 분리 메타데이터 스냅샷을 반환한다. */
    JsValue metadata(JsValue self, JsValue[] args) {
        return files.metadataObject(entryTarget(self).entry);
    }

    /** Returns the containing directory. / 포함 디렉터리를 반환한다. */
    JsValue parent(JsValue self, JsValue[] args) {
        return entry(entryTarget(self).entry.getParent());
    }

    /** Removes the entry, rejecting a nonempty directory. / 비어 있지 않은 디렉터리를 거부하며 항목을 없앤다. */
    JsValue remove(JsValue self, JsValue[] args) {
        entryTarget(self).entry.remove(false);
        return Js.UNDEFINED;
    }

    /** Removes a directory and all of its descendants. / 디렉터리와 그 자손을 모두 없앤다. */
    JsValue removeRecursively(JsValue self, JsValue[] args) {
        directoryTarget(self).remove(true);
        return Js.UNDEFINED;
    }

    /** Copies the receiver to a destination directory. / 수신 항목을 대상 디렉터리로 복사한다. */
    JsValue copy(JsValue self, JsValue[] args) {
        return transfer(self, args, true);
    }

    /** Moves the receiver to a destination directory. / 수신 항목을 대상 디렉터리로 옮긴다. */
    JsValue move(JsValue self, JsValue[] args) {
        return transfer(self, args, false);
    }

    /** Copies or moves one synchronous entry with a new optional name. / 동기 항목 하나를 새 선택 이름으로 복사하거나 옮긴다. */
    private JsValue transfer(JsValue self, JsValue[] args, boolean copy) {
        Entry from = entryTarget(self).entry;
        Entry to = directoryTarget(Js.arg(args, 0));
        JsValue name = Js.arg(args, 1);
        return entry(from.transfer(to, name.isUndefined() ? null : Ops.toString(name), copy));
    }

    /** Obtains or creates a file. / 파일을 구하거나 만든다. */
    JsValue getFile(JsValue self, JsValue[] args) {
        return lookup(self, args, false);
    }

    /** Obtains or creates a directory. / 디렉터리를 구하거나 만든다. */
    JsValue getDirectory(JsValue self, JsValue[] args) {
        return lookup(self, args, true);
    }

    /** Looks up a path using synchronous directory options. / 동기 디렉터리 옵션으로 경로를 조회한다. */
    private JsValue lookup(JsValue self, JsValue[] args, boolean directory) {
        Entry base = directoryTarget(self);
        Natives.requireArgs(args, 1, directory ? "getDirectory" : "getFile", "DirectoryEntrySync");
        String path = Ops.toString(args[0]);
        FileSystemApi.Flags flags = new FileSystemApi.Flags(Js.arg(args, 1));
        return entry(base.lookup(path, directory, flags.create, flags.exclusive));
    }

    /** Creates a new reader over the directory's children. / 디렉터리 자식을 순회하는 새 리더를 만든다. */
    JsValue createReader(JsValue self, JsValue[] args) {
        return new SyncReader(readerPrototype, this, directoryTarget(self));
    }

    /** Returns the next batch from a synchronous directory reader. / 동기 디렉터리 리더에서 다음 묶음을 반환한다. */
    JsValue readEntries(JsValue self, JsValue[] args) {
        SyncReader target = Natives.self(self, SyncReader.class);
        if (target.owner != this) {
            throw JsException.typeError("Illegal invocation");
        }
        if (target.entries == null) {
            target.entries = target.directory.list();
        } else {
            target.directory.getModified();
        }
        int end = Math.min(target.entries.size(), target.position + BATCH);
        List<JsValue> result = new ArrayList<JsValue>(end - target.position);
        while (target.position < end) { // 묶음의 항목만 읽고 다음 시작 위치를 기록한다.
            result.add(entry(target.entries.get(target.position++)));
        }
        return api.realm().newArray(result);
    }

    /** Returns the detached current File snapshot. / 분리된 현재 File 스냅샷을 반환한다. */
    JsValue file(JsValue self, JsValue[] args) {
        return files.fileObject(fileTarget(self));
    }

    /** Creates a new synchronous writer for one live file. / 실시간 파일 하나의 새 동기 작성기를 만든다. */
    JsValue createWriter(JsValue self, JsValue[] args) {
        return new SyncWriter(writerPrototype, this, fileTarget(self));
    }

    /** Returns the writer's current byte position. / 작성기의 현재 바이트 위치를 반환한다. */
    JsValue writerPosition(JsValue self, JsValue[] args) {
        return Js.num(writer(self).position);
    }

    /** Returns the last file length observed by the writer. / 작성기가 마지막으로 관측한 파일 길이를 반환한다. */
    JsValue writerLength(JsValue self, JsValue[] args) {
        return Js.num(writer(self).length);
    }

    /** Clips the byte cursor to the current bounds of the file. / 바이트 커서를 현재 파일 범위 안으로 제한한다. */
    JsValue seek(JsValue self, JsValue[] args) {
        SyncWriter target = writer(self);
        Natives.requireArgs(args, 1, "seek", "FileWriterSync");
        long offset = (long) Ops.toNumber(args[0]);
        target.length = target.file.getSize();
        target.position = FileWriterApi.seekPosition(offset, target.length);
        return Js.UNDEFINED;
    }

    /** Writes the Blob immediately and updates the writer cursor. / Blob을 즉시 쓰고 작성기 커서를 갱신한다. */
    JsValue write(JsValue self, JsValue[] args) {
        SyncWriter target = writer(self);
        Natives.requireArgs(args, 1, "write", "FileWriterSync");
        BlobApi.BlobObject blob = Natives.self(args[0], BlobApi.BlobObject.class);
        if (blob.size() > FileSystemStore.VOLUME_BYTES) {
            throw api.domError("QuotaExceededError", "The Blob exceeds the file system volume limit");
        }
        try {
            target.position = target.file.writeAtCursor(target.position, blob.readBytes());
            target.length = target.file.getSize();
            target.position = Math.min(target.position, target.length);
            return Js.UNDEFINED;
        } catch (IOException unreadable) {
            throw api.domError("NotReadableError", "The Blob could not be read");
        }
    }

    /** Resizes a file immediately and clips the cursor if necessary. / 파일 크기를 즉시 바꾸고 필요한 경우 커서를 제한한다. */
    JsValue truncate(JsValue self, JsValue[] args) {
        SyncWriter target = writer(self);
        Natives.requireArgs(args, 1, "truncate", "FileWriterSync");
        long size = (long) Ops.toNumber(args[0]);
        target.file.truncate(size);
        target.length = size;
        target.position = Math.min(target.position, size);
        return Js.UNDEFINED;
    }

    /** Reuses a synchronous wrapper for the current realm's volume. / 현재 렐름 볼륨의 동기 래퍼를 재사용한다. */
    private SyncVolume volume(Volume value) {
        SyncVolume result = volumes.get(value);
        if (result == null) {
            result = new SyncVolume(volumePrototype, value);
            result.root = new SyncEntry(directoryPrototype, value.getRoot(), result);
            volumes.put(value, result);
        }
        return result;
    }

    /** Wraps a file or directory in its current realm's synchronous interface. / 파일이나 디렉터리를 현재 렐름의 동기 인터페이스로 감싼다. */
    private SyncEntry entry(Entry value) {
        SyncVolume owner = volume(value.getVolume());
        return value == owner.root.entry ? owner.root : new SyncEntry(value.isDirectory() ? directoryPrototype : filePrototype, value, owner);
    }

    /** Validates volume ownership of a receiver. / 수신자의 볼륨 소유 관계를 검증한다. */
    private SyncVolume volumeTarget(JsValue self) {
        SyncVolume target = Natives.self(self, SyncVolume.class);
        if (volumes.get(target.volume) != target) {
            throw api.domError("SecurityError", "The file system belongs to a different realm");
        }
        return target;
    }

    /** Checks that an entry wrapper belongs to this realm. / 항목 래퍼가 이 렐름에 속하는지 확인한다. */
    private SyncEntry entryTarget(JsValue self) {
        SyncEntry target = Natives.self(self, SyncEntry.class);
        volumeTarget(target.volume);
        return target;
    }

    /** Checks and returns a synchronous directory. / 동기 디렉터리인지 확인하고 반환한다. */
    private Entry directoryTarget(JsValue self) {
        Entry entry = entryTarget(self).entry;
        if (!entry.isDirectory()) {
            throw JsException.typeError("A DirectoryEntrySync is required");
        }
        return entry;
    }

    /** Checks and returns a synchronous file. / 동기 파일인지 확인하고 반환한다. */
    private Entry fileTarget(JsValue self) {
        Entry entry = entryTarget(self).entry;
        if (entry.isDirectory()) {
            throw JsException.typeError("A FileEntrySync is required");
        }
        return entry;
    }

    /** Checks and returns a writer belonging to the current realm. / 현재 렐름의 작성기인지 확인하고 반환한다. */
    private SyncWriter writer(JsValue self) {
        SyncWriter target = Natives.self(self, SyncWriter.class);
        if (target.owner != this) {
            throw JsException.typeError("Illegal invocation");
        }
        return target;
    }

    /** The synchronous volume wrapper. / 동기 볼륨 래퍼. */
    private static final class SyncVolume extends JsObject {
        /** Backing origin volume. / 실제 오리진 볼륨. */
        final Volume volume;
        /** Stable root wrapper. / 같은 루트 래퍼. */
        SyncEntry root;

        /** Wraps a volume. / 볼륨을 감싼다. */
        SyncVolume(JsObject prototype, Volume volume) {
            super(prototype);
            this.volume = volume;
        }
    }

    /** The synchronous file or directory wrapper. / 동기 파일 또는 디렉터리 래퍼. */
    private static final class SyncEntry extends JsObject {
        /** Backing live entry. / 실제 실시간 항목. */
        final Entry entry;
        /** Owning synchronous volume wrapper. / 소유 동기 볼륨 래퍼. */
        final SyncVolume volume;

        /** Wraps one entry. / 항목 하나를 감싼다. */
        SyncEntry(JsObject prototype, Entry entry, SyncVolume volume) {
            super(prototype);
            this.entry = entry;
            this.volume = volume;
        }
    }

    /** A synchronous directory reader. / 동기 디렉터리 리더. */
    private static final class SyncReader extends JsObject {
        /** Realm that created the reader. / 리더를 만든 렐름. */
        final FileSystemSyncApi owner;
        /** Backing directory. / 실제 디렉터리. */
        final Entry directory;
        /** Snapshot of directory children. / 디렉터리 자식 스냅샷. */
        List<Entry> entries;
        /** Next unread entry index. / 다음에 읽을 항목 인덱스. */
        int position;

        /** Creates a reader for one directory. / 디렉터리 하나의 리더를 만든다. */
        SyncReader(JsObject prototype, FileSystemSyncApi owner, Entry directory) {
            super(prototype);
            this.owner = owner;
            this.directory = directory;
        }
    }

    /** A synchronous file writer position and size. / 동기 파일 작성기의 위치 및 크기. */
    private static final class SyncWriter extends JsObject {
        /** Realm that created the writer. / 작성기를 만든 렐름. */
        final FileSystemSyncApi owner;
        /** Writable entry. / 쓸 수 있는 항목. */
        final Entry file;
        /** Offset of the next write. / 다음 쓰기 위치. */
        long position;
        /** Last observed file length. / 마지막으로 관측한 파일 길이. */
        long length;

        /** Creates the synchronous writer at offset zero. / 0번 위치에 동기 작성기를 만든다. */
        SyncWriter(JsObject prototype, FileSystemSyncApi owner, Entry file) {
            super(prototype);
            this.owner = owner;
            this.file = file;
            length = file.getSize();
        }
    }
}
