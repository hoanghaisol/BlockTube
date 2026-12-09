package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Context;
import android.os.Environment;
import android.util.Pair;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.prefs.BlockedChannelData;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * BlockTube: optional diagnostic log of every card that passes through the channel filter.
 * Written to Download/blocktube_diag.txt so it can be read without adb (e.g. over FTP).
 * Off by default; toggled from the Content filter screen. Not persisted across restarts.
 */
public final class FilterDiagnostics {
    private static final String FILE_NAME = "blocktube_diag.txt";
    private static final long MAX_SIZE = 3 * 1024 * 1024;
    private static final ExecutorService sExecutor = Executors.newSingleThreadExecutor();
    private static volatile boolean sEnabled;
    private static volatile boolean sHeaderWritten;

    private FilterDiagnostics() {
    }

    public static boolean isEnabled() {
        return sEnabled;
    }

    public static String getPath() {
        return getFile().getAbsolutePath();
    }

    public static void setEnabled(Context context, boolean enabled) {
        sEnabled = enabled;
        if (!enabled) {
            return;
        }
        writeHeader(context);
    }

    private static void writeHeader(Context context) {
        sHeaderWritten = true;
        StringBuilder sb = new StringBuilder();
        sb.append("\n===== START ").append(now()).append(" =====\n");
        sb.append("Blocked list (id | name):\n");
        for (Pair<String, String> channel : BlockedChannelData.instance(context).getChannelIdsWithNames()) {
            sb.append("  ").append(channel.first).append(" | ").append(channel.second).append('\n');
        }
        sb.append("Columns: result | group(type) | author | channelId | videoId | title\n");
        write(sb.toString());
    }

    /**
     * @param result BLOCKED_CH, BLOCKED_KW, WATCHED, or SHOWN
     */
    public static void onCard(VideoGroup group, Video video, String result) {
        if (!sEnabled || video == null) {
            return;
        }
        if (!sHeaderWritten) {
            writeHeader(com.liskovsoft.sharedutils.prefs.GlobalPreferences.context());
        }
        String line = result
                + " | " + (group.getTitle() != null ? group.getTitle() : "-") + "(" + group.getType() + ")"
                + " | " + video.getAuthor()
                + " | " + video.channelId
                + " | " + video.videoId
                + " | " + video.getTitle()
                + '\n';
        write(line);
    }

    private static void write(String text) {
        android.util.Log.i("BlockTubeDiag", text.trim());
        sExecutor.execute(() -> {
            File file = getFile();
            boolean append = !file.exists() || file.length() < MAX_SIZE;
            try (Writer writer = new OutputStreamWriter(new FileOutputStream(file, append), StandardCharsets.UTF_8)) {
                writer.write(text);
            } catch (Exception e) {
                sEnabled = false;
            }
        });
    }

    private static File getFile() {
        return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FILE_NAME);
    }

    private static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
    }
}
