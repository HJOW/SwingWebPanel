package org.duckdns.hjow.swingwebpanel.storage;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.net.Origin;

/** Per-component virtual file system with origin and storage type boundaries. / 오리진과 저장 유형의 경계를 가진 컴포넌트별 가상 파일 시스템. */
public final class FileSystemStore {
    /** Temporary storage type. / 임시 저장 유형. */
    public static final int TEMPORARY = 0;
    /** Persistent storage type. / 영속 저장 유형. */
    public static final int PERSISTENT = 1;
    /** Maximum bytes in an origin's storage type. / 오리진 저장 유형별 최대 바이트 수. */
    public static final int VOLUME_BYTES = 16 * 1024 * 1024;
    /** Maximum file bytes across the component. / 컴포넌트 전체의 최대 파일 바이트 수. */
    private static final int TOTAL_BYTES = 64 * 1024 * 1024;
    /** Maximum number of entries including roots across the component. / 루트를 포함한 컴포넌트 전체의 최대 항목 수. */
    private static final int MAX_ENTRIES = 16384;
    /** Maximum directory nesting. / 디렉터리 최대 중첩 깊이. */
    private static final int MAX_DEPTH = 128;
    /** Maximum UTF-16 length of an input path. / 경로 입력의 최대 UTF-16 길이. */
    private static final int MAX_PATH = 4096;
    /** Maximum UTF-16 length of any individual entry name. / 항목 이름의 최대 UTF-16 길이. */
    private static final int MAX_NAME = 255;
    /** Shared content of an empty file. / 빈 파일의 공유 내용. */
    private static final byte[] EMPTY = new byte[0];

    /** Volumes partitioned by origin. / 오리진으로 분리한 볼륨. */
    private final Map<Origin, Volume[]> origins = new HashMap<Origin, Volume[]>();
    /** Host access setting, checked under the same lock as file operations. / 파일 동작과 같은 잠금 안에서 확인하는 호스트 설정. */
    private boolean enabled;
    /** Generation invalidating references after clearing the store. / 가상 저장소를 정리한 뒤 기존 참조를 무효화하는 세대 번호. */
    private long generation;
    /** File data bytes in all volumes. / 모든 볼륨의 파일 데이터 바이트 수. */
    private long bytes;
    /** Entries in all volumes including roots. / 루트를 포함한 모든 볼륨의 항목 수. */
    private int entries;

    /** Creates an empty and initially disabled store. / 처음에는 꺼져 있는 빈 저장소를 만든다. */
    public FileSystemStore() {
    }

    /** Changes access under the same lock as storage operations. / 저장소 동작과 같은 잠금으로 사용 권한을 변경한다. */
    public synchronized void setEnabled(boolean value) {
        enabled = value;
    }

    /** Returns the current host setting. / 현재 호스트 설정을 반환한다. */
    public synchronized boolean isEnabled() {
        return enabled;
    }

    /** Invalidates every volume reference and reclaims its data without changing the grant. / 권한 설정을 유지하고 볼륨 참조 및 데이터를 정리한다. */
    public synchronized void clear() {
        generation++;
        for (Volume[] types : origins.values()) { // 오래된 참조가 남아 있어도 닫힌 볼륨의 파일 내용을 해제한다.
            for (Volume volume : types) { // 생성한 저장 유형별 루트를 비운다.
                if (volume != null) {
                    volume.root.discard();
                }
            }
        }
        origins.clear();
        entries = 0;
        bytes = 0;
    }

    /** Returns an origin-bound access handle for the store's current generation. / 저장소의 현재 세대에 대해 오리진과 연결한 접근 핸들을 반환한다. */
    public synchronized Access access(Origin origin) {
        return new Access(this, origin);
    }

    /** Opens the specified origin's volume and checks the requested capacity. / 지정한 오리진의 볼륨을 열고 요청 용량을 확인한다. */
    private Volume open(Origin origin, int type, long requestedBytes) {
        if (origin == null || origin.isOpaque()) { // 오리진을 확인할 수 없는 환경에 저장공간을 할당하지 않는다.
            throw error("SecurityError", "The file system requires a non-opaque origin");
        }
        if (type != TEMPORARY && type != PERSISTENT || requestedBytes < 0) {
            throw error("InvalidModificationError", "Invalid file system type or capacity");
        }
        if (requestedBytes > VOLUME_BYTES) {
            throw error("QuotaExceededError", "The requested size exceeds the volume limit");
        }
        Volume[] types = origins.get(origin);
        if (types != null && types[type] != null) {
            return types[type];
        }
        if (entries >= MAX_ENTRIES) {
            throw error("QuotaExceededError", "The component cannot allocate another file system root");
        }
        if (types == null) {
            types = new Volume[2];
            origins.put(origin, types);
        }
        Volume volume = new Volume(this, origin, type);
        types[type] = volume;
        entries++;
        return volume;
    }

