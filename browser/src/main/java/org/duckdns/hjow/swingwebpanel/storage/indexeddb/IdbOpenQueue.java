package org.duckdns.hjow.swingwebpanel.storage.indexeddb;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Set;

/** Serializes open and delete requests for one database name. / 데이터베이스 이름별 열기와 삭제 요청을 직렬화한다. */
public final class IdbOpenQueue {
    /** A callback that posts work without running script on the caller's thread. / 호출 스레드에서 스크립트를 실행하지 않고 작업을 예약하는 콜백. */
    public interface Task {
        /** Schedules the work in the receiving realm. / 수신 렐름에서 실행할 작업을 예약한다. */
        void post();
    }

    /** One live connection that can receive version change events. / 버전 변경 이벤트를 받을 수 있는 열린 연결 하나. */
    public interface Connection {
        /** Posts a version change notification, acknowledging delivery even if the realm has closed. / 버전 변경을 예약하고 렐름이 닫혀도 전달 처리를 완료한다. */
        void versionChange(long oldVersion, Long newVersion, Runnable delivered);
    }

    /** Requests in issue order, including the active request at the head. / 맨 앞의 활성 요청을 포함한 발행 순서별 요청. */
    private final Deque<Task> pending = new ArrayDeque<Task>();
    /** Connections still holding the database open. / 현재 데이터베이스를 열고 있는 연결. */
    private final Set<Connection> connections = new LinkedHashSet<Connection>();
    /** Connections whose version change tasks have yet to be acknowledged. / 버전 변경 작업의 전달 처리가 남은 연결. */
    private final Set<Connection> notifying = new LinkedHashSet<Connection>();
    /** Active request continuation after all connections close. / 모든 연결이 닫히면 실행할 활성 요청의 후속 작업. */
    private Task ready;
    /** Active request notification after the version change tasks run while connections remain open. / 버전 변경 작업 후 열린 연결이 남으면 알릴 활성 요청. */
    private Task blocked;

    /** Constructs an empty queue. / 빈 큐를 만든다. */
    public IdbOpenQueue() {
    }

    /** Schedules a request immediately if it is first. / 첫 요청이면 즉시 예약한다. */
    public synchronized void submit(Task task) {
        pending.addLast(task);
        if (pending.size() == 1) {
            task.post();
        }
    }

    /** Registers a connection while the active request still owns the queue. / 활성 요청이 큐를 소유하는 동안 연결을 등록한다. */
    public synchronized boolean connect(Task task, Connection connection) {
        return pending.peekFirst() == task && connections.add(connection);
    }

    /** Waits for current connections to receive their notifications and close. / 현재 연결이 변경 통지를 받고 닫힐 때까지 기다린다. */
    public synchronized void waitForConnections(final Task task, long oldVersion, Long newVersion, Task blocked, Task ready) {
        if (pending.peekFirst() != task) {
            return;
        }
        this.blocked = blocked;
        this.ready = ready;
        notifying.addAll(connections);
        for (final Connection connection : new ArrayList<Connection>(notifying)) { // 콜백이 즉시 연결을 닫아도 원본 집합의 반복을 유지한다.
            connection.versionChange(oldVersion, newVersion, new Runnable() {
                /** Marks this version change delivery finished. / 이 버전 변경의 전달 처리를 완료한다. */
                public void run() {
                    delivered(task, connection);
                }
            });
        }
        resume();
    }

    /** Releases the connection and checks the active version-change request. / 연결을 놓고 활성 버전 변경 요청의 진행 조건을 확인한다. */
    public synchronized void disconnect(Connection connection) {
        connections.remove(connection);
        notifying.remove(connection);
        resume();
    }

    /** Removes a completed or canceled request and schedules its successor. / 끝났거나 취소된 요청을 제거하고 다음 요청을 예약한다. */
    public synchronized void finish(Task task) {
        if (pending.peekFirst() != task) {
            pending.remove(task);
            return;
        }
        pending.removeFirst();
        notifying.clear();
        ready = null;
        blocked = null;
        Task next = pending.peekFirst();
        if (next != null) {
            next.post();
        }
    }

    /** Marks a version change notification delivered. / 버전 변경 알림 전달을 완료한다. */
    private synchronized void delivered(Task task, Connection connection) {
        if (pending.peekFirst() == task) {
            notifying.remove(connection);
            resume();
        }
    }

    /** Posts the blocked event at most once, or continues a request with no remaining connections. / 차단 이벤트를 한 번만 보내거나 열린 연결이 없으면 요청을 재개한다. */
    private void resume() {
        if (ready == null || !notifying.isEmpty()) {
            return;
        }
        if (connections.isEmpty()) {
            Task next = ready;
            ready = null;
            blocked = null;
            next.post();
        } else if (blocked != null) {
            Task event = blocked;
            blocked = null;
            event.post();
        }
    }
}
