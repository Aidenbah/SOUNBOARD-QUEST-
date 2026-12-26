package com.me.soundboard;
import android.app.*;
import android.content.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    static final List<MediaPlayer> playing = new ArrayList<>();
    LinearLayout list;
    SharedPreferences prefs;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("sounds", MODE_PRIVATE);
        startForegroundService(new Intent(this, KeepAlive.class));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(button("+ Add MP3 / MP4 file", this::pickFile));
        EditText url = new EditText(this);
        url.setHint("Paste direct link to .mp3 or .mp4");
        url.setSingleLine();
        root.addView(url);
        root.addView(button("+ Add URL", () -> {
            String u = url.getText().toString().trim();
            if (u.startsWith("http")) { add(u, Uri.parse(u).getLastPathSegment()); url.setText(""); }
        }));
        root.addView(button("STOP ALL", this::stopAll));
        SharedPreferences ai = getSharedPreferences("ai", MODE_PRIVATE);
        EditText key = field(root, "ElevenLabs API key");
        key.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setText(ai.getString("key", ""));
        EditText voice = field(root, "ElevenLabs voice ID");
        voice.setText(ai.getString("voice", ""));
        EditText words = field(root, "Type what the AI should say");
        root.addView(button("+ Make AI voice", () -> {
            String k = key.getText().toString().trim(), v = voice.getText().toString().trim();
            String t = words.getText().toString().trim();
            if (k.isEmpty() || v.isEmpty() || t.isEmpty()) { toast("Fill in all three AI boxes"); return; }
            ai.edit().putString("key", k).putString("voice", v).apply();
            toast("Making voice...");
            new Thread(() -> speak(k, v, t)).start();
        }));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
        refresh();
    }

    EditText field(LinearLayout root, String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine();
        root.addView(e);
        return e;
    }

    void speak(String key, String voice, String text) {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                "https://api.elevenlabs.io/v1/text-to-speech/" + Uri.encode(voice)).openConnection();
            c.setRequestMethod("POST");
            c.setRequestProperty("xi-api-key", key);
            c.setRequestProperty("Content-Type", "application/json");
            c.setDoOutput(true);
            c.setConnectTimeout(15000);
            c.setReadTimeout(60000);
            try (java.io.OutputStream o = c.getOutputStream()) {
                o.write(new org.json.JSONObject().put("text", text).toString().getBytes("UTF-8"));
            }
            if (c.getResponseCode() != 200) throw new Exception("error " + c.getResponseCode());
            java.io.File f = new java.io.File(getFilesDir(), "ai" + System.currentTimeMillis() + ".mp3");
            try (java.io.InputStream in = c.getInputStream()) {
                java.nio.file.Files.copy(in, f.toPath());
            }
            runOnUiThread(() -> add(Uri.fromFile(f).toString(), "AI: " + text));
        } catch (Exception e) {
            runOnUiThread(() -> toast("AI voice failed: " + e.getMessage()));
        }
    }

    Button button(String text, Runnable action) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setOnClickListener(v -> action.run());
        return btn;
    }

    void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "video/mp4"});
        try { startActivityForResult(i, 1); }
        catch (ActivityNotFoundException e) { toast("No file picker on this headset. Use a URL."); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null) return;
        Uri u = data.getData();
        getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        String name = u.getLastPathSegment();
        try (android.database.Cursor c = getContentResolver().query(u, null, null, null, null)) {
            if (c != null && c.moveToFirst())
                name = c.getString(c.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME));
        }
        add(u.toString(), name);
    }

    void add(String uri, String name) {
        prefs.edit().putString(uri, name == null ? uri : name).apply();
        refresh();
    }

    void refresh() {
        list.removeAllViews();
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            Button btn = button((String) e.getValue(), () -> play(e.getKey()));
            btn.setOnLongClickListener(v -> {
                prefs.edit().remove(e.getKey()).apply();
                refresh();
                return true;
            });
            list.addView(btn);
        }
    }

    void play(String uri) {
        MediaPlayer p = new MediaPlayer();
        try {
            p.setDataSource(getApplicationContext(), Uri.parse(uri));
            p.setOnPreparedListener(MediaPlayer::start);
            p.setOnCompletionListener(m -> { playing.remove(m); m.release(); });
            p.setOnErrorListener((m, a, x) -> { toast("Can't play that sound"); playing.remove(m); m.release(); return true; });
            playing.add(p);
            p.prepareAsync();
        } catch (Exception e) { p.release(); toast("Can't open that sound"); }
    }

    void stopAll() {
        for (MediaPlayer p : playing) p.release();
        playing.clear();
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