    /** Rejects operations after host revocation. / 호스트 권한이 해제된 뒤의 동작을 거부한다. */
    private void requireEnabled() {
        if (!enabled) {
            throw error("SecurityError", "The host has disabled the FileSystem API");
        }
    }

    /** Rejects revoked access and handles created before the latest clean. / 해제된 권한과 마지막 초기화 전에 만든 핸들의 동작을 거부한다. */
    private void requireGeneration(long expected) {
        requireEnabled();
        if (expected != generation) {
            throw error("NotFoundError", "The file system was cleared");
        }
    }

    /** Creates a named file system failure for the JavaScript callback layer. / 자바스크립트 콜백 계층에 전달할 파일 시스템 오류를 만든다. */
    private static Failure error(String name, String message) {
        return new Failure(name, message);
    }

    /** Keeps a script environment's file system operations within its origin and store generation. / 스크립트 환경의 파일 시스템 작업을 자체 오리진과 저장소 세대 안으로 제한한다. */
    public static final class Access {
        /** Store of this environment. / 이 환경의 파일 저장소. */
        private final FileSystemStore store;
        /** Origin for all volumes opened through this access handle. / 이 접근 핸들로 여는 모든 볼륨의 오리진. */
        private final Origin origin;
        /** Store generation that issued this access handle. / 이 접근 핸들을 발급한 저장소 세대. */
        private final long generation;

        /** Binds an access handle to a store and its origin. / 접근 핸들을 저장소와 오리진에 연결한다. */
        private Access(FileSystemStore store, Origin origin) {
            this.store = store;
            this.origin = origin;
            generation = store.generation;
        }

        /** Opens a volume for the bound origin under the current host grant. / 현재 호스트 권한으로 연결한 오리진의 볼륨을 연다. */
        public Volume open(int type, long requestedBytes) {
            synchronized (store) {
                store.requireGeneration(generation);
                return store.open(origin, type, requestedBytes);
            }
        }
    }

    /** A virtual file system operation failure with its browser error name. / 브라우저 오류 이름이 붙은 가상 파일 시스템 작업 오류. */
    public static final class Failure extends RuntimeException {
        /** Serialization version. / 직렬화 버전. */
        private static final long serialVersionUID = 1L;
        /** Browser-facing error name. / 브라우저에 노출하는 오류 이름. */
        private final String name;

        /** Records the browser-facing failure information. / 브라우저에 노출할 오류 정보를 보관한다. */
        private Failure(String name, String message) {
            super(message);
            this.name = name;
        }

        /** Returns the browser-facing error name. / 브라우저에 노출하는 오류 이름을 반환한다. */
        public String getName() {
            return name;
        }
    }

    /** A single, detached view of an entry's name, modification time and size. / 항목 이름·수정 시각·크기의 한 번에 분리한 스냅샷. */
    public static final class Snapshot {
        /** Name at the time of the snapshot. / 스냅샷 시점의 이름. */
        public final String name;
        /** Modification time at the time of the snapshot. / 스냅샷 시점의 수정 시각. */
        public final long modified;
        /** File size, or zero for a directory. / 파일 크기. 디렉터리이면 0. */
        public final int size;
        /** Detached file contents if requested, or null for metadata alone. / 요청한 경우 분리한 파일 내용. 메타데이터만 요청하면 null. */
        public final byte[] data;

        /** Captures an entry's consistent state while its volume is locked. / 볼륨 잠금 중 항목 상태를 일관되게 기록한다. */
        private Snapshot(Entry entry, boolean contents) {
            name = entry.name;
            modified = entry.modified;
            size = entry.isDirectory() ? 0 : entry.data.length;
            data = contents ? entry.data.clone() : null;
        }
    }

