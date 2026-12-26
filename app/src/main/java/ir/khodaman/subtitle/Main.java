package ir.khodaman.subtitle;
import android.app.Activity;
import android.content.*;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.*;

public class Main extends Activity {
  public void onCreate(Bundle b) {
    super.onCreate(b);
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(48, 96, 48, 48);
    slider(l, "اندازه متن", "size", 30, 18);
    slider(l, "تیرگی پس‌زمینه", "alpha", 100, 60);
    Button go = new Button(this);
    go.setText("شروع");
    go.setOnClickListener(v -> start());
    l.addView(go);
    setContentView(l);
    requestPermissions(new String[]{"android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS"}, 1);
  }
  void slider(LinearLayout l, String title, String key, int max, int def) {
    TextView t = new TextView(this);
    t.setText(title);
    SeekBar s = new SeekBar(this);
    s.setMax(max);
    SharedPreferences p = getSharedPreferences("s", 0);
    s.setProgress(p.getInt(key, def));
    s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(SeekBar x, int v, boolean u) { p.edit().putInt(key, v).apply(); if (Sub.self != null) Sub.self.style(); }
      public void onStartTrackingTouch(SeekBar x) {}
      public void onStopTrackingTouch(SeekBar x) {}
    });
    l.addView(t);
    l.addView(s);
  }
  void start() {
    if (!Settings.canDrawOverlays(this)) {
      startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
      return;
    }
    if (checkSelfPermission("android.permission.RECORD_AUDIO") != 0) {
      Toast.makeText(this, "اجازه ضبط صدا لازم است", Toast.LENGTH_LONG).show();
      return;
    }
    startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(), 2);
  }
  protected void onActivityResult(int q, int r, Intent d) {
    if (q == 2 && r == RESULT_OK) {
      startForegroundService(new Intent(this, Sub.class).putExtra("code", r).putExtra("data", d));
      moveTaskToBack(true);
    }
  }
}
