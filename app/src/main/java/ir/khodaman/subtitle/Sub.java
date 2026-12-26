package ir.khodaman.subtitle;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.view.*;
import android.widget.TextView;
import com.google.mlkit.nl.translate.*;
import org.json.JSONObject;
import org.vosk.*;
import org.vosk.android.StorageService;

public class Sub extends Service {
  static Sub self;
  TextView view; WindowManager wm; MediaProjection projection; Translator tr;
  volatile boolean running; boolean ready;
  final Handler ui = new Handler(Looper.getMainLooper());

  public IBinder onBind(Intent i) { return null; }

  public int onStartCommand(Intent i, int f, int id) {
    String a = i == null ? "stop" : i.getAction();
    if ("stop".equals(a)) { stopSelf(); return START_NOT_STICKY; }
    if ("toggle".equals(a)) { if (view != null) view.setVisibility(view.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE); return START_NOT_STICKY; }
    if (running) return START_NOT_STICKY;
    self = this; running = true;
    getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("s", "Subtitle", NotificationManager.IMPORTANCE_LOW));
    Notification n = new Notification.Builder(this, "s").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("زیرنویس فارسی")
      .addAction(action("نمایش/مخفی", "toggle", 1)).addAction(action("توقف", "stop", 2)).build();
    startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
    projection = getSystemService(MediaProjectionManager.class).getMediaProjection(i.getIntExtra("code", 0), i.getParcelableExtra("data"));
    overlay();
    show("در حال آماده‌سازی…");
    tr = Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(TranslateLanguage.PERSIAN).build());
    tr.downloadModelIfNeeded()
      .addOnSuccessListener(x -> StorageService.unpack(this, "model-en-us", "model", m -> listen(m), e -> show("خطای مدل گفتار: " + e.getMessage())))
      .addOnFailureListener(e -> show("دانلود مترجم ناموفق بود: " + e.getMessage()));
    return START_NOT_STICKY;
  }
  Notification.Action action(String t, String a, int q) {
    PendingIntent p = PendingIntent.getService(this, q, new Intent(this, Sub.class).setAction(a), PendingIntent.FLAG_IMMUTABLE);
    return new Notification.Action.Builder(null, t, p).build();
  }
  void overlay() {
    wm = getSystemService(WindowManager.class);
    view = new TextView(this);
    view.setTextColor(Color.WHITE);
    view.setPadding(24, 12, 24, 12);
    view.setGravity(Gravity.CENTER);
    view.setMaxLines(3);
    WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
    p.gravity = Gravity.BOTTOM;
    p.y = 150;
    view.setOnTouchListener(new View.OnTouchListener() {
      float y0; int p0;
      public boolean onTouch(View v, MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) { y0 = e.getRawY(); p0 = p.y; }
        if (e.getAction() == MotionEvent.ACTION_MOVE) { p.y = Math.max(0, p0 + (int) (y0 - e.getRawY())); wm.updateViewLayout(v, p); }
        return true;
      }
    });
    wm.addView(view, p);
    style();
  }
  void style() {
    if (view == null) return;
    SharedPreferences s = getSharedPreferences("s", 0);
    view.setTextSize(10 + s.getInt("size", 18));
    view.setBackgroundColor(Color.argb(s.getInt("alpha", 60) * 255 / 100, 0, 0, 0));
  }
  void show(String t) { ui.post(() -> { if (view != null) view.setText(t); }); }
  void translate(String s) { if (running && !s.isEmpty()) tr.translate(s).addOnSuccessListener(this::show); }

  void listen(Model model) {
    if (!running) return;
    new Thread(() -> {
      try {
        AudioPlaybackCaptureConfiguration c = new AudioPlaybackCaptureConfiguration.Builder(projection)
          .addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME).addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build();
        AudioRecord r = new AudioRecord.Builder().setAudioPlaybackCaptureConfig(c)
          .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
          .setBufferSizeInBytes(32000).build();
        Recognizer rec = new Recognizer(model, 16000);
        byte[] buf = new byte[3200];
        long last = 0;
        show("آماده است، ویدیو را پخش کنید");
        r.startRecording();
        while (running) {
          int n = r.read(buf, 0, buf.length);
          if (n <= 0) continue;
          if (rec.acceptWaveForm(buf, n)) translate(new JSONObject(rec.getResult()).optString("text"));
          else if (System.currentTimeMillis() - last > 1200) {
            last = System.currentTimeMillis();
            translate(new JSONObject(rec.getPartialResult()).optString("partial"));
          }
        }
        r.release(); rec.close(); model.close();
      } catch (Exception e) { show("خطا: " + e.getMessage()); }
    }).start();
  }
  public void onDestroy() {
    running = false; self = null;
    if (view != null) wm.removeView(view);
    view = null;
    if (projection != null) projection.stop();
    if (tr != null) tr.close();
  }
}
