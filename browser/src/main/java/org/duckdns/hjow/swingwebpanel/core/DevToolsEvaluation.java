package org.duckdns.hjow.swingwebpanel.core;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import org.duckdns.hjow.swingwebpanel.devtools.ConsoleValue;

/** Runs a console expression on the selected document's ordinary script queue. / 선택한 문서의 일반 스크립트 대기열에서 콘솔 식을 실행한다. */
public final class DevToolsEvaluation {
    /** Maximum input size accepted by the single-line console. / 한 줄 콘솔에서 받는 최대 입력 길이. */
    private static final int MAX_EXPRESSION = 8192;

    /** Receives the copied result on Swing's event dispatch thread. / Swing 이벤트 디스패치 스레드에서 복사한 결과를 받는다. */
    public interface Result {
        /** Delivers the result of a submitted expression. / 제출한 식의 결과를 전달한다.
         * @param value immutable console value or diagnostic / 불변 콘솔 값 또는 진단 설명 */
        void completed(ConsoleValue value);
    }

    /** A selectable current document that does not retain retired pages. / 해제된 페이지를 붙잡지 않는 선택 가능한 현재 문서. */
    public static final class Target {
        /** The top document containing the target. / 대상을 포함하는 최상위 문서. */
        private final WeakReference<HtmlPageDocument> root;
        /** Document selected at the time of enumeration. / 목록을 만들 때 선택된 문서. */
        private final WeakReference<HtmlPageDocument> selected;
        /** Optional frame holding the selected document. / 선택한 문서를 담는 선택적 프레임. */
        private final WeakReference<FrameContext> frame;
        /** Label shown in the console selector. / 콘솔의 선택에 표시하는 레이블. */
        private final String label;

        /** Captures a selected document without claiming ownership of it. / 문서 소유권 없이 선택할 문서를 복사한다.
         * @param root root document / 최상위 문서
         * @param selected target document / 대상 문서
         * @param frame enclosing frame, or null for the top document / 문서를 담은 프레임. 최상위 문서이면 null */
        private Target(HtmlPageDocument root, HtmlPageDocument selected, FrameContext frame) {
            this.root = new WeakReference<HtmlPageDocument>(root);
            this.selected = new WeakReference<HtmlPageDocument>(selected);
            this.frame = frame == null ? null : new WeakReference<FrameContext>(frame);
            String prefix = frame == null ? "Top" : "Frame " + frame.frameNumber;
            org.duckdns.hjow.swingwebpanel.dom.Document dom = selected.getDocument();
            label = dom == null ? prefix : prefix + "  " + dom.getUrl();
        }

        /** Checks whether another entry refers to the same live document. / 다른 항목이 같은 활성 문서를 가리키는지 확인한다.
         * @param other other selection / 비교할 선택
         * @return true for the same selectable document / 같은 선택 가능 문서이면 true */
        public boolean sameDocument(Target other) {
            return other != null && selected.get() != null && other.selected.get() == selected.get() && other.root.get() == root.get();
        }

        /** Returns the human-readable selection label. / 사람이 읽을 선택 레이블을 반환한다.
         * @return selector label / 선택기 레이블 */
        public String toString() {
            return label;
        }

        /** Checks that the document was selected from this session and remains current. / 이 세션에서 선택한 문서가 여전히 현재인지 확인한다.
         * @param session browser session / 브라우저 세션
         * @return active document or null / 활성 문서 또는 null */
        private HtmlPageDocument resolve(BrowserSession session) {
            HtmlPageDocument page = selected.get();
            if (page == null || session.getSnapshot().getDocument() != root.get() || page.getDocument() == null) {
                return null;
            }
            if (frame == null) {
                return page;
            }
            FrameContext context = frame.get();
            return context != null && context.page() == page ? page : null;
        }
    }

    /** Browser document queue that owns evaluation. / 평가를 소유하는 브라우저 문서 대기열. */
    private final BrowserSession session;

    /** Creates the evaluator for one browser component. / 브라우저 컴포넌트 하나의 평가기를 만든다.
     * @param session inspected session / 조사할 세션 */
    public DevToolsEvaluation(BrowserSession session) {
        this.session = session;
    }

    /** Lists the top-level document and committed frame documents in frame-tree order. / 최상위 문서와 확정된 프레임을 트리 순서로 나열한다.
     * @return available inspection targets / 조사할 수 있는 대상 */
    public List<Target> targets() {
        List<Target> list = new ArrayList<Target>();
        PageDocument current = session.getSnapshot().getDocument();
        if (current instanceof HtmlPageDocument) {
            HtmlPageDocument root = (HtmlPageDocument) current;
            list.add(new Target(root, root, null));
            addFrames(list, root, root);
        }
        return list;
    }

    /** Submits an expression on the current session's document queue. / 현재 세션의 문서 대기열에 식을 제출한다.
     * @param target selected current document or null / 선택한 현재 문서 또는 null
     * @param expression entered expression / 입력한 식
     * @param result completion callback / 완료 콜백 */
    public void evaluate(final Target target, final String expression, final Result result) {
        if (target == null) {
            deliver(result, ConsoleValue.message("Choose a document."));
            return;
        }
        if (expression.length() > MAX_EXPRESSION) {
            deliver(result, ConsoleValue.message("The expression exceeds 8192 characters."));
            return;
        }
        if (!session.submitDocumentTask(new Runnable() {
            /** Evaluates only against the captured document while it remains active. / 캡처한 문서가 활성 상태일 때만 식을 평가한다. */
            public void run() {
                HtmlPageDocument page = target.resolve(session);
                ConsoleValue value;
                if (page == null) {
                    value = ConsoleValue.message("The selected document has changed.");
                } else if (page.runtime() == null || !session.isJavascriptEnabled()) {
                    value = ConsoleValue.message("JavaScript is unavailable in this document.");
                } else {
                    value = page.runtime().scripts().evaluateForConsole(expression);
                    if (target.resolve(session) != page) {
                        value = ConsoleValue.message("The selected document has changed.");
                    }
                }
                deliver(result, value);
            }
        })) {
            deliver(result, ConsoleValue.message("The browser has been disposed."));
        }
    }

    /** Walks the committed frame tree using copies of each child list. / 각 하위 목록의 복사본을 사용해 확정 프레임 트리를 순회한다.
     * @param result collected documents / 모은 문서
     * @param root top document / 최상위 문서
     * @param parent parent document / 부모 문서 */
    private static void addFrames(List<Target> result, HtmlPageDocument root, HtmlPageDocument parent) {
        PagePresentation presentation = parent.getPresentation();
        FrameSet frames = presentation == null ? null : presentation.frameSet();
        if (frames != null) {
            // 확정된 각 하위 프레임의 문서와 그 안의 자식 프레임을 순서대로 가져온다.
            for (FrameContext frame : frames.contexts()) {
                HtmlPageDocument document = frame.page();
                if (document != null) {
                    result.add(new Target(root, document, frame));
                    addFrames(result, root, document);
                }
            }
        }
    }

    /** Delivers the immutable result on the Swing queue. / Swing 대기열에서 불변 결과를 전달한다.
     * @param result destination callback / 결과를 받을 콜백
     * @param value evaluation result / 평가 결과 */
    private static void deliver(final Result result, final ConsoleValue value) {
        SwingUtilities.invokeLater(new Runnable() {
            /** Delivers the result to the developer view. / 개발자 화면에 결과를 전달한다. */
            public void run() {
                result.completed(value);
            }
        });
    }
}
