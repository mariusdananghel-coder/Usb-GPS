package ro.usbgps;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

// No window: Android opens this when the GPS is plugged in or the car wakes up.
public class UsbActivity extends Activity {
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    startForegroundService(new Intent(this, GpsService.class));
    finish();
  }
}
