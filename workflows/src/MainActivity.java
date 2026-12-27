package ro.usbgps;
import android.app.Activity;
import android.content.Intent;
import android.os.*;
import android.widget.TextView;

public class MainActivity extends Activity {
  private final Handler h = new Handler(Looper.getMainLooper());
  private TextView t;
  private final Runnable tick = new Runnable() {
    public void run() { t.setText(GpsService.status); h.postDelayed(this, 1000); }
  };
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    startForegroundService(new Intent(this, GpsService.class));
    if ("android.hardware.usb.action.USB_DEVICE_ATTACHED".equals(getIntent().getAction())) { finish(); return; }
    t = new TextView(this);
    t.setTextSize(32); t.setPadding(60, 140, 60, 60);
    setContentView(t);
  }
  protected void onResume() { super.onResume(); if (t != null) h.post(tick); }
  protected void onPause() { super.onPause(); h.removeCallbacks(tick); }
}
