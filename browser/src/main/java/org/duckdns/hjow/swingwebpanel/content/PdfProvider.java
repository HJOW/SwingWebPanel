package org.duckdns.hjow.swingwebpanel.content;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.awt.print.Pageable;
import java.io.File;
import java.io.Closeable;
import java.io.IOException;
import org.duckdns.hjow.swingwebpanel.media.audio.MediaData;

/** Browser-owned service boundary for an optional PDF renderer. / 선택 PDF 렌더러를 위한 브라우저 소유 서비스 경계. */
public interface PdfProvider {
    /** Optional provider configuration for caller-owned fallback font files. / 호출자가 지정한 대체 글꼴 파일에 대한 공급자의 선택 구성. */
    interface FontFiles extends PdfProvider {
        /** Creates a provider with a new immutable outline source configuration. / 새 불변 외곽선 원본 구성을 사용하는 공급자를 만든다.
         * @param files ordered single-face TrueType outline files / 순서대로 지정한 단일 TrueType 외곽선 글꼴 파일
         * @return configured provider for subsequent PDF responses / 이후 PDF 응답에 사용할 구성된 공급자
         * @throws IOException if a font cannot be read or loaded / 글꼴을 읽거나 불러올 수 없을 때
         */
        PdfProvider withFallbackFontFiles(File... files) throws IOException;
    }

    /** Opens the original response with a caller-supplied password, if needed. / 필요한 경우 호출자가 제공한 암호로 원래 응답을 연다.
     * @param source browser-owned original encoded response / 브라우저가 소유한 원래 인코딩 응답
     * @param password optional password / 선택 암호
     * @return open document owned by the caller / 호출자가 소유할 열린 문서
     * @throws IOException on invalid or unsupported PDF, or a required password / 잘못됐거나 지원하지 않는 PDF 또는 필요한 암호가 있을 때
     */
    Document open(MediaData source, char[] password) throws IOException;

    /** An open PDF document whose work does not own the original response. / 작업이 원래 응답을 소유하지 않는 열린 PDF 문서. */
    interface Document extends Closeable {
        /** Returns the count of physical PDF pages. / 물리 PDF 쪽 수를 반환한다.
         * @return page count / 쪽 수
         */
        int getPageCount();

        /** Returns the displayed size at a 1× zoom. / 배율 1에서의 표시 크기를 반환한다.
         * @param page zero-based PDF page number / 0부터 시작하는 PDF 쪽 번호
         * @return rotated cropped page extent in display points / 표시 포인트 단위로 회전과 크롭을 적용한 쪽 영역
         */
        Dimension getPageSize(int page);

        /** Gets the page label or its ordinary physical number. / 쪽 레이블 또는 보통 물리 번호를 얻는다.
         * @param page zero-based PDF page number / 0부터 시작하는 PDF 쪽 번호
         * @return display label / 표시 레이블
         */
        String getPageLabel(int page);

        /** Renders a bounded raster for the current display zoom. / 현재 표시 확대율에 맞춰 한도 있는 래스터를 그린다.
         * @param page zero-based PDF page number / 0부터 시작하는 PDF 쪽 번호
         * @param zoom requested display zoom / 요청 표시 확대율
         * @return page image owned by the caller / 호출자가 소유할 쪽 이미지
         * @throws IOException on render failure or cancellation / 렌더링 실패 또는 취소 시
         */
        BufferedImage render(int page, double zoom) throws IOException;

        /** Resolves a link at a position within the displayed page. / 표시 쪽에 있는 위치의 링크를 해석한다.
         * @param page zero-based PDF page number / 0부터 시작하는 PDF 쪽 번호
         * @param x horizontal position at current display zoom / 현재 확대율에서의 가로 위치
         * @param y vertical position from the displayed top / 표시 위쪽에서 내려간 세로 위치
         * @param zoom display zoom used for coordinates / 좌표에 사용한 표시 확대율
         * @return link target or null outside an active link / 링크 대상 또는 활성 링크 밖이면 null
         * @throws IOException on malformed reference data / 참조 자료가 잘못되었을 때
         */
        Target linkAt(int page, double x, double y, double zoom) throws IOException;

        /** Creates a print book using original page sizes. / 원래 쪽 크기를 사용하는 인쇄 책자를 만든다.
         * @return pageable PDF document usable while open / 열린 동안 사용할 수 있는 쪽 방식 PDF 문서
         */
        Pageable printBook();
    }

    /** External URI or document-relative page link returned by the PDF provider. / PDF 공급자가 반환하는 외부 URI 또는 문서 내 쪽 링크. */
    final class Target {
        /** Zero-based destination page, or -1 for an external link. / 0부터 시작하는 목적지 쪽 번호, 외부 링크이면 -1. */
        public final int page;
        /** Optional explicit magnification, or zero to keep the current zoom. / 선택 명시 확대율, 현재 확대율을 유지하면 0. */
        public final double zoom;
        /** Optional external URI to route through browser navigation. / 브라우저 이동 경로로 전달할 선택 외부 URI. */
        public final String uri;

        /** Stores a PDF link target. / PDF 링크 대상을 저장한다.
         * @param page zero-based destination page or -1 / 0부터 시작하는 목적지 쪽 번호 또는 -1
         * @param zoom explicit magnification or zero / 명시 확대율 또는 0
         * @param uri external URI or null / 외부 URI 또는 null
         */
        public Target(int page, double zoom, String uri) {
            this.page = page;
            this.zoom = zoom;
            this.uri = uri;
        }
    }

    /** A password was missing or could not unlock the PDF. / PDF 암호가 없거나 문서 잠금을 풀 수 없다. */
    final class PasswordRequired extends IOException {
        /** Serialization identifier. / 직렬화 식별자. */
        private static final long serialVersionUID = 1L;

        /** Preserves the renderer's password diagnostic. / 렌더러의 암호 진단을 보존한다.
         * @param cause original document-open failure / 원래 문서 열기 실패
         */
        public PasswordRequired(IOException cause) {
            super(cause.getMessage(), cause);
        }
    }
}
