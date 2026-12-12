package org.duckdns.hjow.swingwebpanel.pdf;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/** An immutable PDF value from the file grammar. / 파일 문법을 읽어 만든 불변 PDF 값. */
final class PdfObject {

    /** Object categories represented by the file parser. / 파일 파서가 표현하는 객체의 종류. */
    enum Type {
        /** PDF null value. / PDF 널 값. */
        NULL,
        /** PDF boolean value. / PDF 불리언 값. */
        BOOLEAN,
        /** Signed integer. / 부호 있는 정수. */
        INTEGER,
        /** Decimal real number. / 십진 실수. */
        REAL,
        /** Escaped byte name. / 이스케이프를 해석한 바이트 이름. */
        NAME,
        /** Sequence of bytes. / 바이트 시퀀스. */
        STRING,
        /** Ordered list of objects. / 순서가 있는 객체 목록. */
        ARRAY,
        /** Name-to-object mapping. / 이름과 객체의 대응. */
        DICTIONARY,
        /** Reference to an indirect object. / 간접 객체에 대한 참조. */
        REFERENCE
    }

    /** Object number and generation referenced by an indirect object operand. / 간접 객체 피연산자가 가리키는 객체 번호와 세대 번호. */
    static final class Reference {
        /** Positive object number. / 양수 객체 번호. */
        final int number;
        /** Generation between zero and 65535. / 0부터 65535까지의 세대 번호. */
        final int generation;

        /** Creates an indirect object reference after validation by the parser. / 파서가 검증한 값으로 간접 객체 참조를 만든다.
         * @param number positive object number / 양수 객체 번호
         * @param generation nonnegative generation / 음수가 아닌 세대 번호
         */
        Reference(int number, int generation) {
            this.number = number;
            this.generation = generation;
        }
    }

    /** Shared null object, distinct from a missing dictionary entry. / 누락된 사전 항목과 구분되는 공용 널 객체. */
    static final PdfObject NULL = new PdfObject(Type.NULL, null);
    /** Shared true object. / 공용 참 객체. */
    static final PdfObject TRUE = new PdfObject(Type.BOOLEAN, Boolean.TRUE);
    /** Shared false object. / 공용 거짓 객체. */
    static final PdfObject FALSE = new PdfObject(Type.BOOLEAN, Boolean.FALSE);

    /** Determines the representation of the value. / 값의 표현을 결정하는 종류. */
    final Type type;
    /** Payload owned by this immutable object. / 불변 객체가 소유하는 값. */
    private final Object value;

    /**
     * Creates a typed object, taking ownership of parsed arrays, maps and bytes.
     * 해석한 배열·사전·바이트의 소유권을 넘겨받아 타입이 있는 객체를 만든다.
     * @param type object kind / 객체의 종류
     * @param value appropriate payload / 종류에 맞는 값
     */
    PdfObject(Type type, Object value) {
        this.type = type;
        this.value = value;
    }

    /** Wraps an owned list. The parser must leave the list unmodified afterward. / 파서가 넘긴 목록을 읽기 전용으로 감싼다. 이후에는 목록을 수정하지 않는다.
     * @param items completed list / 해석을 끝낸 목록
     * @return array object / 배열 객체
     */
    static PdfObject array(List<PdfObject> items) {
        return new PdfObject(Type.ARRAY, Collections.unmodifiableList(items));
    }

    /** Wraps an owned map. The parser must leave the map unmodified afterward. / 파서가 넘긴 맵을 읽기 전용으로 감싼다. 이후에는 맵을 수정하지 않는다.
     * @param entries completed map / 해석을 끝낸 맵
     * @return dictionary object / 사전 객체
     */
    static PdfObject dictionary(Map<String, PdfObject> entries) {
        return new PdfObject(Type.DICTIONARY, Collections.unmodifiableMap(entries));
    }

    /** Gets a boolean object's value. / 불리언 객체의 값을 반환한다.
     * @return boolean value / 불리언 값
     */
    boolean booleanValue() {
        return ((Boolean) value).booleanValue();
    }

    /** Gets an integer object's value without rounding. / 정수 객체의 값을 반올림 없이 반환한다.
     * @return integer value / 정수 값
     */
    long integerValue() {
        return ((Long) value).longValue();
    }

    /** Gets a real or integer object as a number for arithmetic. / 실수 또는 정수 객체를 산술 계산할 수 있도록 반환한다.
     * @return numeric value / 수치 값
     */
    double numberValue() {
        return ((Number) value).doubleValue();
    }

    /** Gets a decoded name without its leading slash. / 디코딩한 이름을 슬래시 없이 반환한다.
     * @return PDF name / PDF 이름
     */
    String name() {
        return (String) value;
    }

    /** Copies the byte string for decoding or decryption. / 디코딩이나 복호화에 사용할 바이트 문자열의 복사본을 만든다.
     * @return distinct copy of the string bytes / 문자열 바이트의 별도 복사본
     */
    byte[] stringBytes() {
        return ((byte[]) value).clone();
    }

    /** Gets the immutable items of an array object. / 배열 객체의 불변 요소 목록을 반환한다.
     * @return array items / 배열 요소
     */
    @SuppressWarnings("unchecked")
    List<PdfObject> items() {
        return (List<PdfObject>) value;
    }

    /** Gets the immutable entries of a dictionary object. / 사전 객체의 불변 항목을 반환한다.
     * @return name-to-object mapping / 이름과 객체의 대응표
     */
    @SuppressWarnings("unchecked")
    Map<String, PdfObject> entries() {
        return (Map<String, PdfObject>) value;
    }

    /** Gets the target of a reference object. / 참조 객체의 대상을 반환한다.
     * @return object number and generation / 객체 번호와 세대 번호
     */
    Reference reference() {
        return (Reference) value;
    }

    /** Estimates the retained memory of this direct value for document cache limits. / 문서 보관 한도를 적용하기 위해 이 직접 값이 차지할 메모리를 추정한다.
     * @return conservative memory estimate in bytes / 보수적으로 추정한 메모리 바이트 수
     */
    long retainedBytes() {
        long size = 48;
        switch (type) {
            case STRING: return size + ((byte[]) value).length;
            case NAME: return size + 2L * name().length();
            case ARRAY:
                // 배열의 원소마다 참조와 직접 객체가 차지하는 공간을 추정한다.
                for (PdfObject item : items()) {
                    size += 8 + item.retainedBytes();
                }
                break;
            case DICTIONARY:
                // 사전 슬롯의 키 문자열과 값 객체를 함께 계산한다.
                for (Map.Entry<String, PdfObject> entry : entries().entrySet()) {
                    size += 64 + 2L * entry.getKey().length() + entry.getValue().retainedBytes();
                }
                break;
            default:
                break;
        }
        return size;
    }
}
