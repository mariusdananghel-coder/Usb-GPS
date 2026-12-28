package ro.usbgps;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.*;
import android.provider.Settings;
import android.widget.*;

public class MainActivity extends Activity {
  private final Handler h = new Handler(Looper.getMainLooper());
  private TextView t;
  private final Runnable tick = new Runnable() {
    public void run() {
      // A screen opened because of a problem closes itself once the problem is gone.
      if (getIntent().getBooleanExtra("auto", false) && GpsService.fine()) { finish(); return; }
      t.setText(GpsService.status);
      h.postDelayed(this, 1000);
    }
  };
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    startForegroundService(new Intent(this, GpsService.class));
    t = new TextView(this);
    t.setTextSize(32);
    Button dev = new Button(this);
    dev.setText("Open Developer options");
    dev.setTextSize(24);
    dev.setOnClickListener(v -> openDeveloperOptions());
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setPadding(60, 140, 60, 60);
    box.addView(t);
    box.addView(dev);
    setContentView(box);
  }
  private void openDeveloperOptions() {
    Intent[] tries = {
      new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
      settingsScreen("Settings$DevelopmentSettingsDashboardActivity"),
      settingsScreen("Settings$DevelopmentSettingsActivity")
    };
    for (Intent i : tries) {
      try { startActivity(i); return; } catch (Exception ignored) {}
    }
    Toast.makeText(this, "Developer options blocked on this head unit", Toast.LENGTH_LONG).show();
  }
  private static Intent settingsScreen(String name) {
    return new Intent().setComponent(new ComponentName("com.android.settings", "com.android.settings." + name));
  }
  protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); }
  protected void onResume() { super.onResume(); if (t != null) h.post(tick); }
  protected void onPause() { super.onPause(); h.removeCallbacks(tick); }
}