    /** One virtual file system for a single origin and storage type. / 한 오리진과 저장 유형에 대응하는 가상 파일 시스템. */
    public static final class Volume {
        /** Store serializing all operations. / 모든 동작을 직렬화하는 저장소. */
        private final FileSystemStore store;
        /** Owner origin. / 소유 오리진. */
        private final Origin origin;
        /** Temporary or persistent storage type. / 임시 또는 영속 저장 유형. */
        private final int type;
        /** Store generation in which the volume was opened. / 볼륨을 처음 연 저장소 세대. */
        private final long generation;
        /** The root directory. / 루트 디렉터리. */
        private final Entry root;
        /** Bytes occupied by the volume's files. / 볼륨의 파일이 차지하는 바이트 수. */
        private long bytes;

        /** Creates a new volume with an empty root directory. / 빈 루트 디렉터리를 가진 새 볼륨을 만든다. */
        private Volume(FileSystemStore store, Origin origin, int type) {
            this.store = store;
            this.origin = origin;
            this.type = type;
            this.generation = store.generation;
            root = new Entry(this, null, "", true);
        }

        /** Returns the origin of this volume. / 이 볼륨의 오리진을 반환한다. */
        public Origin getOrigin() {
            return origin;
        }

        /** Returns the legacy storage type number. / 레거시 저장 유형 번호를 반환한다. */
        public int getType() {
            return type;
        }

        /** Returns a checked reference to the root directory. / 검증한 루트 디렉터리 참조를 반환한다. */
        public Entry getRoot() {
            synchronized (store) {
                requireCurrent();
                return root;
            }
        }

        /** Checks that this volume still belongs to the active store. / 이 볼륨이 현재 활성 저장소에 속하는지 확인한다. */
        private void requireCurrent() {
            store.requireGeneration(generation);
        }

        /** Checks changes in bytes and entries before publishing a mutation. / 변경을 반영하기 전에 파일 바이트와 항목 수 증가를 검증한다. */
        private void checkCapacity(long byteDelta, int entryDelta) {
            if (bytes + byteDelta > VOLUME_BYTES || store.bytes + byteDelta > TOTAL_BYTES || store.entries + entryDelta > MAX_ENTRIES) {
                throw error("QuotaExceededError", "The virtual file system limit was exceeded");
            }
        }

        /** Accounts for a committed file system mutation. / 확정한 파일 시스템 변경을 사용량에 반영한다. */
        private void account(long byteDelta, int entryDelta) {
            bytes += byteDelta;
            store.bytes += byteDelta;
            store.entries += entryDelta;
        }
    }

    /** A live virtual file or directory reference. / 실시간 가상 파일 또는 디렉터리 참조. */
    public static final class Entry {
        /** The volume that owns this entry. / 항목을 소유한 볼륨. */
        private final Volume volume;
        /** Children, or null for a file. / 하위 항목. 파일이면 null. */
        private final Map<String, Entry> children;
        /** Parent directory, or null at a root or unlinked subtree. / 상위 디렉터리. 루트 또는 분리된 트리에서는 null. */
        private Entry parent;
        /** Current name within the containing directory. / 포함한 디렉터리 안에서의 현재 이름. */
        private String name;
        /** Internal immutable bytes, or null if this is a directory. / 내부에서 불변인 바이트. 디렉터리면 null. */
        private byte[] data;
        /** Last change time in milliseconds from the epoch. / 에포크 이후 밀리초로 나타낸 마지막 변경 시각. */
        private long modified = System.currentTimeMillis();

        /** Creates a node in the owning volume. / 소유 볼륨에서 노드를 만든다. */
        private Entry(Volume volume, Entry parent, String name, boolean directory) {
            this.volume = volume;
            this.parent = parent;
            this.name = name;
            children = directory ? new LinkedHashMap<String, Entry>() : null;
            data = directory ? null : EMPTY;
        }

        /** Returns this entry's volume. / 이 항목의 볼륨을 반환한다. */
        public Volume getVolume() {
            return volume;
        }

        /** Tells whether this entry represents a directory. / 이 항목이 디렉터리인지 반환한다. */
        public boolean isDirectory() {
            return children != null;
        }

        /** Returns the current directory entry name. / 디렉터리 항목의 현재 이름을 반환한다. */
        public String getName() {
            synchronized (volume.store) {
                return name;
            }
        }

        /** Returns an absolute virtual path, beginning with a slash. / 슬래시로 시작하는 가상 절대 경로를 반환한다. */
        public String getFullPath() {
            synchronized (volume.store) {
                requireLinked();
                StringBuilder result = new StringBuilder();
                for (String segment : segments(this)) { // 최상위 디렉터리부터 이름을 붙인다.
                    result.append('/').append(segment);
                }
                return result.length() == 0 ? "/" : result.toString();
            }
        }

