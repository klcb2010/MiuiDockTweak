package com.miui.XiaomiTweak;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Base64;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "config";
    private static final String LAUNCHER_PKG = "com.miui.home";
    private static final String CONF_PATH = "/data/user/0/com.miui.home/files/docktweak.conf";

    private Switch swHideIndicator;
    private Switch swBattOutline;
    private EditText etRows;
    private EditText etIconGap;
    private EditText etGap;
    private EditText etExtra;
    private CheckBox cbDump;
    private CheckBox cbSbWeek;
    private CheckBox cbSbDate;
    private CheckBox cbSmsClean;
    private CheckBox cbSbSeconds;
    private Button btnRestart;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        swHideIndicator = findViewById(R.id.sw_hide_indicator);
        swBattOutline = findViewById(R.id.sw_batt_outline);
        etRows = findViewById(R.id.et_rows);
        etIconGap = findViewById(R.id.et_icon_gap);
        etGap = findViewById(R.id.et_gap);
        etExtra = findViewById(R.id.et_extra);
        cbDump = findViewById(R.id.cb_dump);
        cbSbWeek = findViewById(R.id.cb_sb_week);
        cbSbDate = findViewById(R.id.cb_sb_date);
        cbSmsClean = findViewById(R.id.cb_sms_clean);
        cbSbSeconds = findViewById(R.id.cb_sb_seconds);
        Button save = findViewById(R.id.btn_save);
        btnRestart = findViewById(R.id.btn_restart);

        final SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        swHideIndicator.setChecked(sp.getBoolean("hide_indicator", true));
        etRows.setText(String.valueOf(sp.getInt("row_count", 7)));
        etIconGap.setText(String.valueOf(sp.getInt("icon_gap_dp", 8)));
        etGap.setText(String.valueOf(sp.getInt("dock_gap_dp", 0)));
        etExtra.setText(String.valueOf(sp.getInt("extra_down_dp", 0)));
        cbDump.setChecked(sp.getBoolean("dump_log", false));
        boolean battOn = sp.getBoolean("battery_outline", false);
        try {
            battOn = android.provider.Settings.Global.getInt(getContentResolver(),
                    "docktweak_batt_outline", battOn ? 1 : 0) != 0;
        } catch (Throwable ignored) {
        }
        swBattOutline.setChecked(battOn);
        cbSbWeek.setChecked(sp.getBoolean("sb_week", false));
        cbSbDate.setChecked(sp.getBoolean("sb_date", false));
        cbSbSeconds.setChecked(sp.getBoolean("sb_seconds", false));
        boolean smsClean = sp.getBoolean("sms_clean", true);
        try {
            smsClean = android.provider.Settings.Global.getInt(getContentResolver(),
                    "docktweak_sms_clean", smsClean ? 1 : 0) != 0;
        } catch (Throwable ignored) {
        }
        cbSmsClean.setChecked(smsClean);

        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                savePrefs(sp);
                final String b64 = confBase64();
                final boolean sbWeekOn = cbSbWeek.isChecked();
                final boolean sbDateOn = cbSbDate.isChecked();
                final boolean dumpOn = cbDump.isChecked();
                final boolean smsCleanOn = cbSmsClean.isChecked();
                final boolean sbSecondsOn = cbSbSeconds.isChecked();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final boolean battOutline = swBattOutline.isChecked();
                        String r0 = execRoot(writeConfCmd(b64, battOutline, sbWeekOn, sbDateOn, dumpOn, smsCleanOn, sbSecondsOn), true);
                        if (!r0.contains("ok")) {
                            r0 = r0 + " ;; retry-normal ;; " + execRoot(writeConfCmd(b64, battOutline, sbWeekOn, sbDateOn, dumpOn, smsCleanOn, sbSecondsOn), false);
                        }
                        final String r = r0;
                        writeUiLog("save: " + r.replace('\n', '|'));
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                boolean ok = r.contains("ok");
                                String msg = ok ? getString(R.string.hint_saved) : ("写入失败：\n" + trim(r));
                                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                }).start();
            }
        });

        btnRestart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                savePrefs(sp);
                restartLauncher();
            }
        });

        findViewById(R.id.btn_restart_sysui).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                restartSystemUi();
            }
        });

        findViewById(R.id.btn_restart_sms).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                restartSms();
            }
        });
    }

    private void restartSystemUi() {
        Toast.makeText(this, "正在重启系统界面…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String cmd = "pid=$(pidof com.android.systemui);"
                        + "if [ -n \"$pid\" ]; then kill -9 $pid; fi; echo done";
                String result = execRoot(cmd, true);
                if (!result.contains("done")) {
                    result = result + " ;; retry-normal ;; " + execRoot(cmd, false);
                }
                final String fr = result;
                writeUiLog("restart-sysui: " + fr.replace('\n', '|'));
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        boolean ok = fr.contains("done");
                        Toast.makeText(MainActivity.this,
                                ok ? "系统界面已重启" : ("重启失败：\n" + trim(fr)),
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void restartSms() {
        Toast.makeText(this, "正在重启短信…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String cmd = "pid=$(pidof com.android.mms);"
                        + "if [ -n \"$pid\" ]; then kill -9 $pid; fi; echo done";
                String result = execRoot(cmd, true);
                if (!result.contains("done")) {
                    result = result + " ;; retry-normal ;; " + execRoot(cmd, false);
                }
                final String fr = result;
                writeUiLog("restart-sms: " + fr.replace('\n', '|'));
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        boolean ok = fr.contains("done");
                        Toast.makeText(MainActivity.this,
                                ok ? "短信已重启" : ("重启失败：\n" + trim(fr)),
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void savePrefs(SharedPreferences sp) {
        sp.edit()
                .putBoolean("hide_indicator", swHideIndicator.isChecked())
                .putInt("row_count", parse(etRows))
                .putInt("icon_gap_dp", parse(etIconGap))
                .putInt("dock_gap_dp", parse(etGap))
                .putInt("extra_down_dp", parse(etExtra))
                .putBoolean("dump_log", cbDump.isChecked())
                .putBoolean("battery_outline", swBattOutline.isChecked())
                .putBoolean("sb_week", cbSbWeek.isChecked())
                .putBoolean("sb_date", cbSbDate.isChecked())
                .putBoolean("sb_seconds", cbSbSeconds.isChecked())
                .putBoolean("sms_clean", cbSmsClean.isChecked())
                .commit();
    }

    private void writeUiLog(String s) {
        try {
            java.io.File f = new java.io.File(getFilesDir(), "ui.log");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f, true);
            fos.write((new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date())
                    + " " + s + "\n").getBytes(StandardCharsets.UTF_8));
            fos.close();
        } catch (Throwable ignored) {
        }
    }

    private String confBase64() {
        String conf = "hide_indicator=" + swHideIndicator.isChecked() + "\n"
                + "row_count=" + parse(etRows) + "\n"
                + "icon_gap_dp=" + parse(etIconGap) + "\n"
                + "dock_gap_dp=" + parse(etGap) + "\n"
                + "extra_down_dp=" + parse(etExtra) + "\n"
                + "dump_log=" + cbDump.isChecked() + "\n";
        return Base64.encodeToString(conf.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    private static String writeConfCmd(String b64, boolean battOutline, boolean sbWeek, boolean sbDate, boolean dumpLog, boolean smsClean, boolean sbSeconds) {
        StringBuilder sb = new StringBuilder();
        sb.append("echo '--root--'; ");
        for (String root : new String[]{"/data/user_de/0/" + LAUNCHER_PKG, "/data/user/0/" + LAUNCHER_PKG}) {
            String d = root + "/files";
            sb.append("if [ -d ").append(root).append(" ]; then ")
                    .append("OWN=$(stat -c '%u:%g' ").append(root).append("); ")
                    .append("mkdir -p ").append(d).append("; ")
                    .append("echo ").append(b64).append(" | base64 -d > ").append(d).append("/docktweak.conf; ")
                    .append("chown -R $OWN ").append(d).append("; ")
                    .append("chmod 700 ").append(d).append("; chmod 644 ").append(d).append("/docktweak.conf; ")
                    .append("restorecon -R ").append(d).append(" 2>/dev/null; ")
                    .append("echo '--ls--'; ls -la ").append(d).append(" 2>&1; ")
                    .append("fi; ");
        }
        sb.append("settings put global docktweak_batt_outline ").append(battOutline ? 1 : 0).append(" 2>&1; ")
                .append("settings put global docktweak_sb_week ").append(sbWeek ? 1 : 0).append(" 2>&1; ")
                .append("settings put global docktweak_sb_date ").append(sbDate ? 1 : 0).append(" 2>&1; ")
                .append("settings put global docktweak_sb_seconds ").append(sbSeconds ? 1 : 0).append(" 2>&1; ")
                .append("settings put global docktweak_dump_log ").append(dumpLog ? 1 : 0).append(" 2>&1; ")
                .append("settings put global docktweak_sms_clean ").append(smsClean ? 1 : 0).append(" 2>&1; ")
                .append("echo '--batt--'; settings get global docktweak_batt_outline 2>&1; ")
                .append("echo '--cat--'; cat ").append(CONF_PATH).append(" 2>&1; ")
                .append("echo '--end--'; echo ok");
        return sb.toString();
    }

    private void restartLauncher() {
        btnRestart.setEnabled(false);
        Toast.makeText(this, "正在重启桌面…", Toast.LENGTH_SHORT).show();
        final String b64 = confBase64();
        final boolean sbWeekOn = cbSbWeek.isChecked();
        final boolean sbDateOn = cbSbDate.isChecked();
        final boolean sbSecondsOn = cbSbSeconds.isChecked();
        final String cmd = writeConfCmd(b64, swBattOutline.isChecked(), sbWeekOn, sbDateOn, cbDump.isChecked(), cbSmsClean.isChecked(), sbSecondsOn) + "; "
                + "pid=$(pidof " + LAUNCHER_PKG + ");"
                + "if [ -n \"$pid\" ]; then kill -9 $pid; fi;"
                + "sleep 1;"
                + "am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1;"
                + "echo done";
        new Thread(new Runnable() {
            @Override
            public void run() {
                String result = execRoot(cmd, true);
                if (!result.contains("done")) {
                    result = result + " ;; retry-normal ;; " + execRoot(cmd, false);
                }
                final String result2 = result;
                writeUiLog("restart: " + result2.replace('\n', '|'));
                final String finalResult = result2;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        btnRestart.setEnabled(true);
                        boolean ok = finalResult.contains("done");
                        Toast.makeText(MainActivity.this,
                                ok ? "配置已写入，桌面已重启" : ("重启失败：\n" + trim(finalResult)),
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private static String execRoot(String cmd, boolean mountMaster) {
        Process p = null;
        try {
            if (mountMaster) {
                p = new ProcessBuilder("su", "-M", "-c", cmd).redirectErrorStream(true).start();
            } else {
                p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
            }
            StringBuilder sb = new StringBuilder();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line).append('\n');
            }
            r.close();
            int code = p.waitFor();
            return "exit=" + code + "\n" + sb.toString();
        } catch (Throwable t) {
            return "error: " + t;
        } finally {
            if (p != null) {
                p.destroy();
            }
        }
    }

    private static String trim(String s) {
        if (s == null) {
            return "";
        }
        s = s.trim();
        return s.length() > 300 ? s.substring(0, 300) : s;
    }

    private int parse(EditText et) {
        String s = et.getText() == null ? "" : et.getText().toString().trim();
        if (TextUtils.isEmpty(s)) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(s));
        } catch (Throwable t) {
            return 0;
        }
    }
}
