package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.ProfileChangeListener;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.hoanghaisol.blocktube.channelfilter.language.LanguageDetector;

/**
 * BlockTube: hide videos whose title is in a language that isn't allowed.
 * The language is guessed from the title on device (ML Kit); unsure guesses keep the video.
 * Profile-scoped like {@link KeywordFilterData}.
 */
public class LanguageFilterData implements ProfileChangeListener {
    private static final String LANGUAGE_FILTER_DATA = "language_filter_data";
    /** Languages offered in the settings list, most common on YouTube first after the defaults */
    public static final List<String> LANGUAGES = Arrays.asList(
            "vi", "en", "fr", "es", "ja", "zh",
            "ko", "th", "id", "ms", "fil", "hi", "pt", "de", "it", "ru", "uk", "pl", "tr", "ar", "nl");
    private static final List<String> DEFAULT_ALLOWED = Arrays.asList("vi", "en", "fr", "es", "ja", "zh");
    @SuppressLint("StaticFieldLeak")
    private static LanguageFilterData sInstance;
    private final AppPrefs mPrefs;
    private boolean mEnabled;
    private final List<String> mAllowed = new ArrayList<>();

    private LanguageFilterData(Context context) {
        mPrefs = AppPrefs.instance(context);
        mPrefs.addListener(this);
        restoreState();
    }

    public static LanguageFilterData instance(Context context) {
        if (sInstance == null) {
            sInstance = new LanguageFilterData(context.getApplicationContext());
        }

        return sInstance;
    }

    public static boolean isSupported() {
        return Build.VERSION.SDK_INT >= 21;
    }

    public boolean isEnabled() {
        return mEnabled && isSupported();
    }

    public void setEnabled(boolean enabled) {
        mEnabled = enabled;
        persistState();
    }

    public boolean isAllowed(String language) {
        return mAllowed.contains(language);
    }

    public void toggleAllowed(String language) {
        if (!mAllowed.remove(language)) {
            mAllowed.add(language);
        }
        persistState();
    }

    /**
     * @return true when the title is confidently in a language that isn't allowed
     */
    public boolean isVideoBlocked(String title) {
        if (!isEnabled() || title == null) {
            return false;
        }

        String language = LanguageDetector.instance().detect(title);
        if (language == null) {
            return false;
        }

        String base = LanguageDetector.base(language);
        // ML Kit says "tl" for Filipino
        return !mAllowed.contains("tl".equals(base) ? "fil" : base);
    }

    private void restoreState() {
        String[] split = Helpers.splitData(mPrefs.getProfileData(LANGUAGE_FILTER_DATA));

        mEnabled = Helpers.parseBoolean(split, 0, false);
        mAllowed.clear();
        mAllowed.addAll(Helpers.parseStrList(split, 1));
        if (mAllowed.isEmpty()) {
            mAllowed.addAll(DEFAULT_ALLOWED);
        }
    }

    private void persistState() {
        mPrefs.setProfileData(LANGUAGE_FILTER_DATA, Helpers.mergeData(mEnabled, mAllowed));
    }

    @Override
    public void onProfileChanged() {
        restoreState();
    }
}
