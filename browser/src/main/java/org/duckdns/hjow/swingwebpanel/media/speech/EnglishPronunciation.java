package org.duckdns.hjow.swingwebpanel.media.speech;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Looks up American English pronunciations in the bundled CMUdict. / 번들한 CMUdict에서 미국 영어 발음을 조회한다. */
final class EnglishPronunciation {
    /** Pronunciations of individual digits. / 숫자 한 자리씩 읽는 발음. */
    private static final String[] DIGITS = {"Z IH1 R OW0", "W AH1 N", "T UW1", "TH R IY1", "F AO1 R", "F AY1 V",
            "S IH1 K S", "S EH1 V AH0 N", "EY1 T", "N AY1 N"};

    /** Preserves letter-name stress lost by the standalone dictionary entry for the article. / 사전의 부정관사 표기에서 빠지는 문자 이름의 강세를 유지한다. */
    private static final String LETTER_A = "EY1";

    /** Publishes the dictionary on first use. / 처음 사용할 때 발음 사전을 게시한다. */
    private static final class Dictionary {
        /** Primary pronunciation by lower-case word. / 소문자 단어의 첫 발음. */
        static final Map<String, String> WORDS = load();

        /** Prevents instances of the shared dictionary holder. / 공용 사전 보관 클래스의 인스턴스 생성을 막는다. */
        private Dictionary() {
        }
    }

    /** Prevents instances of the pronunciation helper. / 발음 도우미 클래스의 인스턴스 생성을 막는다. */
    private EnglishPronunciation() {
    }

    /** Looks up one word, spelling unknown words and numbers character by character. / 단어의 기본 발음을 조회하며 사전에 없는 단어나 숫자는 한 글자씩 읽는다. */
    static String[] phones(String word) {
        String key = word.replace('\u2019', '\'').toLowerCase(Locale.US);
        String known = Dictionary.WORDS.get(key);
        if (known != null) {
            return known.split(" ");
        }
        StringBuilder spelling = new StringBuilder();
        for (int i = 0; i < key.length(); i++) { // 약자 또는 알 수 없는 단어를 영어 문자 이름으로 읽는다.
            char c = key.charAt(i);
            String phone = c == 'a' ? LETTER_A : c >= '0' && c <= '9' ? DIGITS[c - '0'] : Dictionary.WORDS.get(String.valueOf(c));
            if (phone != null) {
                if (spelling.length() > 0) {
                    spelling.append(' ');
                }
                spelling.append(phone);
            }
        }
        return spelling.length() == 0 ? new String[0] : spelling.toString().split(" ");
    }

    /** Loads the licensed dictionary and keeps the first pronunciation listed for each word. / 고지가 있는 사전을 읽고 단어마다 첫 발음을 보관한다. */
    private static Map<String, String> load() {
        InputStream input = EnglishPronunciation.class.getResourceAsStream("cmudict.dict.gz");
        if (input == null) {
            throw new IllegalStateException("Missing American English pronunciation dictionary");
        }
        Map<String, String> words = new HashMap<String, String>();
        try {
            BufferedReader lines = new BufferedReader(new InputStreamReader(new GZIPInputStream(input), "UTF-8"));
            String line;
            while ((line = lines.readLine()) != null) { // 별도 번호의 발음과 행 끝의 출처 주석을 제외한다.
                int blank = line.indexOf(' ');
                if (blank < 1) {
                    continue;
                }
                String word = line.substring(0, blank);
                if (word.indexOf('(') < 0) {
                    int comment = line.indexOf(" #", blank);
                    words.put(word, line.substring(blank + 1, comment < 0 ? line.length() : comment).trim());
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read American English pronunciation dictionary", e);
        } finally {
            try {
                input.close();
            } catch (IOException ignored) {
                // JAR에서 읽은 사전은 스트림 종료 오류로 달라지지 않는다.
            }
        }
        return words;
    }
}
