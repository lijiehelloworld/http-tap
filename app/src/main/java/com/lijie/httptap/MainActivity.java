package com.lijie.httptap;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.UUID;

public class MainActivity extends Activity {
    private TextView status;
    private TextView command;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String token = getSharedPreferences("server", MODE_PRIVATE).getString("token", null);
        if (token == null) {
            token = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            getSharedPreferences("server", MODE_PRIVATE).edit().putString("token", token).apply();
        }

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(32), dp(24), dp(24));

        TextView title = text("HTTP 点按器", 26, Color.BLACK);
        status = text("", 18, Color.DKGRAY);
        command = text("", 15, Color.DKGRAY);
        command.setTextIsSelectable(true);
        command.setPadding(0, dp(20), 0, dp(20));

        Button accessibility = new Button(this);
        accessibility.setText("开启无障碍点击权限");
        accessibility.setOnClickListener(view -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        Button battery = new Button(this);
        battery.setText("允许后台持续运行");
        battery.setOnClickListener(view -> requestBatteryExemption());

        page.addView(title);
        page.addView(status);
        page.addView(command);
        page.addView(accessibility);
        page.addView(battery);
        page.addView(text("仅监听本机 8765 端口。点击时目标页面必须亮屏并已解锁。", 14, Color.GRAY));
        setContentView(page);

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        updateUi(token);
    }

    @Override
    protected void onResume() {
        super.onResume();
        String token = getSharedPreferences("server", MODE_PRIVATE).getString("token", "");
        updateUi(token);
    }

    private void updateUi(String token) {
        String enabledServices = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        ComponentName expected = new ComponentName(this, TapAccessibilityService.class);
        boolean enabled = false;
        if (enabledServices != null) {
            for (String value : enabledServices.split(":")) {
                if (expected.equals(ComponentName.unflattenFromString(value))) enabled = true;
            }
        }
        status.setText(enabled ? "状态：运行中" : "状态：等待开启无障碍权限");
        String url = "http://" + localIp() + ":8765/tap?x=500&y=800&token=" + token;
        command.setText("调用示例：\n\ncurl '" + url + "'");
    }

    private void requestBatteryExemption() {
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        if (!power.isIgnoringBatteryOptimizations(getPackageName())) {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    private String localIp() {
        try {
            for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (java.net.InetAddress address : Collections.list(network.getInetAddresses())) {
                    if (!address.isLoopbackAddress() && address instanceof Inet4Address) return address.getHostAddress();
                }
            }
        } catch (Exception ignored) {
            // 获取失败时保留占位地址，用户可从 Wi-Fi 设置查看实际地址。
        }
        return "手机IP";
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(0, dp(8), 0, dp(8));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
