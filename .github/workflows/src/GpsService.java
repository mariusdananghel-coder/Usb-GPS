package ro.usbgps;
import android.app.*;
import android.content.*;
import android.hardware.usb.*;
import android.location.*;
import android.os.*;
import com.hoho.android.usbserial.driver.*;
import java.util.Locale;

public class GpsService extends Service {
  public static volatile String status = "Starting…";
  private volatile boolean running;
  private LocationManager lm;
  private boolean mockReady;
  private int sats;
  private double alt, hdop = 2;
  private final Handler ui = new Handler(Looper.getMainLooper());
  private long badSince;
  private boolean shown;

  static boolean fine() { return status.startsWith("GPS OK") || status.startsWith("Searching"); }

  // Opens the screen only if something stays wrong for 30 seconds while the display is on.
  private final Runnable watch = new Runnable() {
    public void run() {
      long now = SystemClock.uptimeMillis();
      if (fine() || !getSystemService(PowerManager.class).isInteractive()) badSince = 0;
      else if (badSince == 0) badSince = now;
      if (fine()) shown = false;
      else if (!shown && badSince != 0 && now - badSince > 30000) {
        shown = true;
        startActivity(new Intent(GpsService.this, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("auto", true));
      }
      ui.postDelayed(this, 5000);
    }
  };

  public static class Boot extends BroadcastReceiver {
    public void onReceive(Context c, Intent i) { c.startForegroundService(new Intent(c, GpsService.class)); }
  }
  public IBinder onBind(Intent i) { return null; }

  public int onStartCommand(Intent i, int flags, int id) {
    NotificationManager nm = getSystemService(NotificationManager.class);
    nm.createNotificationChannel(new NotificationChannel("gps", "USB GPS", NotificationManager.IMPORTANCE_LOW));
    startForeground(1, new Notification.Builder(this, "gps").setContentTitle("USB GPS running")
        .setSmallIcon(android.R.drawable.ic_menu_mylocation).build());
    if (!running) { running = true; lm = getSystemService(LocationManager.class); new Thread(this::loop).start(); ui.post(watch); }
    return START_STICKY;
  }

  private void loop() {
    UsbManager um = getSystemService(UsbManager.class);
    boolean asked = false;
    while (running) {
      UsbSerialPort port = null;
      try {
        UsbSerialDriver drv = null;
        for (UsbSerialDriver d : UsbSerialProber.getDefaultProber().findAllDrivers(um))
          if (d.getDevice().getVendorId() == 0x067b) drv = d;
        if (drv == null) { status = "GPS not plugged in"; asked = false; }
        else if (!um.hasPermission(drv.getDevice())) {
          status = "Waiting for USB permission";
          if (!asked) um.requestPermission(drv.getDevice(),
              PendingIntent.getBroadcast(this, 0, new Intent("ro.usbgps.USB"), 0));
          asked = true;
        } else {
          UsbDeviceConnection con = um.openDevice(drv.getDevice());
          port = drv.getPorts().get(0);
          port.open(con);
          port.setParameters(9600, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE);
          port.setDTR(true); port.setRTS(true);
          status = "Connected, waiting for data";
          byte[] buf = new byte[1024];
          StringBuilder sb = new StringBuilder();
          while (running) {
            int n = port.read(buf, 1000);
            for (int k = 0; k < n; k++) {
              char c = (char) buf[k];
              if (c == '\n') { line(sb.toString().trim()); sb.setLength(0); }
              else if (sb.length() < 200) sb.append(c);
            }
          }
        }
      } catch (Exception e) { status = "USB error: " + e.getMessage(); }
      try { if (port != null) port.close(); } catch (Exception ignored) {}
      SystemClock.sleep(3000);
    }
  }

  private static double deg(String v, String hemi) {
    double d = Double.parseDouble(v), g = Math.floor(d / 100), r = g + (d - g * 100) / 60;
    return hemi.equals("S") || hemi.equals("W") ? -r : r;
  }

  private void line(String s) {
    try {
      int star = s.indexOf('*');
      if (!s.startsWith("$") || star < 0) return;
      int x = 0;
      for (int k = 1; k < star; k++) x ^= s.charAt(k);
      if (x != Integer.parseInt(s.substring(star + 1, star + 3), 16)) return;
      String[] f = s.substring(1, star).split(",", -1);
      if (f[0].endsWith("GGA")) {
        if (!f[7].isEmpty()) sats = Integer.parseInt(f[7]);
        if (!f[8].isEmpty()) hdop = Double.parseDouble(f[8]);
        if (!f[9].isEmpty()) alt = Double.parseDouble(f[9]);
      } else if (f[0].endsWith("RMC")) {
        if (!f[2].equals("A")) { status = "Searching for satellites (" + sats + ")"; return; }
        Location l = new Location(LocationManager.GPS_PROVIDER);
        l.setLatitude(deg(f[3], f[4]));
        l.setLongitude(deg(f[5], f[6]));
        l.setSpeed(f[7].isEmpty() ? 0 : (float) (Double.parseDouble(f[7]) * 0.514444));
        if (!f[8].isEmpty()) l.setBearing(Float.parseFloat(f[8]));
        l.setAltitude(alt);
        l.setAccuracy((float) Math.max(3, hdop * 5));
        l.setTime(System.currentTimeMillis());
        l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        Bundle b = new Bundle(); b.putInt("satellites", sats); l.setExtras(b);
        push(l);
      }
    } catch (RuntimeException ignored) {}
  }

  private void push(Location l) {
    try {
      if (!mockReady) {
        lm.addTestProvider(LocationManager.GPS_PROVIDER, false, false, false, false, true, true, true, 1, 1);
        lm.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true);
        mockReady = true;
      }
      lm.setTestProviderLocation(LocationManager.GPS_PROVIDER, l);
      status = String.format(Locale.US, "GPS OK\nSpeed: %.0f km/h\nSatellites: %d\nLat: %.6f\nLon: %.6f\nAltitude: %.0f m",
          l.getSpeed() * 3.6, sats, l.getLatitude(), l.getLongitude(), l.getAltitude());
    } catch (SecurityException e) {
      status = "Set USB GPS as mock location app in Developer options";
    }
  }

  public void onDestroy() {
    running = false;
    ui.removeCallbacks(watch);
    try { lm.removeTestProvider(LocationManager.GPS_PROVIDER); } catch (Exception ignored) {}
  }
}
