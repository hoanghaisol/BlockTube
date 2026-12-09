package io.github.hoanghaisol.blocktube.channelfilter.language;

import android.util.LruCache;

import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions;
import com.google.mlkit.nl.languageid.LanguageIdentifier;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Guesses the language of a short text (a video title) on device with ML Kit, offline.
 * Synchronous with a cache, so the video list filter can call it while building rows.
 * Returns null when unsure: callers must keep the video then.
 */
public final class LanguageDetector {
    /** ML Kit is unreliable on very short texts ("Roblox Doors"); those are never judged. Non-Latin letters count twice. */
    private static final int MIN_LETTERS = 12;
    private static final float MIN_CONFIDENCE = 0.7f;
    private static final long TIMEOUT_MS = 500;
    private static final String UNDETERMINED = "und";
    private static final String NONE = "";
    private static final Pattern NOISE = Pattern.compile("#\\S+|@\\S+|https?://\\S+|\\[[^\\]]*\\]|\\|");

    private static LanguageDetector sInstance;
    private final LanguageIdentifier mIdentifier;
    private final LruCache<String, String> mCache = new LruCache<>(3000);

    private LanguageDetector() {
        mIdentifier = LanguageIdentification.getClient(
                new LanguageIdentificationOptions.Builder().setConfidenceThreshold(MIN_CONFIDENCE).build());
    }

    public static synchronized LanguageDetector instance() {
        if (sInstance == null) {
            sInstance = new LanguageDetector();
        }
        return sInstance;
    }

    /**
     * @return BCP-47 code ("en", "vi", "zh-Latn"...) or null when unsure
     */
    public String detect(String text) {
        if (text == null) {
            return null;
        }

        String cached = mCache.get(text);
        if (cached != null) {
            return cached.isEmpty() ? null : cached;
        }

        String result = identify(clean(text));
        mCache.put(text, result != null ? result : NONE);
        return result;
    }

    /**
     * Base language of a code: "zh-Latn" → "zh"
     */
    public static String base(String code) {
        int dash = code.indexOf('-');
        return dash > 0 ? code.substring(0, dash) : code;
    }

    static String clean(String text) {
        return NOISE.matcher(text).replaceAll(" ").trim();
    }

    private String identify(String text) {
        if (countLetters(text) < MIN_LETTERS) {
            return null;
        }

        String[] result = new String[1];
        CountDownLatch latch = new CountDownLatch(1);
        // Deliver on the worker thread: the caller may be the main thread, which is blocked below
        mIdentifier.identifyLanguage(text).addOnCompleteListener(Runnable::run, task -> {
            if (task.isSuccessful()) {
                result[0] = task.getResult();
            }
            latch.countDown();
        });

        try {
            if (!latch.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                return null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }

        return result[0] == null || UNDETERMINED.equals(result[0]) ? null : result[0];
    }

    private static int countLetters(String text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) {
                // Non-Latin scripts pack more per letter (CJK, Hangul, Thai...): a short title is still enough
                count += c > 0x036F ? 2 : 1;
            }
        }
        return count;
    }
}
