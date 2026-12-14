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

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "config";

    private Switch swHideIndicator;
    private EditText etRows;
    private EditText etGap;
    private EditText etExtra;
    private CheckBox cbDump;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        swHideIndicator = findViewById(R.id.sw_hide_indicator);
        etRows = findViewById(R.id.et_rows);
        etGap = findViewById(R.id.et_gap);
        etExtra = findViewById(R.id.et_extra);
        cbDump = findViewById(R.id.cb_dump);
        Button save = findViewById(R.id.btn_save);

        final SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        swHideIndicator.setChecked(sp.getBoolean("hide_indicator", true));
        etRows.setText(String.valueOf(sp.getInt("row_count", 7)));
        etGap.setText(String.valueOf(sp.getInt("dock_gap_dp", 0)));
        etExtra.setText(String.valueOf(sp.getInt("extra_down_dp", 0)));
        cbDump.setChecked(sp.getBoolean("dump_log", false));

        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sp.edit()
                        .putBoolean("hide_indicator", swHideIndicator.isChecked())
                        .putInt("row_count", parse(etRows))
                        .putInt("dock_gap_dp", parse(etGap))
                        .putInt("extra_down_dp", parse(etExtra))
                        .putBoolean("dump_log", cbDump.isChecked())
                        .commit();
                Toast.makeText(MainActivity.this, R.string.hint_saved, Toast.LENGTH_LONG).show();
            }
        });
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
