package ru.pilotguru.recorder;

import android.app.Activity;
import android.os.Bundle;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.widget.TextView;

import java.util.Locale;

/**
 * About screen for SenseCV.
 */
public class AboutActivity extends Activity {
  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_about);

    final TextView tv = (TextView) findViewById(R.id.textView_about);

    final String aboutText = String.format(Locale.US,
            "<h1>SenseCV</h1>" +
                    "<p><b>Version:</b> %s</p>" +

                    "<p><b>SenseCV</b> is an Android application designed for synchronized video and sensor data collection " +
                    "in indoor computer vision and obstacle avoidance research.</p>" +

                    "<h2>Purpose</h2>" +
                    "<p>The app was developed to support the creation of datasets for indoor mobility scenarios, " +
                    "such as corridors, schools, supermarkets, and other controlled environments.</p>" +

                    "<h2>Data collected</h2>" +
                    "<ul>" +
                    "<li>Video recording</li>" +
                    "<li>Video frame timestamps</li>" +
                    "<li>Accelerometer data</li>" +
                    "<li>Gyroscope data</li>" +
                    "<li>Magnetometer data</li>" +
                    "<li>GPS/location data</li>" +
                    "<li>Camera and recording metadata</li>" +
                    "</ul>" +

                    "<h2>Main features</h2>" +
                    "<ul>" +
                    "<li>Configurable FPS</li>" +
                    "<li>Selectable camera lens when available</li>" +
                    "<li>Portrait and landscape recording modes</li>" +
                    "<li>Bluetooth remote button support for start/stop recording</li>" +
                    "<li>Automatic next recording number suggestion</li>" +
                    "<li>Metadata file generated for each recording</li>" +
                    "</ul>" +

                    "<h2>Project</h2>" +
                    "<p><b>SenseCV repository:</b><br>%s</p>" +

                    "<h2>Credits</h2>" +
                    "<p>SenseCV is based on the original PilotGuru Recorder project:<br>%s</p>" +

                    "<p><small>Developed for academic and research use.</small></p>",

            BuildConfig.VERSION_NAME,
            htmlLink("https://github.com/AndreAlbu/SenseCV"),
            htmlLink("https://github.com/waiwnf/pilotguru")
    );

    if (android.os.Build.VERSION.SDK_INT < 24) {
      tv.setText(Html.fromHtml(aboutText));
    } else {
      tv.setText(Html.fromHtml(aboutText, Html.FROM_HTML_MODE_LEGACY));
    }

    tv.setMovementMethod(LinkMovementMethod.getInstance());
  }

  private static String htmlLink(String url) {
    return String.format(Locale.US, "<a href=\"%s\">%s</a>", url, url);
  }
}