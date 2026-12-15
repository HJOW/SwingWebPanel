package org.duckdns.hjow.swingwebpanel.media.image.svg;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.Map;
import org.duckdns.hjow.swingwebpanel.css.CssEngine;
import org.duckdns.hjow.swingwebpanel.css.media.MediaEnvironment;
import org.duckdns.hjow.swingwebpanel.dom.Document;
import org.duckdns.hjow.swingwebpanel.dom.DomException;
import org.duckdns.hjow.swingwebpanel.dom.Element;
import org.duckdns.hjow.swingwebpanel.dom.Namespaces;
import org.duckdns.hjow.swingwebpanel.render.PageRenderer;

/** Draws XHTML children through the HTML layout engine without starting a second browsing context. / XHTML 자식을 두 번째 브라우저 컨텍스트 없이 HTML 레이아웃 엔진으로 그린다. */
final class SvgForeignContent {
    /** Inherited properties shared by the HTML and SVG style engines. / HTML과 SVG 스타일 엔진이 공유하는 상속 속성. */
    private static final String[] INHERITED = {
        "color", "font-family", "font-style", "font-weight", "font-variant", "direction", "visibility"
    };

    /** Provides a rendering helper only. / 렌더링 도우미만 제공한다. */
    private SvgForeignContent() {
    }

    /** Paints an inert HTML layout with styles from the embedded subtree. / 삽입 하위 트리의 스타일로 비활성 HTML 레이아웃을 그린다. */
    static void paint(SvgElement foreign, SvgStyle inherited, Graphics2D graphics, double width, double height) {
        Document doc = Document.createHtmlDocument();
        Element html = doc.createElement("html");
        Element body = doc.createElement("body");
        doc.appendChild(html);
        html.appendChild(body);
        StringBuilder initial = new StringBuilder("margin:0;font-size:").append(inherited.fontSize).append("px;");
        for (String property : INHERITED) { // SVG의 상속 글꼴과 글자색을 HTML 트리 루트에 전달한다.
            String value = inherited.get(property);
            if (value != null) {
                initial.append(property).append(':').append(value).append(';');
            }
        }
        body.setAttribute("style", initial.toString());
        appendChildren(doc, body, foreign, true);
        if (!body.hasChildNodes()) {
            return;
        }
        MediaEnvironment environment = new MediaEnvironment();
        environment.setViewport(width, height);
        CssEngine css = new CssEngine(doc, null, environment);
        try {
            css.loadStyleSheets();
            Rectangle clip = new Rectangle(0, 0, (int) Math.ceil(width), (int) Math.ceil(height));
            PageRenderer.render(doc, css, null, width, height).paint(graphics, clip, 0, 0);
        } finally {
            css.dispose();
        }
    }

    /** Copies the supported namespace nodes and text in source order. / 지원 이름 공간의 노드와 텍스트를 원래 순서대로 복사한다. */
    private static void appendChildren(Document doc, Element target, SvgElement source, boolean root) {
        for (Object child : source.content) { // 문자와 요소의 혼합 순서를 유지한다.
            if (child instanceof String) {
                target.appendChild(doc.createTextNode((String) child));
            } else {
                SvgElement element = (SvgElement) child;
                String namespace = element.namespace;
                // foreignObject 바로 아래는 XHTML만 받아들이고 그 안의 SVG·MathML은 제품의 치환 렌더러에 맡긴다.
                if (Namespaces.HTML.equals(namespace) || !root && (Namespaces.SVG.equals(namespace) || Namespaces.MATHML.equals(namespace))) {
                    Element copy = doc.createElementNS(namespace, element.name);
                    copyAttributes(copy, element);
                    target.appendChild(copy);
                    appendChildren(doc, copy, element, false);
                }
            }
        }
    }

    /** Transfers the parsed XML attribute names to their DOM representations. / 해석한 XML 속성 이름을 DOM 표기로 옮긴다. */
    private static void copyAttributes(Element target, SvgElement source) {
        for (Map.Entry<String, String> attribute : source.attrs.entrySet()) { // XML과 XLink 네임스페이스를 유지한다.
            String name = attribute.getKey();
            String namespace = name.startsWith("xml:") ? Namespaces.XML : name.startsWith("xlink:") ? Namespaces.XLINK : null;
            if (name.startsWith("{")) {
                int close = name.indexOf('}');
                namespace = name.substring(1, close);
                name = name.substring(close + 1);
            }
            try {
                target.setAttributeNS(namespace, name, attribute.getValue());
            } catch (DomException invalid) {
                // HTML DOM에서 허용하지 않는 XML 확장 속성만 건너뛴다.
            }
        }
    }
}
