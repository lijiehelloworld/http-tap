package com.lijie.httptap;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class TapAccessibilityService extends AccessibilityService {
    private static final int PORT = 8765;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private ServerSocket server;

    @Override
    protected void onServiceConnected() {
        startPersistentNotification();
        if (!running) {
            running = true;
            new Thread(this::serve, "http-tap-server").start();
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        try {
            if (server != null) server.close();
        } catch (Exception ignored) {
            // 服务销毁时端口可能已经关闭。
        }
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}

    private void serve() {
        try (ServerSocket listener = new ServerSocket(PORT)) {
            server = listener;
            while (running) {
                try (Socket socket = listener.accept()) {
                    socket.setSoTimeout(4000);
                    handle(socket);
                } catch (Exception ignored) {
                    // 单个错误请求不能终止后续监听。
                }
            }
        } catch (Exception error) {
            running = false;
        }
    }

    private void handle(Socket socket) throws Exception {
        BufferedReader input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        String firstLine = input.readLine();
        if (firstLine == null) return;
        String[] parts = firstLine.split(" ");
        if (parts.length != 3 || !"GET".equals(parts[0])) {
            respond(socket, 400, "{\"ok\":false,\"error\":\"仅支持 GET\"}");
            return;
        }

        int width = getResources().getDisplayMetrics().widthPixels;
        int height = getResources().getDisplayMetrics().heightPixels;
        String token = getSharedPreferences("server", MODE_PRIVATE).getString("token", "");
        try {
            TapRequest request = TapRequest.parse(parts[1], token, width, height);
            boolean clicked = tap(request.x, request.y);
            respond(socket, clicked ? 200 : 500, clicked
                    ? "{\"ok\":true}" : "{\"ok\":false,\"error\":\"点击未完成\"}");
        } catch (IllegalArgumentException error) {
            respond(socket, 400, "{\"ok\":false,\"error\":\"" + error.getMessage() + "\"}");
        }
    }

    private boolean tap(int x, int y) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        boolean[] success = {false};
        main.post(() -> {
            showTapEffect(x, y);
            Path path = new Path();
            path.moveTo(x, y);
            GestureDescription gesture = new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(path, 0, 60))
                    .build();
            boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
                @Override
                public void onCompleted(GestureDescription description) {
                    success[0] = true;
                    done.countDown();
                }

                @Override
                public void onCancelled(GestureDescription description) {
                    done.countDown();
                }
            }, main);
            if (!accepted) done.countDown();
        });
        return done.await(2, TimeUnit.SECONDS) && success[0];
    }

    private void showTapEffect(int x, int y) {
        WindowManager windows = (WindowManager) getSystemService(WINDOW_SERVICE);
        View dot = new View(this);
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(0x99FF3B30);
        dot.setBackground(shape);
        int size = Math.round(44 * getResources().getDisplayMetrics().density);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                size, size, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = x - size / 2;
        params.y = y - size / 2;
        windows.addView(dot, params);
        main.postDelayed(() -> {
            try {
                windows.removeView(dot);
            } catch (Exception ignored) {
                // 页面切换时覆盖层可能已被系统移除。
            }
        }, 350);
    }

    private void respond(Socket socket, int status, String body) throws Exception {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        BufferedWriter output = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        output.write("HTTP/1.1 " + status + (status == 200 ? " OK" : " Error") + "\r\n");
        output.write("Content-Type: application/json; charset=utf-8\r\n");
        output.write("Content-Length: " + bytes.length + "\r\nConnection: close\r\n\r\n");
        output.write(body);
        output.flush();
    }

    private void startPersistentNotification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel("server", "HTTP 点击服务", NotificationManager.IMPORTANCE_LOW);
            manager.createNotificationChannel(channel);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "server") : new Notification.Builder(this);
        Notification notification = builder
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle("HTTP 点按器正在运行")
                .setContentText("监听端口 " + PORT)
                .setContentIntent(open)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, notification);
        }
    }
}
