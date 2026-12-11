package org.duckdns.hjow.swingwebpanel.dom.html;

import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;

/** Legacy HTML marquee element with independent playback state and reflected numeric attributes.
 * 독립 재생 상태와 반영 숫자 속성이 있는 이전 HTML marquee 요소. */
public final class HtmlMarqueeElement extends HtmlGenericElement {
    /** Default distance per frame in CSS pixels. / 프레임 하나의 기본 이동 거리(CSS 픽셀). */
    private static final int DEFAULT_AMOUNT = 6;
    /** Default interval in milliseconds. / 기본 간격(밀리초). */
    private static final int DEFAULT_DELAY = 85;
    /** Shortest frame interval without truespeed. / truespeed가 없을 때 프레임의 최소 간격. */
    private static final int MINIMUM_DELAY = 60;
    /** The rendering state initially allows motion, even before insertion. / 처음에는 삽입 전에도 움직일 수 있는 렌더링 상태. */
    private boolean turnedOn = true;

    /** Creates the HTML interface implementation with default playback state.
     * 기본 재생 상태로 HTML 인터페이스 구현을 만든다.
     * @param document owner document / 소유 문서
     * @param prefix namespace prefix or null / 네임스페이스 접두사 또는 null
     * @param name the local name / 로컬 이름 */
    HtmlMarqueeElement(Document document, String prefix, String name) {
        super(document, Namespaces.HTML, prefix, name);
    }

    /** Turns on movement at the existing playback position. / 보관한 재생 위치에서 움직임을 켠다. */
    public void start() {
        setTurnedOn(true);
    }

    /** Turns off movement without changing content attributes. / 콘텐츠 속성을 바꾸지 않고 움직임을 끈다. */
    public void stop() {
        setTurnedOn(false);
    }

    /** Updates independent playback state and wakes the connected presentation on a change.
     * 독립 재생 상태를 갱신하고 값이 바뀌면 연결된 표시 계층을 깨운다.
     * @param enabled whether to animate / 움직이게 할지 여부 */
    private void setTurnedOn(boolean enabled) {
        if (turnedOn == enabled) {
            return;
        }
        turnedOn = enabled;
        if (isConnected()) {
            getOwnerDocument().marqueePlaybackChanged();
        }
    }

    /** Returns the motion state independently of visibility. / 가시성과 관계없이 움직임 상태를 반환한다.
     * @return true when turned on / 움직임을 켰으면 true */
    public boolean isTurnedOn() {
        return turnedOn;
    }

    /** Returns the loop count, using minus one for an unbounded count. / 반복 횟수를 반환하며 제한이 없으면 -1을 사용한다.
     * @return reflected loop count / 반영한 반복 횟수 */
    public int getLoop() {
        Long value = HtmlText.parseInteger(getAttribute("loop"));
        return value == null || value.longValue() < 1 || value.longValue() > Integer.MAX_VALUE ? -1 : value.intValue();
    }

    /** Changes the content attribute for a positive count or minus one. / 양의 횟수 또는 -1을 콘텐츠 속성에 반영한다.
     * @param value Web IDL signed long / Web IDL 부호 있는 long */
    public void setLoop(int value) {
        // 0이나 -1보다 작은 값 및 현재 횟수와 같은 값은 원문 속성을 보존한다.
        if ((value > 0 || value == -1) && value != getLoop()) {
            setAttribute("loop", Integer.toString(value));
        }
    }

    /** Returns the reflected CSS pixels moved per frame. / 프레임당 이동할 CSS 픽셀을 반영해 반환한다.
     * @return scroll amount / 이동 거리 */
    public int getScrollAmount() {
        return readUnsigned("scrollamount", DEFAULT_AMOUNT);
    }

    /** Reflects the supplied scroll amount. / 전달한 이동 거리를 반영한다.
     * @param value bits of the Web IDL unsigned long / Web IDL 부호 없는 long의 비트 */
    public void setScrollAmount(int value) {
        writeUnsigned("scrollamount", value, DEFAULT_AMOUNT);
    }

    /** Returns the reflected delay, before applying truespeed. / truespeed를 적용하기 전의 반영 지연 값을 반환한다.
     * @return milliseconds between frames before clamping / 최소값 보정 이전의 프레임 간격 밀리초 */
    public int getScrollDelay() {
        return readUnsigned("scrolldelay", DEFAULT_DELAY);
    }

    /** Reflects the supplied scroll delay. / 전달한 이동 지연을 반영한다.
     * @param value bits of the Web IDL unsigned long / Web IDL 부호 없는 long의 비트 */
    public void setScrollDelay(int value) {
        writeUnsigned("scrolldelay", value, DEFAULT_DELAY);
    }

    /** Returns the effective timing used to schedule marquee frames. / marquee 프레임 예약에 사용할 실효 간격을 반환한다.
     * @return delay in milliseconds / 지연 밀리초 */
    public int getScrollInterval() {
        int delay = getScrollDelay();
        return hasAttribute("truespeed") ? delay : Math.max(MINIMUM_DELAY, delay);
    }

    /** Returns the reflected horizontal space. / 반영한 가로 여백을 반환한다.
     * @return horizontal space / 가로 여백 */
    public int getHspace() {
        return readUnsigned("hspace", 0);
    }

    /** Reflects the supplied horizontal space. / 전달한 가로 여백을 반영한다.
     * @param value bits of the Web IDL unsigned long / Web IDL 부호 없는 long의 비트 */
    public void setHspace(int value) {
        writeUnsigned("hspace", value, 0);
    }

    /** Returns the reflected vertical space. / 반영한 세로 여백을 반환한다.
     * @return vertical space / 세로 여백 */
    public int getVspace() {
        return readUnsigned("vspace", 0);
    }

    /** Reflects the supplied vertical space. / 전달한 세로 여백을 반영한다.
     * @param value bits of the Web IDL unsigned long / Web IDL 부호 없는 long의 비트 */
    public void setVspace(int value) {
        writeUnsigned("vspace", value, 0);
    }

    /** Reads an unsigned reflection with its HTML default on parse failure.
     * 파싱 실패 시 HTML 기본값을 적용하는 부호 없는 반영 속성을 읽는다.
     * @param name content attribute name / 콘텐츠 속성 이름
     * @param fallback default property value / 기본 프로퍼티 값
     * @return parsed or default value / 파싱한 값 또는 기본값 */
    private int readUnsigned(String name, int fallback) {
        Long parsed = HtmlText.parseInteger(getAttribute(name));
        return parsed == null || parsed.longValue() < 0 || parsed.longValue() > Integer.MAX_VALUE ? fallback : parsed.intValue();
    }

    /** Reflects values within HTML's signed integer range, otherwise writing the default.
     * HTML 반영 범위에 들면 받은 값을 쓰고 범위를 넘으면 기본값을 쓴다.
     * @param name content attribute name / 콘텐츠 속성 이름
     * @param value bits of the unsigned IDL value / 부호 없는 IDL 값의 비트
     * @param fallback default property value / 기본 프로퍼티 값 */
    private void writeUnsigned(String name, int value, int fallback) {
        // 상위 비트가 켜진 음수 표현은 unsigned long의 2147483647 초과 값을 뜻한다.
        setAttribute(name, Integer.toString(value < 0 ? fallback : value));
    }
}
