# AndroidManifest.xml

**Replace at:** `app/src/main/AndroidManifest.xml`

Changes from the template:
- app name → **Nuvio Manager** (`android:label`);
- added `INTERNET` and `ACCESS_NETWORK_STATE` permissions;
- `android:usesCleartextTraffic="true"` (many source hosts are plain `http://`);
- `hardwareAccelerated="true"` and extra `configChanges` so rotation does not restart the WebView.

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

    <application
        android:allowBackup="false"
        android:hardwareAccelerated="true"
        android:label="Nuvio Manager"
        android:supportsRtl="true"
        android:theme="@style/AppTheme"
        android:usesCleartextTraffic="true">
        <activity
            android:name=".MainActivity"
            android:configChanges="orientation|screenSize|keyboardHidden|smallestScreenSize|screenLayout"
            android:exported="true"
            android:screenOrientation="unspecified">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```
