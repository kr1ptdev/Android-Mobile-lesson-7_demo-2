package com.example.demo2;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private EditText edtUrl;
    private TextView tvStatus;
    private TextView tvContent;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private ConnectivityManager connectivityManager;

    private final ConnectivityManager.NetworkCallback networkCallback =
            new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(@NonNull Network network) {
                    refreshNetworkStatus();
                }

                @Override
                public void onLost(@NonNull Network network) {
                    refreshNetworkStatus();
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        edtUrl = findViewById(R.id.edtUrl);
        tvStatus = findViewById(R.id.tvStatus);
        tvContent = findViewById(R.id.tvContent);

        connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);

        Button btnFetch = findViewById(R.id.btnFetch);
        btnFetch.setOnClickListener(v -> onFetchClick());
    }

    @Override
    protected void onStart() {
        super.onStart();
        connectivityManager.registerDefaultNetworkCallback(networkCallback);
        refreshNetworkStatus();
    }

    @Override
    protected void onStop() {
        super.onStop();
        connectivityManager.unregisterNetworkCallback(networkCallback);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private boolean hasInternet() {
        Network network = connectivityManager.getActiveNetwork();
        if (network == null) return false;
        NetworkCapabilities caps = connectivityManager.getNetworkCapabilities(network);
        return caps != null
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private void refreshNetworkStatus() {
        tvStatus.setText(hasInternet()
                ? R.string.status_online
                : R.string.status_offline);
    }

    private void onFetchClick() {
        String url = edtUrl.getText().toString().trim();
        if (url.isEmpty()
                || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            tvStatus.setText(R.string.error_invalid_url);
            return;
        }
        if (!hasInternet()) {
            tvStatus.setText(R.string.error_no_network);
            return;
        }

        tvStatus.setText(R.string.status_loading);
        tvContent.setText("");

        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL u = new URL(url);
                conn = (HttpURLConnection) u.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10_000);
                conn.setReadTimeout(10_000);
                conn.setDoInput(true);

                int code = conn.getResponseCode();
                InputStream is = (code >= 200 && code < 300)
                        ? conn.getInputStream()
                        : conn.getErrorStream();

                String body = readStream(is);

                final int finalCode = code;
                final String finalBody = body;
                mainHandler.post(() -> {
                    tvStatus.setText(getString(R.string.status_http_code, finalCode));
                    tvContent.setText(finalBody);
                });
            } catch (Exception e) {
                String msg = e.getMessage() != null
                        ? e.getMessage()
                        : e.getClass().getSimpleName();
                mainHandler.post(() -> {
                    tvStatus.setText(R.string.status_error);
                    tvContent.setText(msg);
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static String readStream(InputStream is) throws Exception {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }
}