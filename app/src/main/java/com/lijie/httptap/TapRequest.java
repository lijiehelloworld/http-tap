package com.lijie.httptap;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.HashMap;
import java.util.Map;

final class TapRequest {
    final int x;
    final int y;

    private TapRequest(int x, int y) {
        this.x = x;
        this.y = y;
    }

    static TapRequest parse(String requestTarget, String expectedToken, int width, int height) {
        int separator = requestTarget.indexOf('?');
        if (separator < 0 || !"/tap".equals(requestTarget.substring(0, separator))) {
            throw new IllegalArgumentException("路径或令牌错误");
        }
        Map<String, String> query = new HashMap<>();
        for (String item : requestTarget.substring(separator + 1).split("&")) {
            String[] pair = item.split("=", 2);
            if (pair.length == 2) {
                query.put(decode(pair[0]), decode(pair[1]));
            }
        }
        if (!expectedToken.equals(query.get("token"))) throw new IllegalArgumentException("路径或令牌错误");
        int x;
        int y;
        try {
            x = Integer.parseInt(query.get("x"));
            y = Integer.parseInt(query.get("y"));
        } catch (Exception error) {
            throw new IllegalArgumentException("x 和 y 必须是整数");
        }
        if (x < 0 || y < 0 || x >= width || y >= height) {
            throw new IllegalArgumentException("坐标超出屏幕范围");
        }
        return new TapRequest(x, y);
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, "UTF-8");
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