        /** Returns the live parent directory, or this root directory. / 실시간 상위 디렉터리를 반환한다. 루트는 자신을 반환한다. */
        public Entry getParent() {
            synchronized (volume.store) {
                requireLinked();
                return parent == null ? this : parent;
            }
        }

        /** Returns a snapshot of a directory's current entries. / 디렉터리의 현재 항목 스냅샷을 반환한다. */
        public List<Entry> list() {
            synchronized (volume.store) {
                requireLinked();
                requireDirectory(true);
                return new ArrayList<Entry>(children.values());
            }
        }

        /** Obtains an entry at a path without allocating missing intermediate directories. / 중간 디렉터리를 만들지 않고 경로의 항목을 구한다. */
        public Entry lookup(String path, boolean directory, boolean create, boolean exclusive) {
            synchronized (volume.store) {
                requireLinked();
                requireDirectory(true);
                List<String> names = normalize(this, path);
                Entry current = volume.root;
                for (int index = 0; index < names.size(); index++) { // 루트에서 정규화한 경로를 각 단계별로 찾는다.
                    current.requireDirectory(true);
                    String segment = names.get(index);
                    Entry child = current.children.get(segment);
                    if (child == null) {
                        if (!create || index != names.size() - 1) {
                            throw error("NotFoundError", "The entry or its containing directory does not exist");
                        }
                        volume.checkCapacity(0, 1);
                        child = new Entry(volume, current, segment, directory);
                        current.children.put(segment, child);
                        current.touch();
                        volume.account(0, 1);
                        return child;
                    }
                    current = child;
                }
                current.requireDirectory(directory);
                if (create && exclusive) {
                    throw error("PathExistsError", "The entry already exists");
                }
                return current;
            }
        }

        /** Gets the current last modification time. / 현재 마지막 수정 시각을 구한다. */
        public long getModified() {
            synchronized (volume.store) {
                requireLinked();
                return modified;
            }
        }

        /** Gets the current file size, or zero for a directory. / 현재 파일 크기를 구한다. 디렉터리는 0을 반환한다. */
        public int getSize() {
            synchronized (volume.store) {
                requireLinked();
                return isDirectory() ? 0 : data.length;
            }
        }

        /** Reads a copy of the current file bytes. / 현재 파일 바이트의 복사본을 읽는다. */
        public byte[] read() {
            synchronized (volume.store) {
                requireLinked();
                requireDirectory(false);
                return data.clone();
            }
        }

        /** Takes a consistent snapshot, optionally copying the file bytes. / 일관된 스냅샷을 만들고 필요하면 파일 바이트도 복사한다. */
        public Snapshot snapshot(boolean contents) {
            synchronized (volume.store) {
                requireLinked();
                if (contents) {
                    requireDirectory(false);
                }
                return new Snapshot(this, contents);
            }
        }

        /** Writes bytes at an offset and fills any new gap with zeroes. / 지정한 위치에 쓰고 생기는 간격을 0으로 채운다. */
        public void write(long at, byte[] value) {
            synchronized (volume.store) {
                requireLinked();
                requireDirectory(false);
                if (at < 0 || value == null) {
                    throw error("InvalidModificationError", "Invalid file write");
                }
                if (at > VOLUME_BYTES || value.length > VOLUME_BYTES - at) {
                    throw error("QuotaExceededError", "The file would exceed the volume limit");
                }
                int size = Math.max(data.length, (int) at + value.length);
                volume.checkCapacity(size - data.length, 0);
                byte[] replacement = Arrays.copyOf(data, size);
                System.arraycopy(value, 0, replacement, (int) at, value.length);
                replaceData(replacement);
            }
        }

        /** Writes at a cursor clipped to the current file size and returns the next cursor. / 현재 파일 크기 안으로 제한한 커서에 쓰고 다음 커서를 반환한다. */
        public long writeAtCursor(long at, byte[] value) {
            synchronized (volume.store) {
                requireLinked();
                requireDirectory(false);
                long cursor = Math.min(at, data.length);
                write(cursor, value);
                return cursor + value.length;
            }
        }

