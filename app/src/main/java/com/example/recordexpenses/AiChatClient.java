package com.example.recordexpenses;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * OpenAI 兼容 chat/completions 客户端（P6-2 大模型自动记账）。
 * 只负责 HTTP；prompt 构造与响应解析在 AiEntryPolicy。
 */
public final class AiChatClient {

    private AiChatClient() {
    }

    /** 同步调用，须在后台线程执行；非 2xx 抛异常并携带响应摘要。 */
    public static String chatCompletion(String endpoint, String model, String apiKey,
                                        String userText, int timeoutMillis) throws Exception {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(endpoint);
            if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getUserInfo() != null) {
                throw new IllegalArgumentException("AI 服务地址必须使用 HTTPS");
            }
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(timeoutMillis);
            connection.setReadTimeout(timeoutMillis);
            connection.setDoOutput(true);
            // 不跟随重定向：请求携带 Authorization 头，302 转发会把凭据泄露给目标主机
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Content-Type", "application/json");
            if (apiKey != null && !apiKey.trim().isEmpty()) {
                connection.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
            }

            JSONObject body = new JSONObject();
            body.put("model", model);
            JSONArray messages = new JSONArray();
            messages.put(new JSONObject().put("role", "system").put("content",
                    "你是一个记账解析助手，只输出 JSON。"));
            messages.put(new JSONObject().put("role", "user").put("content", userText));
            body.put("messages", messages);
            body.put("temperature", 0);

            try (OutputStream outputStream = connection.getOutputStream()) {
                outputStream.write(body.toString().getBytes(StandardCharsets.UTF_8));
                outputStream.flush();
            }

            int code = connection.getResponseCode();
            // 部分服务器 4xx/5xx 响应无 body，getErrorStream() 返回 null，需空串兜底
            java.io.InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            StringBuilder response = new StringBuilder();
            if (stream != null) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        response.append(line);
                    }
                }
            }
            if (code < 200 || code >= 300) {
                String summary = response.length() > 200 ? response.substring(0, 200) : response.toString();
                throw new IllegalStateException("HTTP " + code + ": " + summary);
            }
            return response.toString();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
