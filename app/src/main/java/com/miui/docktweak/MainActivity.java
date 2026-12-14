package com.miui.docktweak;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "config";
    private static final String LAUNCHER_PKG = "com.miui.home";

    private Switch swHideIndicator;
    private EditText etRows;
    private EditText etIconGap;
    private EditText etGap;
    private EditText etExtra;
    private CheckBox cbDump;
    private Button btnRestart;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        swHideIndicator = findViewById(R.id.sw_hide_indicator);
        etRows = findViewById(R.id.et_rows);
        etIconGap = findViewById(R.id.et_icon_gap);
        etGap = findViewById(R.id.et_gap);
        etExtra = findViewById(R.id.et_extra);
        cbDump = findViewById(R.id.cb_dump);
        Button save = findViewById(R.id.btn_save);
        btnRestart = findViewById(R.id.btn_restart);

        final SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        swHideIndicator.setChecked(sp.getBoolean("hide_indicator", true));
        etRows.setText(String.valueOf(sp.getInt("row_count", 7)));
        etIconGap.setText(String.valueOf(sp.getInt("icon_gap_dp", 8)));
        etGap.setText(String.valueOf(sp.getInt("dock_gap_dp", 0)));
        etExtra.setText(String.valueOf(sp.getInt("extra_down_dp", 0)));
        cbDump.setChecked(sp.getBoolean("dump_log", false));

        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                savePrefs(sp);
                Toast.makeText(MainActivity.this, R.string.hint_saved, Toast.LENGTH_LONG).show();
            }
        });

        btnRestart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                savePrefs(sp);
                restartLauncher();
            }
        });
    }

    private void savePrefs(SharedPreferences sp) {
        sp.edit()
                .putBoolean("hide_indicator", swHideIndicator.isChecked())
                .putInt("row_count", parse(etRows))
                .putInt("icon_gap_dp", parse(etIconGap))
                .putInt("dock_gap_dp", parse(etGap))
                .putInt("extra_down_dp", parse(etExtra))
                .putBoolean("dump_log", cbDump.isChecked())
                .commit();
    }

    private void restartLauncher() {
        btnRestart.setEnabled(false);
        Toast.makeText(this, "正在重启桌面…", Toast.LENGTH_SHORT).show();
        final String cmd = "pid=$(pidof " + LAUNCHER_PKG + ");"
                + "if [ -n \"$pid\" ]; then kill -9 $pid; fi;"
                + "sleep 1;"
                + "am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1;"
                + "echo done";
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String result = execRoot(cmd);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        btnRestart.setEnabled(true);
                        boolean ok = result.contains("done");
                        Toast.makeText(MainActivity.this,
                                ok ? "桌面已重启" : ("重启失败：\n" + trim(result)),
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private static String execRoot(String cmd) {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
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