        /** Shortens a file or extends it by adding zero bytes. / 파일을 줄이거나 0 바이트로 늘린다. */
        public void truncate(long size) {
            synchronized (volume.store) {
                requireLinked();
                requireDirectory(false);
                if (size < 0) {
                    throw error("InvalidModificationError", "A file size must be nonnegative");
                }
                if (size > VOLUME_BYTES) {
                    throw error("QuotaExceededError", "The file would exceed the volume limit");
                }
                volume.checkCapacity(size - data.length, 0);
                replaceData(Arrays.copyOf(data, (int) size));
            }
        }

        /** Removes a file or directory, optionally including its descendants. / 파일 또는 디렉터리를 제거하며 필요하면 자손도 제거한다. */
        public void remove(boolean recursive) {
            synchronized (volume.store) {
                requireLinked();
                if (parent == null || isDirectory() && !recursive && !children.isEmpty()) {
                    throw error("InvalidModificationError", "The root or a nonempty directory cannot be removed this way");
                }
                usage(this, true).removeFrom(volume);
                unlink();
                discard();
            }
        }

        /** Moves or copies an entry to a directory in the same volume. / 같은 볼륨의 디렉터리로 항목을 이동 또는 복사한다. */
        public Entry transfer(Entry target, String newName, boolean copy) {
            synchronized (volume.store) {
                requireLinked();
                if (target == null || target.volume != volume || parent == null) {
                    throw error("InvalidModificationError", "File system roots and cross-volume transfers are unsupported");
                }
                target.requireLinked();
                target.requireDirectory(true);
                String nameToUse = newName == null ? name : newName;
                validateName(nameToUse);
                int targetDepth = 0;
                for (Entry ancestor = target; ancestor != null; ancestor = ancestor.parent) { // 자기 하위로 옮겨 순환하는 경우를 차단한다.
                    if (ancestor == this) {
                        throw error("InvalidModificationError", "The destination is inside the source directory");
                    }
                    targetDepth++;
                }
                Entry existing = target.children.get(nameToUse);
                if (existing == this || existing != null && (existing.isDirectory() != isDirectory()
                        || existing.isDirectory() && !existing.children.isEmpty())) { // 같은 항목과 호환되지 않는 목적지는 변경하지 않는다.
                    throw error("InvalidModificationError", "The destination cannot be replaced");
                }
                Usage incoming = usage(this, true);
                Usage replaced = existing == null ? new Usage() : usage(existing, false);
                if (targetDepth + incoming.depth > MAX_DEPTH) {
                    throw error("QuotaExceededError", "The destination exceeds the nesting limit");
                }
                long byteDelta = (copy ? incoming.bytes : 0) - replaced.bytes;
                int entryDelta = (copy ? incoming.entries : 0) - replaced.entries;
                volume.checkCapacity(byteDelta, entryDelta);
                Entry result = copy ? duplicate(target, nameToUse) : this;
                if (existing != null) {
                    existing.unlink();
                    existing.discard();
                }
                if (!copy) {
                    unlink();
                    parent = target;
                    name = nameToUse;
                }
                target.children.put(nameToUse, result);
                target.touch();
                volume.account(byteDelta, entryDelta);
                return result;
            }
        }

        /** Checks that the handle remains linked to the current root. / 핸들이 현재 루트에 계속 연결되었는지 확인한다. */
        private void requireLinked() {
            volume.requireCurrent();
            Entry ancestor = this;
            while (ancestor.parent != null) { // 삭제한 상위 디렉터리의 기존 핸들도 가상 루트에 도달하지 못한다.
                ancestor = ancestor.parent;
            }
            if (ancestor != volume.root) {
                throw error("NotFoundError", "The entry no longer exists");
            }
        }

        /** Checks the expected file or directory kind. / 요구한 파일 또는 디렉터리 종류를 확인한다. */
        private void requireDirectory(boolean expected) {
            if (isDirectory() != expected) {
                throw error("TypeMismatchError", expected ? "A directory is required" : "A file is required");
            }
        }

        /** Records the modification time of this node. / 노드 수정 시각을 기록한다. */
        private void touch() {
            modified = System.currentTimeMillis();
        }

        /** Commits checked replacement contents and updates its time and usage. / 확인된 교체 내용을 반영하고 수정 시각과 사용량을 갱신한다. */
        private void replaceData(byte[] replacement) {
            volume.account(replacement.length - data.length, 0);
            data = replacement;
            touch();
        }

