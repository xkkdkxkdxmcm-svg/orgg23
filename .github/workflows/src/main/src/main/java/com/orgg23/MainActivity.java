package com.orgg23;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
    SoundPool pool;
    MediaPlayer rhythm;
    int sample, loadedSample;
    boolean sustain;
    TextView title;
    ListView list;
    final ArrayList<File> files = new ArrayList<>();
    final Handler handler = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        pool = new SoundPool.Builder().setMaxStreams(16).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME).build()).build();
        pool.setOnLoadCompleteListener((p, id, status) -> {
            if (id != sample) return;
            if (status == 0) loadedSample = id;
            else title.setText("Bu ses açılamadı");
        });
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        button(bar, "SET YÜKLE", () -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, 1);
        });
        Button[] loop = new Button[1];
        loop[0] = button(bar, "UZAT: KAPALI", () -> {
            sustain = !sustain;
            loop[0].setText(sustain ? "UZAT: AÇIK" : "UZAT: KAPALI");
        });
        button(bar, "RİTMİ DURDUR", this::stopRhythm);
        root.addView(bar);
        title = new TextView(this);
        title.setText("Set yükle. Sese dokun: çal. Uzun bas: ritim döngüsü.");
        root.addView(title);
        list = new ListView(this);
        list.setOnItemClickListener((a, v, pos, id) -> select(pos));
        list.setOnItemLongClickListener((a, v, pos, id) -> { startRhythm(files.get(pos)); return true; });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(new Keys(this), new LinearLayout.LayoutParams(-1, 0, 2));
        setContentView(root);
        refresh();
    }

    Button button(LinearLayout bar, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        bar.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }

    File dir() { return new File(getFilesDir(), "set"); }
    static String pretty(File f) { return f.getName().substring(5); }

    void refresh() {
        files.clear();
        File[] l = dir().listFiles();
        if (l != null) files.addAll(Arrays.asList(l));
        Collections.sort(files);
        ArrayList<String> names = new ArrayList<>();
        for (File f : files) names.add(pretty(f));
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names));
        if (!files.isEmpty()) select(0);
    }

    void select(int pos) {
        if (sample != 0) pool.unload(sample);
        loadedSample = 0;
        sample = pool.load(files.get(pos).getPath(), 1);
        title.setText("Ses: " + pretty(files.get(pos)));
    }

    void startRhythm(File f) {
        stopRhythm();
        try {
            rhythm = new MediaPlayer();
            rhythm.setDataSource(f.getPath());
            rhythm.setLooping(true);
            rhythm.prepare();
            rhythm.start();
        } catch (Exception e) { stopRhythm(); title.setText("Ritim açılamadı"); }
    }

    void stopRhythm() {
        if (rhythm != null) rhythm.release();
        rhythm = null;
    }

    @Override protected void onActivityResult(int code, int res, Intent d) {
        if (res != RESULT_OK || d == null) return;
        Uri uri = d.getData();
        String name = "set";
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME));
        } catch (Exception e) { /* ad okunamadı */ }
        String fileName = name;
        stopRhythm();
        title.setText("Set açılıyor...");
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                int n = SetLoader.load(in, fileName, dir());
                runOnUiThread(() -> { refresh(); Toast.makeText(this, n + " ses yüklendi", Toast.LENGTH_LONG).show(); });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    title.setText("Set açılamadı");
                    new AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton("Tamam", null).show();
                });
            }
        }).start();
    }

    @Override protected void onStop() {
        super.onStop();
        pool.autoPause();
        stopRhythm();
    }

    @Override protected void onStart() {
        super.onStart();
        pool.autoResume();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        pool.release();
    }

    // 2 oktavlık, çok parmaklı klavye
    class Keys extends View {
        final int[] white = {0, 2, 4, 5, 7, 9, 11};
        final HashMap<Integer, int[]> touches = new HashMap<>();   // parmak -> {nota, ses akışı}
        final Paint paint = new Paint();

        Keys(Context c) { super(c); }

        int whiteNote(int k) { return 12 * (k / 7) + white[k % 7]; }
        boolean hasBlack(int k) { return k < 14 && k % 7 != 2 && k % 7 != 6; }

        int noteAt(float x, float y) {
            float w = getWidth() / 15f;
            if (y < getHeight() * .6f)
                for (int k = 0; k < 14; k++)
                    if (hasBlack(k) && Math.abs(x - (k + 1) * w) < w * .3f) return whiteNote(k) + 1;
            return whiteNote(Math.max(0, Math.min(14, (int) (x / w))));
        }

        boolean down(int note) {
            for (int[] t : touches.values()) if (t[0] == note) return true;
            return false;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth() / 15f, h = getHeight();
            for (int k = 0; k < 15; k++) {
                paint.setColor(down(whiteNote(k)) ? Color.rgb(120, 190, 255) : Color.WHITE);
                c.drawRect(k * w + 2, 0, (k + 1) * w - 2, h, paint);
            }
            for (int k = 0; k < 14; k++) {
                if (!hasBlack(k)) continue;
                paint.setColor(down(whiteNote(k) + 1) ? Color.rgb(30, 100, 200) : Color.BLACK);
                c.drawRect((k + .7f) * w, 0, (k + 1.3f) * w, h * .6f, paint);
            }
        }

        void press(int finger, int note) {
            int stream = 0;
            if (loadedSample != 0) {
                float rate = (float) Math.pow(2, (note - 12) / 12.0);   // 0.5x - 2x
                stream = pool.play(loadedSample, 1, 1, 1, sustain ? -1 : 0, rate);
            }
            touches.put(finger, new int[]{note, stream});
        }

        void release(int finger) {
            int[] t = touches.remove(finger);
            if (t == null || t[1] == 0) return;
            int s = t[1];
            handler.postDelayed(() -> pool.setVolume(s, .5f, .5f), 30);
            handler.postDelayed(() -> pool.setVolume(s, .2f, .2f), 60);
            handler.postDelayed(() -> pool.stop(s), 90);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked(), i = e.getActionIndex();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                press(e.getPointerId(i), noteAt(e.getX(i), e.getY(i)));
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
                release(e.getPointerId(i));
            } else if (action == MotionEvent.ACTION_CANCEL) {
                for (Integer f : new ArrayList<>(touches.keySet())) release(f);
            } else if (action == MotionEvent.ACTION_MOVE) {
                for (int p = 0; p < e.getPointerCount(); p++) {
                    int id = e.getPointerId(p), note = noteAt(e.getX(p), e.getY(p));
                    int[] t = touches.get(id);
                    if (t != null && t[0] != note) { release(id); press(id, note); }
                }
            }
            invalidate();
            return true;
        }
    }
}