        /** Detaches this node and its tree from the parent. / 노드와 하위 트리를 상위 디렉터리에서 분리한다. */
        private void unlink() {
            parent.children.remove(name);
            parent.touch();
            parent = null;
        }

        /** Releases file data below an unlinked node or a cleared volume root. / 분리한 노드 또는 정리한 볼륨 루트의 파일 데이터를 해제한다. */
        private void discard() {
            if (isDirectory()) {
                for (Entry child : children.values()) { // 기존 참조가 남을 수 있으므로 하위 파일 내용도 비운다.
                    child.parent = null;
                    child.discard();
                }
                children.clear();
            } else {
                data = EMPTY;
            }
        }

        /** Creates a new subtree with immutable file data shared until the next write. / 다음 쓰기까지 불변 파일 데이터를 공유하는 새 하위 트리를 만든다. */
        private Entry duplicate(Entry target, String targetName) {
            Entry result = new Entry(volume, target, targetName, isDirectory());
            result.data = data;
            result.modified = modified;
            if (isDirectory()) {
                for (Entry child : children.values()) { // 각 자손을 새 디렉터리의 항목으로 복제한다.
                    result.children.put(child.name, child.duplicate(result, child.name));
                }
            }
            return result;
        }
    }

    /** Records the bytes, entry count and nesting of a subtree. / 하위 트리의 바이트, 항목 수와 중첩 깊이. */
    private static final class Usage {
        /** Bytes held by all files in the subtree. / 하위 트리의 모든 파일 바이트 수. */
        long bytes;
        /** Entries in the subtree. / 하위 트리의 항목 수. */
        int entries;
        /** Maximum depth below the subtree root. / 하위 트리 루트 아래의 최대 깊이. */
        int depth;

        /** Removes the measured usage from a volume. / 측정한 사용량을 볼륨에서 뺀다. */
        void removeFrom(Volume volume) {
            volume.account(-bytes, -entries);
        }
    }

    /** Measures a subtree before a change. / 변경 전에 하위 트리 사용량을 측정한다. */
    private static Usage usage(Entry entry, boolean recursive) {
        Usage result = new Usage();
        result.entries = 1;
        if (entry.isDirectory()) {
            if (recursive) {
                for (Entry child : entry.children.values()) { // 용량, 항목 수, 깊이를 한 번에 센다.
                    Usage nested = usage(child, true);
                    result.bytes += nested.bytes;
                    result.entries += nested.entries;
                    result.depth = Math.max(result.depth, nested.depth + 1);
                }
            }
        } else {
            result.bytes = entry.data.length;
        }
        return result;
    }

    /** Lists names from the volume root to an entry. / 볼륨 루트부터 항목까지의 이름을 순서대로 모은다. */
    private static List<String> segments(Entry entry) {
        List<String> result = new ArrayList<String>();
        for (Entry current = entry; current.parent != null; current = current.parent) { // 부모 관계를 역순으로 따라간다.
            result.add(0, current.name);
        }
        return result;
    }

    /** Converts a relative or absolute virtual path to names within its own volume. / 가상 상대·절대 경로를 자체 볼륨 안의 이름으로 정규화한다. */
    private static List<String> normalize(Entry base, String path) {
        if (path == null || path.length() > MAX_PATH) {
            throw error("EncodingError", "Invalid virtual path");
        }
        List<String> names = path.startsWith("/") ? new ArrayList<String>() : segments(base);
        for (String segment : path.split("/", -1)) { // 슬래시와 점 조각을 처리하고 볼륨 밖으로 나가는지 검사한다.
            if (segment.length() == 0 || ".".equals(segment)) {
                continue;
            }
            if ("..".equals(segment)) {
                if (names.isEmpty()) {
                    throw error("SecurityError", "A path cannot escape the file system root");
                }
                names.remove(names.size() - 1);
            } else {
                validateName(segment);
                names.add(segment);
                if (names.size() > MAX_DEPTH) {
                    throw error("QuotaExceededError", "The path exceeds the nesting limit");
                }
            }
        }
        return names;
    }

    /** Accepts a single legal virtual file name. / 유효한 가상 파일 이름 하나를 받는다. */
    private static void validateName(String name) {
        if (name.length() == 0 || name.length() > MAX_NAME || name.indexOf('/') >= 0 || name.indexOf('\0') >= 0
                || ".".equals(name) || "..".equals(name)) {
            throw error("EncodingError", "Invalid file or directory name");
        }
    }
}
